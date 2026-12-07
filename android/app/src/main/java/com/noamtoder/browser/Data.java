package com.noamtoder.browser;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Everything NoamBrowser keeps on this phone: bookmarks (with folders, like the desktop app), history and passwords.
 * Passwords and your account key are encrypted with a key that lives in the phone's secure hardware (Android Keystore),
 * so they can't be read by copying the app's files. Same data shapes as the desktop app, so sync just works.
 */
public class Data {
    public static final String SEP = " › ";
    private final File dir;
    public JSONArray bookmarks = new JSONArray(), tombstones = new JSONArray(), history = new JSONArray(), passwords = new JSONArray(), never = new JSONArray();
    public JSONObject layout = null; // the desktop bookmarks bar / folder order, passed on untouched
    public JSONArray reading = new JSONArray(), readingDead = new JSONArray(); // reading list ("read later"), synced with the desktop's; readingDead = all deletions (reading, todo, note)
    public JSONArray todos = new JSONArray();     // [{id, text, done, updated}] — the desktop's to-do list
    public JSONObject notes = new JSONObject();   // { "site.com": {text, updated} } — notes per website

    public Data(Context c) {
        dir = c.getFilesDir();
        bookmarks = readArr("bookmarks.json");
        tombstones = readArr("tombstones.json");
        history = readArr("history.json");
        reading = readArr("reading.json");
        readingDead = readArr("readingdead.json");
        todos = readArr("todos.json");
        try { notes = new JSONObject(read("notes.json")); } catch (Exception e) { notes = new JSONObject(); }
        try { layout = new JSONObject(read("layout.json")); } catch (Exception e) { layout = null; }
        try { JSONObject p = new JSONObject(decrypt(read("passwords.enc"))); passwords = p.optJSONArray("items"); never = p.optJSONArray("never"); } catch (Exception e) { }
        if (passwords == null) passwords = new JSONArray();
        if (never == null) never = new JSONArray();
    }

    public static String uid() { return UUID.randomUUID().toString(); }
    public static long now() { return System.currentTimeMillis(); }

    // ------------------------------------------------------------------ files
    private String read(String name) throws Exception { return new String(Files.readAllBytes(new File(dir, name).toPath()), StandardCharsets.UTF_8); }
    private JSONArray readArr(String name) { try { return new JSONArray(read(name)); } catch (Exception e) { return new JSONArray(); } }
    private synchronized void write(String name, String text) {
        try {
            File tmp = new File(dir, name + ".tmp");
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(text.getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
            if (!tmp.renameTo(new File(dir, name))) throw new Exception("rename");
        } catch (Exception ignored) { }
    }
    public void saveBookmarks() { write("bookmarks.json", bookmarks.toString()); write("tombstones.json", tombstones.toString()); if (layout != null) write("layout.json", layout.toString()); }
    public void saveHistory() { write("history.json", history.toString()); }
    public void saveReading() { write("reading.json", reading.toString()); write("readingdead.json", readingDead.toString()); write("todos.json", todos.toString()); write("notes.json", notes.toString()); }
    private void tomb(String kind, String id) {
        try { readingDead.put(new JSONObject().put("kind", kind).put("id", id).put("t", now())); } catch (Exception ignored) { }
        if (readingDead.length() > 3000) { JSONArray out = new JSONArray(); for (int i = readingDead.length() - 3000; i < readingDead.length(); i++) out.put(readingDead.optJSONObject(i)); readingDead = out; }
    }

    // ------------------------------------------------------------------ to-dos (same as the desktop's)
    public List<JSONObject> todoList() {
        List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < todos.length(); i++) { JSONObject t = todos.optJSONObject(i); if (t != null && !t.optBoolean("deleted")) l.add(t); }
        l.sort((a, b) -> a.optBoolean("done") != b.optBoolean("done") ? (a.optBoolean("done") ? 1 : -1) : 0);
        return l;
    }
    public void addTodo(String text) { try { todos.put(new JSONObject().put("id", uid()).put("text", text.length() > 300 ? text.substring(0, 300) : text).put("done", false).put("updated", now())); } catch (Exception ignored) { } saveReading(); }
    public void toggleTodo(JSONObject t) { try { t.put("done", !t.optBoolean("done")).put("updated", now()); } catch (Exception ignored) { } saveReading(); }
    public void removeTodo(JSONObject t) {
        JSONArray out = new JSONArray(); for (int i = 0; i < todos.length(); i++) if (todos.optJSONObject(i) != t) out.put(todos.optJSONObject(i));
        todos = out; tomb("todo", t.optString("id")); saveReading();
    }

    // ------------------------------------------------------------------ notes per website (keyed like the desktop: example.co.il, not www.example.co.il)
    public static String siteOf(String host) {
        if (host == null) return "";
        host = host.toLowerCase(java.util.Locale.ROOT).replaceFirst("^www\\.", "");
        String[] p = host.split("\\.");
        if (p.length <= 2 || host.matches("^[\\d.]+$")) return host;
        String last2 = p[p.length - 2] + "." + p[p.length - 1];
        boolean twoLevel = p[p.length - 1].length() == 2 && p[p.length - 2].matches("co|ac|org|gov|net|com|edu|muni|k12|idf|ne|or|go");
        return twoLevel ? p[p.length - 3] + "." + last2 : last2;
    }
    public String noteFor(String site) { JSONObject n = notes.optJSONObject(site); return n == null ? "" : n.optString("text"); }
    public void setNote(String site, String text) {
        try { if (text.trim().isEmpty()) { notes.remove(site); tomb("note", site); } else notes.put(site, new JSONObject().put("text", text).put("updated", now())); } catch (Exception ignored) { }
        saveReading();
    }

    // ------------------------------------------------------------------ reading list (same shape as the desktop app)
    public JSONObject findReading(String url) { for (int i = 0; i < reading.length(); i++) { JSONObject r = reading.optJSONObject(i); if (r != null && url.equals(r.optString("url")) && !r.optBoolean("deleted")) return r; } return null; }
    public void addReading(String url, String title) {
        try {
            JSONObject r = findReading(url); long t = now();
            if (r != null) r.put("read", false).put("updated", t);
            else reading.put(new JSONObject().put("id", uid()).put("url", url).put("title", title == null || title.isEmpty() ? url : title).put("favicon", "").put("added", t).put("updated", t).put("read", false));
        } catch (Exception ignored) { }
        saveReading();
    }
    public void markRead(JSONObject r, boolean read) { try { r.put("read", read).put("updated", now()); } catch (Exception ignored) { } saveReading(); }
    public void removeReading(JSONObject r) {
        JSONArray out = new JSONArray(); for (int i = 0; i < reading.length(); i++) if (reading.optJSONObject(i) != r) out.put(reading.optJSONObject(i));
        reading = out;
        tomb("reading", r.optString("id"));
        saveReading();
    }
    public List<JSONObject> readingList() {
        List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < reading.length(); i++) { JSONObject r = reading.optJSONObject(i); if (r != null && !r.optBoolean("deleted")) l.add(r); }
        l.sort((a, b) -> a.optBoolean("read") != b.optBoolean("read") ? (a.optBoolean("read") ? 1 : -1) : Long.compare(b.optLong("added"), a.optLong("added")));
        return l;
    }
    /** the desktop's extras: reading list, to-dos and site notes, with deletions — newest edit wins, a deletion wins if newer */
    public boolean mergeReading(JSONObject extras) {
        if (extras == null) return false;
        boolean any = false;
        Map<String, Long> dead = new HashMap<>();
        for (int i = 0; i < readingDead.length(); i++) { JSONObject t = readingDead.optJSONObject(i); dead.put(t.optString("kind") + ":" + t.optString("id"), t.optLong("t")); }
        JSONArray rt = extras.optJSONArray("tombstones");
        if (rt != null) for (int i = 0; i < rt.length(); i++) {
            JSONObject t = rt.optJSONObject(i); if (t == null) continue; String kind = t.optString("kind");
            if (!kind.equals("reading") && !kind.equals("todo") && !kind.equals("note")) continue;
            String k = kind + ":" + t.optString("id"); Long l = dead.get(k); if (l == null || l < t.optLong("t")) { dead.put(k, t.optLong("t")); any = true; }
        }
        JSONArray[] lists = {reading, todos};
        String[] keys = {"readingList", "todos"}, kinds = {"reading", "todo"};
        for (int x = 0; x < 2; x++) {
            Map<String, JSONObject> mine = new java.util.LinkedHashMap<>();
            for (int i = 0; i < lists[x].length(); i++) { JSONObject r = lists[x].optJSONObject(i); mine.put(r.optString("id"), r); }
            JSONArray rl = extras.optJSONArray(keys[x]);
            if (rl != null) for (int i = 0; i < rl.length(); i++) { JSONObject r = rl.optJSONObject(i); if (r == null || !r.has("id")) continue; JSONObject l = mine.get(r.optString("id")); if (l == null || r.optLong("updated") > l.optLong("updated")) { mine.put(r.optString("id"), r); any = true; } }
            JSONArray out = new JSONArray();
            for (JSONObject r : mine.values()) { Long d = dead.get(kinds[x] + ":" + r.optString("id")); long w = r.optLong("updated") != 0 ? r.optLong("updated") : Math.max(r.optLong("added"), r.optLong("created")); if (d != null && d >= w) { any = true; continue; } out.put(r); }
            if (x == 0) reading = out; else todos = out;
        }
        JSONObject rn = extras.optJSONObject("notes");
        try {
            if (rn != null) { JSONArray names = rn.names(); for (int i = 0; names != null && i < names.length(); i++) { String k = names.getString(i); JSONObject n = rn.optJSONObject(k), l = notes.optJSONObject(k); if (n != null && (l == null || n.optLong("updated") > l.optLong("updated"))) { notes.put(k, n); any = true; } } }
            JSONArray names = notes.names();
            for (int i = 0; names != null && i < names.length(); i++) { String k = names.getString(i); Long d = dead.get("note:" + k); if (d != null && d >= notes.optJSONObject(k).optLong("updated")) { notes.remove(k); any = true; } }
        } catch (Exception ignored) { }
        if (!any) return false;
        readingDead = new JSONArray(); try { for (Map.Entry<String, Long> e : dead.entrySet()) { int c = e.getKey().indexOf(':'); readingDead.put(new JSONObject().put("kind", e.getKey().substring(0, c)).put("id", e.getKey().substring(c + 1)).put("t", e.getValue())); } } catch (Exception ignored) { }
        saveReading();
        return true;
    }

    public void savePasswords() {
        try { write("passwords.enc", encrypt(new JSONObject().put("items", passwords).put("never", never).toString())); } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ the phone's secure key
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.containsAlias("noam-data")) return ((KeyStore.SecretKeyEntry) ks.getEntry("noam-data", null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("noam-data", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }
    public static String encrypt(String text) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV(), ct = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] out = new byte[iv.length + ct.length]; System.arraycopy(iv, 0, out, 0, iv.length); System.arraycopy(ct, 0, out, iv.length, ct.length);
        return Base64.encodeToString(out, Base64.NO_WRAP);
    }
    public static String decrypt(String b64) throws Exception {
        byte[] in = Base64.decode(b64, Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, in, 0, 12));
        return new String(c.doFinal(in, 12, in.length - 12), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ bookmarks
    public JSONObject findBookmark(String url) {
        for (int i = 0; i < bookmarks.length(); i++) { JSONObject b = bookmarks.optJSONObject(i); if (b != null && url.equals(b.optString("url"))) return b; }
        return null;
    }
    public void addBookmark(String url, String title, String folder) {
        try { bookmarks.put(new JSONObject().put("id", uid()).put("url", url).put("title", title == null || title.isEmpty() ? url : title).put("folder", folder == null ? "" : folder).put("added", now())); } catch (Exception ignored) { }
        saveBookmarks();
    }
    public void removeBookmark(JSONObject b) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < bookmarks.length(); i++) if (bookmarks.optJSONObject(i) != b) out.put(bookmarks.optJSONObject(i));
        bookmarks = out;
        try { JSONObject t = new JSONObject().put("url", b.optString("url")).put("t", now()); if (b.has("id")) t.put("id", b.optString("id")); tombstones.put(t); } catch (Exception ignored) { }
        saveBookmarks();
    }
    public void editBookmark(JSONObject b, String title, String folder) {
        try { b.put("title", title).put("folder", folder).put("updated", now()); } catch (Exception ignored) { }
        saveBookmarks();
    }
    /** folders directly inside `parent` ("" = top), and the bookmarks in it */
    public List<String> subfolders(String parent) {
        List<String> out = new ArrayList<>();
        String pre = parent.isEmpty() ? "" : parent + SEP;
        for (int i = 0; i < bookmarks.length(); i++) {
            String f = bookmarks.optJSONObject(i).optString("folder", "");
            if (f.isEmpty() || !f.startsWith(pre) || f.equals(parent)) continue;
            String rest = f.substring(pre.length()); int k = rest.indexOf(SEP);
            String child = pre + (k < 0 ? rest : rest.substring(0, k));
            if (!out.contains(child)) out.add(child);
        }
        return out;
    }
    public List<JSONObject> inFolder(String folder) {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < bookmarks.length(); i++) { JSONObject b = bookmarks.optJSONObject(i); if (folder.equals(b.optString("folder", ""))) out.add(b); }
        return out;
    }
    public List<String> allFolders() {
        List<String> out = new ArrayList<>(); out.add("");
        for (int i = 0; i < bookmarks.length(); i++) { String f = bookmarks.optJSONObject(i).optString("folder", ""); if (!out.contains(f)) out.add(f); }
        return out;
    }

    // ------------------------------------------------------------------ history
    public void addHistory(String url, String title) {
        long t = now();
        try {
            for (int i = history.length() - 1; i >= Math.max(0, history.length() - 400); i--) {
                JSONObject h = history.optJSONObject(i);
                if (url.equals(h.optString("url"))) { h.put("t", t).put("visits", h.optInt("visits", 1) + 1); if (title != null && !title.isEmpty()) h.put("title", title); history.remove(i); history.put(h); saveHistory(); return; }
            }
            history.put(new JSONObject().put("url", url).put("title", title == null || title.isEmpty() ? url : title).put("t", t).put("visits", 1));
            if (history.length() > 5000) { JSONArray out = new JSONArray(); for (int i = history.length() - 5000; i < history.length(); i++) out.put(history.optJSONObject(i)); history = out; }
        } catch (Exception ignored) { }
        saveHistory();
    }

    // ------------------------------------------------------------------ passwords
    public List<JSONObject> passwordsFor(String origin) {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < passwords.length(); i++) { JSONObject p = passwords.optJSONObject(i); if (origin.equals(p.optString("origin"))) out.add(p); }
        out.sort((a, b) -> Long.compare(b.optLong("used"), a.optLong("used")));
        return out;
    }
    public JSONObject findPassword(String origin, String user) {
        for (int i = 0; i < passwords.length(); i++) { JSONObject p = passwords.optJSONObject(i); if (origin.equals(p.optString("origin")) && user.equals(p.optString("username"))) return p; }
        return null;
    }
    public void savePassword(String origin, String user, String pass) {
        try {
            JSONObject p = findPassword(origin, user);
            long t = now();
            if (p != null) p.put("password", pass).put("updated", t);
            else passwords.put(new JSONObject().put("id", uid()).put("origin", origin).put("username", user).put("password", pass).put("created", t).put("updated", t).put("used", t));
        } catch (Exception ignored) { }
        savePasswords();
    }
    public void removePassword(JSONObject p) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < passwords.length(); i++) if (passwords.optJSONObject(i) != p) out.put(passwords.optJSONObject(i));
        passwords = out; savePasswords();
    }
    public boolean isNever(String origin) { for (int i = 0; i < never.length(); i++) if (origin.equals(never.optString(i))) return true; return false; }
    public void addNever(String origin) { if (!isNever(origin)) { never.put(origin); savePasswords(); } }

    // ------------------------------------------------------------------ merging another device's data (same rules as the desktop app)
    public boolean mergeBookmarks(JSONObject remote) {
        boolean changed = false;
        Map<String, JSONObject> tomb = new HashMap<>();
        for (int i = 0; i < tombstones.length(); i++) { JSONObject t = tombstones.optJSONObject(i); tomb.put(tkey(t), t); }
        JSONArray rt = remote.optJSONArray("bookmarkTombstones");
        if (rt != null) for (int i = 0; i < rt.length(); i++) { JSONObject t = rt.optJSONObject(i); if (t == null) continue; String k = tkey(t); JSONObject l = tomb.get(k); if (l == null || l.optLong("t") < t.optLong("t")) { tomb.put(k, t); changed = true; } }
        List<JSONObject> all = new ArrayList<>();
        Map<String, JSONObject> byId = new HashMap<>(), byFu = new HashMap<>();
        for (int i = 0; i < bookmarks.length(); i++) { JSONObject b = bookmarks.optJSONObject(i); all.add(b); if (b.has("id")) byId.put(b.optString("id"), b); byFu.put(fu(b), b); }
        JSONArray rb = remote.optJSONArray("bookmarks");
        if (rb != null) for (int i = 0; i < rb.length(); i++) {
            JSONObject r = rb.optJSONObject(i); if (r == null || !r.has("url")) continue;
            JSONObject l = r.has("id") ? byId.get(r.optString("id")) : null; if (l == null) l = byFu.get(fu(r));
            if (l == null) { all.add(r); if (r.has("id")) byId.put(r.optString("id"), r); byFu.put(fu(r), r); changed = true; continue; }
            if (when(r) > when(l) && (!r.optString("title").equals(l.optString("title")) || !r.optString("folder", "").equals(l.optString("folder", "")) || !r.optString("url").equals(l.optString("url")))) {
                byFu.remove(fu(l));
                try { l.put("title", r.optString("title")).put("folder", r.optString("folder", "")).put("url", r.optString("url")).put("updated", r.optLong("updated")); } catch (Exception ignored) { }
                byFu.put(fu(l), l); changed = true;
            }
        }
        JSONArray merged = new JSONArray(); java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (JSONObject b : all) {
            JSONObject a = b.has("id") ? tomb.get("id:" + b.optString("id")) : null, u = tomb.get("url:" + b.optString("url"));
            if (Math.max(a == null ? 0 : a.optLong("t"), u == null ? 0 : u.optLong("t")) > when(b)) continue;
            String k = b.has("id") ? b.optString("id") : fu(b); if (!seen.add(k)) continue;
            merged.put(b);
        }
        if (merged.length() != bookmarks.length()) changed = true;
        JSONObject L = remote.optJSONObject("bookmarkLayout");
        if (L != null && L.optLong("t") > (layout == null ? 0 : layout.optLong("t"))) { layout = L; changed = true; }
        if (changed) {
            bookmarks = merged;
            List<JSONObject> ts = new ArrayList<>(tomb.values()); ts.sort((x, y) -> Long.compare(x.optLong("t"), y.optLong("t")));
            tombstones = new JSONArray(); for (int i = Math.max(0, ts.size() - 2000); i < ts.size(); i++) tombstones.put(ts.get(i));
            saveBookmarks();
        }
        return changed;
    }
    private static String tkey(JSONObject t) { return t.has("id") ? "id:" + t.optString("id") : "url:" + t.optString("url"); }
    private static String fu(JSONObject b) { return b.optString("folder", "") + "\n" + b.optString("url"); }
    private static long when(JSONObject b) { long u = b.optLong("updated"); return u != 0 ? u : b.optLong("added"); }

    public boolean mergeHistory(JSONArray remote) {
        if (remote == null) return false;
        Map<String, JSONObject> byUrl = new HashMap<>();
        for (int i = 0; i < history.length(); i++) byUrl.put(history.optJSONObject(i).optString("url"), history.optJSONObject(i));
        int n = 0;
        try {
            for (int i = 0; i < remote.length(); i++) {
                JSONObject h = remote.optJSONObject(i); if (h == null) continue; String url = h.optString("url");
                if (!url.startsWith("http")) continue;
                JSONObject x = byUrl.get(url);
                if (x == null) { JSONObject y = new JSONObject().put("url", url).put("title", h.optString("title", url)).put("t", h.optLong("t")).put("visits", Math.max(1, h.optInt("visits", 1))); history.put(y); byUrl.put(url, y); n++; }
                else if (h.optLong("t") > x.optLong("t")) { x.put("t", h.optLong("t")).put("visits", Math.max(x.optInt("visits", 1), h.optInt("visits", 1))); if (!h.optString("title").isEmpty()) x.put("title", h.optString("title")); n++; }
            }
        } catch (Exception ignored) { }
        if (n == 0) return false;
        List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < history.length(); i++) l.add(history.optJSONObject(i));
        l.sort((a, b) -> Long.compare(a.optLong("t"), b.optLong("t")));
        history = new JSONArray(); for (int i = Math.max(0, l.size() - 5000); i < l.size(); i++) history.put(l.get(i));
        saveHistory();
        return true;
    }

    public boolean mergePasswords(JSONArray remote) {
        if (remote == null) return false;
        boolean changed = false;
        try {
            for (int i = 0; i < remote.length(); i++) {
                JSONObject r = remote.optJSONObject(i); if (r == null || !r.has("origin") || !r.has("password")) continue;
                JSONObject l = findPassword(r.optString("origin"), r.optString("username"));
                if (l == null) { passwords.put(new JSONObject(r.toString())); changed = true; }
                else if (r.optLong("updated") > l.optLong("updated")) { String id = l.optString("id"); JSONArray names = r.names(); for (int k = 0; names != null && k < names.length(); k++) l.put(names.getString(k), r.get(names.getString(k))); l.put("id", id); changed = true; }
            }
        } catch (Exception ignored) { }
        if (changed) savePasswords();
        return changed;
    }

    /** the history list newest first, for sync (the desktop app sends at most 3000 too) */
    public JSONArray historyForSync() {
        JSONArray out = new JSONArray();
        for (int i = history.length() - 1; i >= 0 && out.length() < 3000; i--) out.put(history.optJSONObject(i));
        return out;
    }
}
