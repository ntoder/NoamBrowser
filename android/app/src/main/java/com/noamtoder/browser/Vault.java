package com.noamtoder.browser;

import android.content.SharedPreferences;
import android.os.Build;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * NoamAccount on Android — the same account and the same zero-knowledge encryption as the desktop app and noamtoder.com:
 * your password becomes two keys on this phone (a "login key" sent to the server and a "lock key" that never leaves it),
 * and everything is compressed and locked (AES-GCM) before it's uploaded. This phone is one more device on your account.
 */
public class Vault {
    static final String SERVER = "https://noambrowser-accounts.noam-2d9.workers.dev";
    static final int ITER = 600000;

    private final SharedPreferences prefs;
    private final Data data;
    public String user, auth; private byte[] enc;
    public long last; public String error = "";
    public JSONArray devices = new JSONArray();

    public Vault(SharedPreferences prefs, Data data) {
        this.prefs = prefs; this.data = data;
        try {
            String s = prefs.getString("account", null);
            if (s != null) { JSONObject o = new JSONObject(Data.decrypt(s)); user = o.getString("user"); auth = o.getString("auth"); enc = Base64.decode(o.getString("enc"), Base64.NO_WRAP); }
        } catch (Exception e) { user = null; }
        last = prefs.getLong("syncLast", 0);
        try { devices = new JSONArray(prefs.getString("devices", "[]")); } catch (Exception ignored) { }
    }

    public boolean signedIn() { return user != null; }
    public boolean syncPasswords() { return prefs.getBoolean("syncPasswords", true); }
    public boolean syncHistory() { return prefs.getBoolean("syncHistory", true); }

    public String deviceId() {
        String id = prefs.getString("deviceId", null);
        if (id == null) { byte[] b = new byte[6]; new SecureRandom().nextBytes(b); StringBuilder s = new StringBuilder("d-android-"); for (byte x : b) s.append(String.format("%02x", x)); id = s.toString(); prefs.edit().putString("deviceId", id).apply(); }
        return id;
    }
    public static String deviceName() {
        String m = Build.MODEL == null ? "" : Build.MODEL; String b = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        String name = m.toLowerCase().startsWith(b.toLowerCase()) ? m : (b.isEmpty() ? m : Character.toUpperCase(b.charAt(0)) + b.substring(1) + " " + m);
        return "Android · " + name.trim();
    }

    // ------------------------------------------------------------------ keys and locking (matches src/account.js)
    static byte[][] derive(String user, String password) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), ("noambrowser-account-v1:" + user).getBytes(StandardCharsets.UTF_8), ITER, 512);
        byte[] bits = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        byte[] a = new byte[32], e = new byte[32]; System.arraycopy(bits, 0, a, 0, 32); System.arraycopy(bits, 32, e, 0, 32);
        return new byte[][]{a, e};
    }
    String lock(JSONObject obj) throws Exception {
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        try (GZIPOutputStream g = new GZIPOutputStream(z)) { g.write(obj.toString().getBytes(StandardCharsets.UTF_8)); }
        byte[] iv = new byte[12]; new SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(enc, "AES"), new GCMParameterSpec(128, iv));
        byte[] out = c.doFinal(z.toByteArray()); // ciphertext + 16-byte tag
        byte[] all = new byte[12 + out.length];
        System.arraycopy(iv, 0, all, 0, 12);
        System.arraycopy(out, out.length - 16, all, 12, 16);              // the vault format puts the tag first…
        System.arraycopy(out, 0, all, 28, out.length - 16);              // …then the ciphertext
        return "NBA1." + Base64.encodeToString(all, Base64.NO_WRAP);
    }
    JSONObject unlock(String s) throws Exception {
        if (s == null || !s.startsWith("NBA1.")) throw new Exception("not a NoamBrowser vault");
        byte[] b = Base64.decode(s.substring(5), Base64.DEFAULT);
        byte[] ct = new byte[b.length - 12]; // ciphertext + tag, the way Java wants it
        System.arraycopy(b, 28, ct, 0, b.length - 28); System.arraycopy(b, 12, ct, b.length - 28, 16);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(enc, "AES"), new GCMParameterSpec(128, b, 0, 12));
        byte[] pt = c.doFinal(ct);
        try (GZIPInputStream g = new GZIPInputStream(new ByteArrayInputStream(pt))) { return new JSONObject(new String(readAll(g), StandardCharsets.UTF_8)); }
    }
    private static byte[] readAll(InputStream in) throws Exception { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) o.write(buf, 0, n); return o.toByteArray(); }

    // ------------------------------------------------------------------ the account server
    static class ApiError extends Exception { final int status; ApiError(String m, int s) { super(m); status = s; } }
    private JSONObject api(String method, String path, JSONObject body, boolean withAuth) throws Exception {
        HttpURLConnection h;
        try { h = (HttpURLConnection) new URL(SERVER + path).openConnection(); } catch (Exception e) { throw new ApiError("Can’t reach the account server. Check your internet connection.", 0); }
        h.setRequestMethod(method); h.setConnectTimeout(15000); h.setReadTimeout(30000);
        h.setRequestProperty("content-type", "application/json");
        if (withAuth) h.setRequestProperty("authorization", "Basic " + Base64.encodeToString((user + ":" + auth).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        try {
            if (body != null) { h.setDoOutput(true); try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); } }
            int code = h.getResponseCode();
            InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
            JSONObject j; try { j = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8)); } catch (Exception e) { j = new JSONObject(); }
            if (code >= 400) throw new ApiError(j.optString("error", "Server error (" + code + ")"), code);
            return j;
        } catch (ApiError e) { throw e; }
        catch (Exception e) { throw new ApiError("Can’t reach the account server. Check your internet connection.", 0); }
        finally { h.disconnect(); }
    }

    // ------------------------------------------------------------------ signing in and out (call from a background thread)
    public static boolean userOk(String u) { return u.matches("^[a-z0-9][a-z0-9_.-]{2,31}$"); }

    public void signIn(String u, String password, boolean create) throws Exception {
        u = u.trim().toLowerCase();
        if (!userOk(u)) throw new Exception("Usernames are 3–32 letters, numbers, dots, dashes or underscores.");
        if (create && password.length() < 8) throw new Exception("Use a password of at least 8 characters.");
        byte[][] k = derive(u, password);
        String a = Base64.encodeToString(k[0], Base64.NO_WRAP);
        api("POST", create ? "/v1/register" : "/v1/login", new JSONObject().put("user", u).put("auth", a), false);
        user = u; auth = a; enc = k[1];
        prefs.edit().putString("account", Data.encrypt(new JSONObject().put("user", u).put("auth", a).put("enc", Base64.encodeToString(enc, Base64.NO_WRAP)).toString())).apply();
        sync();
    }

    public void signOut(boolean removeDevice) {
        if (removeDevice && signedIn()) { try { api("DELETE", "/v1/vaults/" + deviceId(), null, true); } catch (Exception ignored) { } }
        user = null; auth = null; enc = null; devices = new JSONArray(); last = 0;
        prefs.edit().remove("account").remove("devices").remove("syncLast").apply();
    }

    private JSONObject snapshot() throws Exception {
        JSONObject s = new JSONObject()
                .put("device", new JSONObject().put("id", deviceId()).put("name", deviceName()).put("platform", "android"))
                .put("written", Data.now())
                .put("settingsUpdated", 0).put("settings", new JSONObject()) // the phone never changes your desktop settings
                .put("bookmarks", data.bookmarks).put("bookmarkTombstones", data.tombstones);
        if (data.layout != null) s.put("bookmarkLayout", data.layout);
        if (syncPasswords()) s.put("passwords", data.passwords);
        if (syncHistory()) s.put("history", data.historyForSync());
        return s;
    }

    /** returns what changed: "bookmarks", "history", "passwords" (comma separated), or "" */
    public synchronized String sync() throws Exception {
        if (!signedIn()) return "";
        StringBuilder got = new StringBuilder();
        try {
            JSONArray vaults = api("GET", "/v1/vaults", null, true).optJSONArray("vaults");
            String me = deviceId();
            for (int i = 0; vaults != null && i < vaults.length(); i++) {
                JSONObject v = vaults.getJSONObject(i);
                if (me.equals(v.optString("device"))) continue;
                try {
                    JSONObject r = unlock(v.optString("blob"));
                    if (data.mergeBookmarks(r) && got.indexOf("bookmarks") < 0) got.append("bookmarks,");
                    if (syncHistory() && data.mergeHistory(r.optJSONArray("history")) && got.indexOf("history") < 0) got.append("history,");
                    if (syncPasswords() && data.mergePasswords(r.optJSONArray("passwords")) && got.indexOf("passwords") < 0) got.append("passwords,");
                } catch (Exception ignored) { } // a vault from an older or broken copy: skip it
            }
            JSONObject out = api("PUT", "/v1/vaults/" + me, new JSONObject().put("name", deviceName()).put("blob", lock(snapshot())), true);
            devices = out.optJSONArray("devices") == null ? new JSONArray() : out.optJSONArray("devices");
            last = Data.now(); error = "";
            prefs.edit().putLong("syncLast", last).putString("devices", devices.toString()).apply();
        } catch (ApiError e) {
            if (e.status == 401) { signOut(false); error = "Your password was changed on another device. Sign in again."; }
            else error = e.getMessage();
            throw e;
        }
        return got.toString();
    }
}
