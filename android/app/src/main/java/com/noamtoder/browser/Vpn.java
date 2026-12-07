package com.noamtoder.browser;

import android.content.Context;
import android.content.SharedPreferences;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import com.wireguard.crypto.KeyPair;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * NoamBrowser's built-in VPN on Android — the same free Cloudflare WARP connection as the desktop app (src/vpn.js):
 * NoamBrowser makes its own WARP key on this phone, then sends only NoamBrowser's traffic through an encrypted
 * WireGuard tunnel. Other apps on the phone are not affected.
 */
public class Vpn {
    static final String API = "https://api.cloudflareclient.com/v0a2158";
    static final String PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=";

    public interface Listener { void changed(String state, String detail); }

    private final Context ctx;
    private final SharedPreferences prefs;
    private GoBackend backend;
    private final Tunnel tunnel = new Tunnel() {
        @Override public String getName() { return "noambrowser"; }
        @Override public void onStateChange(State s) { }
    };
    public volatile String state = "off", detail = "";
    public Listener listener;

    public Vpn(Context c, SharedPreferences prefs) { this.ctx = c.getApplicationContext(); this.prefs = prefs; }

    private void set(String s, String d) { state = s; detail = d; android.util.Log.i("NoamVPN", s + " " + d); if (listener != null) listener.changed(s, d); }

    /** Make (once) this phone's own WARP device: a WireGuard key pair registered with Cloudflare. */
    private JSONObject account(boolean fresh) throws Exception {
        if (!fresh) { try { JSONObject a = new JSONObject(Data.decrypt(prefs.getString("warp", ""))); if (a.has("privateKey")) return a; } catch (Exception ignored) { } }
        set("connecting", "Creating your private WARP key");
        KeyPair keys = new KeyPair();
        JSONObject body = new JSONObject().put("key", keys.getPublicKey().toBase64()).put("install_id", "").put("fcm_token", "")
                .put("tos", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US) {{ setTimeZone(java.util.TimeZone.getTimeZone("UTC")); }}.format(new java.util.Date()))
                .put("model", "PC").put("serial_number", "").put("locale", "en_US").put("type", "Android");
        HttpURLConnection h = (HttpURLConnection) new URL(API + "/reg").openConnection();
        h.setRequestMethod("POST"); h.setDoOutput(true); h.setConnectTimeout(15000); h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "okhttp/3.12.1"); h.setRequestProperty("CF-Client-Version", "a-6.10-2158"); h.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        int code = h.getResponseCode();
        if (code == 429) throw new Exception("Cloudflare is busy making new WARP keys. Wait a minute and try again.");
        if (code >= 400) throw new Exception("Cloudflare refused the WARP sign-up (" + code + ").");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
        JSONObject j = new JSONObject(sb.toString()); if (j.has("result")) j = j.getJSONObject("result");
        JSONObject cfg = j.optJSONObject("config"); JSONObject peer = cfg != null && cfg.optJSONArray("peers") != null ? cfg.getJSONArray("peers").optJSONObject(0) : null;
        JSONObject addr = cfg != null && cfg.optJSONObject("interface") != null ? cfg.getJSONObject("interface").optJSONObject("addresses") : null;
        String endpoint = peer != null && peer.optJSONObject("endpoint") != null ? peer.getJSONObject("endpoint").optString("host", "") : "";
        JSONObject a = new JSONObject()
                .put("privateKey", keys.getPrivateKey().toBase64())
                .put("peerKey", peer != null && !peer.optString("public_key").isEmpty() ? peer.optString("public_key") : PEER_KEY)
                .put("endpoint", endpoint.isEmpty() ? "engage.cloudflareclient.com:2408" : endpoint)
                .put("v4", addr != null ? addr.optString("v4", "172.16.0.2") : "172.16.0.2")
                .put("v6", addr != null ? addr.optString("v6", "") : "");
        prefs.edit().putString("warp", Data.encrypt(a.toString())).apply();
        return a;
    }

    private Config config(JSONObject a, String endpoint) throws Exception {
        String addrs = a.getString("v4") + "/32" + (a.optString("v6").isEmpty() ? "" : ", " + a.getString("v6") + "/128");
        String text = "[Interface]\nPrivateKey = " + a.getString("privateKey") + "\nAddress = " + addrs + "\nDNS = 1.1.1.1, 1.0.0.1\nMTU = 1280\n"
                + "IncludedApplications = " + ctx.getPackageName() + "\n\n"   // only NoamBrowser goes through the VPN
                + "[Peer]\nPublicKey = " + a.getString("peerKey") + "\nEndpoint = " + endpoint + "\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n";
        return Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    /** Call from a background thread, after the user allowed NoamBrowser to make VPN connections. */
    public void connect() {
        try {
            set("connecting", "Connecting");
            if (backend == null) backend = new GoBackend(ctx);
            JSONObject a = account(false);
            String[] endpoints = {a.optString("endpoint"), "162.159.192.1:2408", "162.159.193.10:2408", "engage.cloudflareclient.com:2408"};
            Exception last = null;
            for (int i = 0; i < endpoints.length; i++) {
                try {
                    backend.setState(tunnel, Tunnel.State.UP, config(a, endpoints[i]));
                    String trace = trace();
                    if (trace != null && trace.contains("warp=")) {
                        String loc = trace.replaceAll("(?s).*\\bloc=([A-Z]{2}).*", "$1"), colo = trace.replaceAll("(?s).*\\bcolo=([A-Z]{3}).*", "$1");
                        prefs.edit().putBoolean("vpnOn", true).apply();
                        set("on", "Protected by WARP · " + colo + " " + flag(loc));
                        return;
                    }
                    last = new Exception("The VPN connected but no traffic got through.");
                } catch (Exception e) { last = e; }
                if (i == 1) { try { a = account(true); } catch (Exception ignored) { } } // an old key may have been removed by Cloudflare
            }
            try { backend.setState(tunnel, Tunnel.State.DOWN, null); } catch (Exception ignored) { }
            set("error", last == null ? "Couldn’t connect." : String.valueOf(last.getMessage()));
        } catch (Exception e) { set("error", String.valueOf(e.getMessage())); }
    }

    public void disconnect() {
        try { if (backend != null) backend.setState(tunnel, Tunnel.State.DOWN, null); } catch (Exception ignored) { }
        prefs.edit().putBoolean("vpnOn", false).apply();
        set("off", "");
    }

    private static String trace() {
        for (int i = 0; i < 4; i++) {
            try {
                Thread.sleep(800 + i * 700L);
                HttpURLConnection h = (HttpURLConnection) new URL("https://www.cloudflare.com/cdn-cgi/trace").openConnection();
                h.setConnectTimeout(6000); h.setReadTimeout(6000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream()))) { String l; while ((l = r.readLine()) != null) sb.append(l).append('\n'); }
                if (sb.indexOf("warp=on") >= 0 || sb.indexOf("warp=plus") >= 0) return sb.toString();
            } catch (Exception ignored) { }
        }
        return null;
    }
    private static String flag(String cc) {
        if (cc == null || cc.length() != 2) return "";
        return new String(Character.toChars(0x1F1E6 + cc.charAt(0) - 'A')) + new String(Character.toChars(0x1F1E6 + cc.charAt(1) - 'A'));
    }
}
