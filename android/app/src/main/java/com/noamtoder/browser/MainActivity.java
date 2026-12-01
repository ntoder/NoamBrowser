package com.noamtoder.browser;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * NoamBrowser for Android: tabs, private tabs, ad & tracker blocking, bookmarks, history,
 * downloads, find in page, desktop sites, full-screen video, and protected video (Netflix, Spotify).
 */
public class MainActivity extends Activity {

    // ------------------------------------------------------------------ state
    static class Tab {
        WebView wv; boolean priv; String title = "New tab"; String url = ""; int blocked = 0; boolean desktop = false;
    }
    private final List<Tab> tabs = new ArrayList<>();
    private Tab cur;
    private SharedPreferences prefs;
    private static final HashSet<String> BLOCK = new HashSet<>();
    private static volatile boolean blockLoaded = false;

    private EditText address;
    private TextView tabsBtn;
    private ProgressBar progress;
    private FrameLayout content;
    private LinearLayout findBar;
    private EditText findText;
    private TextView findCount;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingPerm;
    private GeolocationPermissions.Callback pendingGeo;
    private String pendingGeoOrigin;

    private static final int REQ_FILE = 1, REQ_MEDIA = 2, REQ_GEO = 3, REQ_STORAGE = 4;
    private static final String START = "about:blank#noam-start";
    private static final String ACCENT = "#6B4EFF";

    private static final String[][] ENGINES = {
            {"duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="},
            {"google", "Google", "https://www.google.com/search?q="},
            {"brave", "Brave Search", "https://search.brave.com/search?q="},
            {"startpage", "Startpage", "https://www.startpage.com/do/search?q="},
            {"bing", "Bing", "https://www.bing.com/search?q="},
    };

    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }
    private boolean dark() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }

    // ------------------------------------------------------------------ setup
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("noam", MODE_PRIVATE);
        loadBlocklist();
        buildUi();
        CookieManager.getInstance().setAcceptCookie(true);

        String[] restore = prefs.getBoolean("restore", true) ? prefs.getString("tabs", "").split("\n") : new String[0];
        for (String u : restore) if (u.startsWith("http")) newTab(u, false, false);
        if (!handleIntent(getIntent()) && tabs.isEmpty()) newTab(null, false, true);
        else if (cur == null && !tabs.isEmpty()) show(tabs.get(tabs.size() - 1));
    }

    private void loadBlocklist() {
        if (blockLoaded) return;
        new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("blocklist.txt")))) {
                String line;
                while ((line = r.readLine()) != null) { line = line.trim(); if (!line.isEmpty() && line.charAt(0) != '#') BLOCK.add(line); }
            } catch (Exception ignored) { }
            blockLoaded = true;
        }).start();
    }

    private void buildUi() {
        boolean dk = dark();
        int bg = dk ? Color.parseColor("#17142A") : Color.WHITE;
        int fieldBg = dk ? Color.parseColor("#2A2547") : Color.parseColor("#F1EEFA");
        int fg = dk ? Color.parseColor("#EDEAFB") : Color.parseColor("#1C1835");
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(4), dp(6));

        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("Search or type a web address");
        address.setTextSize(15);
        address.setTextColor(fg);
        address.setHintTextColor(dk ? Color.parseColor("#8C86AD") : Color.parseColor("#7A7495"));
        address.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(fieldBg); pill.setCornerRadius(dp(22));
        address.setBackground(pill);
        address.setPadding(dp(16), dp(9), dp(16), dp(9));
        address.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { go(address.getText().toString()); return true; }
            return false;
        });
        address.setOnFocusChangeListener((v, has) -> { if (!has) showUrl(); });
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        tabsBtn = new TextView(this);
        tabsBtn.setGravity(Gravity.CENTER);
        tabsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tabsBtn.setTextSize(13);
        tabsBtn.setTextColor(fg);
        GradientDrawable box = new GradientDrawable();
        box.setStroke(dp(2), fg); box.setCornerRadius(dp(6));
        tabsBtn.setBackground(box);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(28), dp(28));
        tlp.setMargins(dp(10), 0, dp(6), 0);
        tabsBtn.setOnClickListener(v -> showTabs());
        bar.addView(tabsBtn, tlp);

        ImageButton more = new ImageButton(this);
        more.setImageResource(android.R.drawable.ic_menu_more);
        more.setBackgroundColor(Color.TRANSPARENT);
        if (dk) more.setColorFilter(fg);
        more.setOnClickListener(this::showMenu);
        bar.addView(more, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(ACCENT)));
        root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // find in page
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setPadding(dp(8), dp(4), dp(4), dp(4));
        findBar.setVisibility(View.GONE);
        findText = new EditText(this);
        findText.setSingleLine(true); findText.setHint("Find in page"); findText.setTextColor(fg);
        findText.setOnEditorActionListener((v, id, ev) -> { if (cur != null) cur.wv.findNext(true); return true; });
        findText.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (cur != null) cur.wv.findAllAsync(s.toString()); }
            public void afterTextChanged(android.text.Editable e) { }
        });
        findBar.addView(findText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        findCount = new TextView(this); findCount.setTextColor(fg); findCount.setPadding(dp(8), 0, dp(8), 0);
        findBar.addView(findCount);
        findBar.addView(smallBtn("▲", v -> { if (cur != null) cur.wv.findNext(false); }));
        findBar.addView(smallBtn("▼", v -> { if (cur != null) cur.wv.findNext(true); }));
        findBar.addView(smallBtn("✕", v -> closeFind()));
        root.addView(findBar);

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(s.left, s.top, s.right, s.bottom);
            }
            return ins;
        });
        setContentView(root);
        // only after setContentView: before it the window has no insets controller (that crashed 3.3.3)
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false); // we pad for the status bar, nav bar and keyboard ourselves
            WindowInsetsController ic = getWindow().getInsetsController();
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (ic != null) ic.setSystemBarsAppearance(dk ? 0 : light, light);
        }
    }

    private TextView smallBtn(String t, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(t); b.setTextSize(18); b.setPadding(dp(10), dp(6), dp(10), dp(6)); b.setTextColor(dark() ? Color.WHITE : Color.parseColor("#1C1835"));
        b.setOnClickListener(l);
        return b;
    }

    // ------------------------------------------------------------------ tabs
    private Tab newTab(String url, boolean priv, boolean focus) { return newTab(url, priv, focus, false); }

    // popup: the page itself fills the new tab (window.open / target=_blank), so leave it empty
    private Tab newTab(String url, boolean priv, boolean focus, boolean popup) {
        Tab t = new Tab();
        t.priv = priv;
        t.wv = makeWebView(t);
        tabs.add(t);
        if (popup) t.url = ""; else if (url == null) openStart(t); else t.wv.loadUrl(url);
        if (url != null) t.url = url;
        show(t);
        if (focus && url == null) { address.requestFocus(); InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); address.postDelayed(() -> im.showSoftInput(address, 0), 150); }
        return t;
    }

    private void show(Tab t) {
        if (cur != null && cur != t) { cur.wv.onPause(); }
        cur = t;
        content.removeAllViews();
        if (t.wv.getParent() != null) ((ViewGroup) t.wv.getParent()).removeView(t.wv);
        content.addView(t.wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        t.wv.onResume();
        tabsBtn.setText(String.valueOf(tabs.size()));
        int accent = Color.parseColor(ACCENT);
        tabsBtn.setTextColor(t.priv ? accent : (dark() ? Color.parseColor("#EDEAFB") : Color.parseColor("#1C1835")));
        progress.setVisibility(View.INVISIBLE);
        showUrl();
    }

    private void closeTab(Tab t) {
        int i = tabs.indexOf(t);
        tabs.remove(t);
        content.removeView(t.wv);
        t.wv.stopLoading();
        t.wv.destroy();
        if (tabs.isEmpty()) { cur = null; newTab(null, false, false); return; }
        if (t == cur) { cur = null; show(tabs.get(Math.max(0, i - 1))); }
        tabsBtn.setText(String.valueOf(tabs.size()));
    }

    private void showTabs() {
        List<String> names = new ArrayList<>();
        for (Tab t : tabs) names.add((t == cur ? "● " : "") + (t.priv ? "🕶 " : "") + (TextUtils.isEmpty(t.title) ? t.url : t.title));
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        AlertDialog d = new AlertDialog.Builder(this).setTitle(tabs.size() + " tabs  ·  long-press to close").setView(list)
                .setPositiveButton("New tab", (x, y) -> newTab(null, false, true))
                .setNeutralButton("New private tab", (x, y) -> newTab(null, true, true))
                .setNegativeButton("Close all", (x, y) -> { for (Tab t : new ArrayList<>(tabs)) closeTab(t); })
                .create();
        list.setOnItemClickListener((p, v, pos, id) -> { show(tabs.get(pos)); d.dismiss(); });
        list.setOnItemLongClickListener((p, v, pos, id) -> { closeTab(tabs.get(pos)); d.dismiss(); if (tabs.size() > 1) showTabs(); return true; });
        d.show();
    }

    // ------------------------------------------------------------------ the web view
    private WebView makeWebView(Tab t) {
        WebView wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (Build.VERSION.SDK_INT >= 29) s.setForceDark(dark() ? WebSettings.FORCE_DARK_AUTO : WebSettings.FORCE_DARK_OFF);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        // Chrome's normal user agent without the "wv" mark, so sites (and Netflix) treat it like a real browser
        s.setUserAgentString(s.getUserAgentString().replace("; wv)", ")").replaceAll("Version/\\S+ ", ""));
        if (t.priv) { s.setCacheMode(WebSettings.LOAD_NO_CACHE); s.setSaveFormData(false); }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !prefs.getBoolean("block3p", true));

        wv.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                if (!req.isForMainFrame() && prefs.getBoolean("adblock", true) && isBlocked(req.getUrl().getHost())) {
                    t.blocked++;
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl(); String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
                if (sch.equals("http") || sch.equals("https") || sch.equals("about") || sch.equals("data") || sch.equals("blob")) return false;
                // mailto:, tel:, intent:, market:… open the right app
                try {
                    Intent i = sch.equals("intent") ? Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, u);
                    i.addCategory(Intent.CATEGORY_BROWSABLE); i.setComponent(null); i.setSelector(null);
                    startActivity(i);
                } catch (Exception e) {
                    if (sch.equals("intent")) {
                        try { String fb = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url"); if (fb != null) view.loadUrl(fb); } catch (Exception ignored) { }
                    }
                }
                return true;
            }
            @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
                t.blocked = 0; t.url = url;
                if (t == cur) { progress.setVisibility(View.VISIBLE); showUrl(); }
            }
            @Override public void onPageFinished(WebView view, String url) {
                t.url = url;
                if (t == cur) { progress.setVisibility(View.INVISIBLE); showUrl(); }
                if (!t.priv && url.startsWith("http")) addHistory(url, view.getTitle());
                if (url.startsWith(START)) fillStart(view);
                saveTabs();
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int p) { if (t == cur) progress.setProgress(p); }
            @Override public void onReceivedTitle(WebView view, String title) { t.title = title; }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { enterFull(v, cb); }
            @Override public void onHideCustomView() { exitFull(); }
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message msg) {
                if (!userGesture) return false; // no pop-ups the user didn't ask for
                Tab nt = newTab(null, t.priv, false, true);
                WebView.WebViewTransport tr = (WebView.WebViewTransport) msg.obj;
                tr.setWebView(nt.wv);
                msg.sendToTarget();
                return true;
            }
            @Override public void onCloseWindow(WebView window) { for (Tab x : tabs) if (x.wv == window) { closeTab(x); break; } }
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try { startActivityForResult(params.createIntent(), REQ_FILE); } catch (Exception e) { fileCallback = null; return false; }
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest req) { runOnUiThread(() -> askPermission(req)); }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                new AlertDialog.Builder(MainActivity.this).setMessage(Uri.parse(origin).getHost() + " wants to know your location.")
                        .setPositiveButton("Allow", (d, w) -> {
                            if (has(Manifest.permission.ACCESS_FINE_LOCATION)) cb.invoke(origin, true, false);
                            else { pendingGeo = cb; pendingGeoOrigin = origin; requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_GEO); }
                        })
                        .setNegativeButton("Block", (d, w) -> cb.invoke(origin, false, false)).show();
            }
        });

        wv.setDownloadListener((url, ua, disp, mime, len) -> download(url, ua, disp, mime));
        wv.setOnLongClickListener(v -> longPress(t));
        return wv;
    }

    private boolean isBlocked(String host) {
        if (host == null || !blockLoaded) return false;
        host = host.toLowerCase(Locale.ROOT);
        while (true) {
            if (BLOCK.contains(host)) return true;
            int dot = host.indexOf('.');
            if (dot < 0 || host.indexOf('.', dot + 1) < 0) return false;
            host = host.substring(dot + 1);
        }
    }

    // long-press a link or image: open in a new tab, copy, download
    private boolean longPress(Tab t) {
        WebView.HitTestResult h = t.wv.getHitTestResult();
        final String link = h.getExtra();
        int type = h.getType();
        if (link == null || type == WebView.HitTestResult.UNKNOWN_TYPE || type == WebView.HitTestResult.EDIT_TEXT_TYPE) return false;
        boolean img = type == WebView.HitTestResult.IMAGE_TYPE || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE;
        String[] items = img ? new String[]{"Open image in new tab", "Download image", "Copy image address"} : new String[]{"Open in new tab", "Open in private tab", "Copy link", "Share link"};
        new AlertDialog.Builder(this).setTitle(link).setItems(items, (d, w) -> {
            if (img) {
                if (w == 0) newTab(link, t.priv, false); else if (w == 1) download(link, null, null, null); else copy(link);
            } else {
                if (w == 0) { newTab(link, t.priv, false); show(t); toast("Opened in a new tab"); }
                else if (w == 1) newTab(link, true, false);
                else if (w == 2) copy(link);
                else share(link);
            }
        }).show();
        return true;
    }

    // ------------------------------------------------------------------ navigation
    private void go(String text) {
        text = text.trim();
        if (text.isEmpty() || cur == null) return;
        String url;
        if (text.matches("(?i)^(https?|about|data|view-source):.*")) url = text;
        else if (!text.contains(" ") && (text.matches("^[\\w.-]+\\.[a-zA-Z]{2,}(:\\d+)?(/.*)?$") || text.matches("^localhost(:\\d+)?(/.*)?$") || text.matches("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$"))) url = "https://" + text;
        else url = searchUrl(text);
        cur.wv.loadUrl(url);
        address.clearFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    private String searchUrl(String q) {
        String id = prefs.getString("engine", "duckduckgo");
        String base = ENGINES[0][2];
        for (String[] e : ENGINES) if (e[0].equals(id)) base = e[2];
        try { return base + URLEncoder.encode(q, "UTF-8"); } catch (Exception e) { return base + q; }
    }

    private void showUrl() {
        if (cur == null || address.hasFocus()) return;
        String u = cur.url == null ? "" : cur.url;
        address.setText(u.startsWith(START) || u.equals("about:blank") ? "" : u);
    }

    // the NoamBrowser start page, with your bookmarks and most-visited sites
    private void openStart(Tab t) {
        t.url = START; t.title = t.priv ? "Private tab" : "New tab";
        t.wv.loadDataWithBaseURL(START, startHtml(t.priv), "text/html", "utf-8", null);
    }
    private void fillStart(WebView v) { }

    private String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    private String startHtml(boolean priv) {
        boolean dk = dark();
        StringBuilder tiles = new StringBuilder();
        List<String[]> top = new ArrayList<>();
        try {
            JSONArray b = new JSONArray(prefs.getString("bookmarks", "[]"));
            for (int i = 0; i < b.length() && top.size() < 8; i++) top.add(new String[]{b.getJSONObject(i).optString("url"), b.getJSONObject(i).optString("title")});
            JSONArray h = new JSONArray(prefs.getString("history", "[]"));
            java.util.LinkedHashMap<String, Integer> hosts = new java.util.LinkedHashMap<>();
            java.util.HashMap<String, String[]> first = new java.util.HashMap<>();
            for (int i = h.length() - 1; i >= 0; i--) {
                JSONObject o = h.getJSONObject(i); String host = Uri.parse(o.optString("url")).getHost(); if (host == null) continue;
                Integer n = hosts.get(host); hosts.put(host, n == null ? 1 : n + 1);
                if (!first.containsKey(host)) first.put(host, new String[]{"https://" + host + "/", host.replaceFirst("^www\\.", "")});
            }
            List<java.util.Map.Entry<String, Integer>> es = new ArrayList<>(hosts.entrySet());
            es.sort((a, c) -> c.getValue() - a.getValue());
            for (java.util.Map.Entry<String, Integer> e : es) { if (top.size() >= 8) break; top.add(first.get(e.getKey())); }
        } catch (Exception ignored) { }
        for (String[] s : top) {
            String host = Uri.parse(s[0]).getHost(); if (host == null) continue;
            String letter = host.replaceFirst("^www\\.", "").substring(0, 1).toUpperCase(Locale.ROOT);
            tiles.append("<a class=t href=\"").append(esc(s[0])).append("\"><span>").append(esc(letter)).append("</span><b>").append(esc(TextUtils.isEmpty(s[1]) ? host : s[1])).append("</b></a>");
        }
        String bg = priv ? "#1B1330" : dk ? "#17142A" : "#FBFAFF", fg = priv || dk ? "#EDEAFB" : "#1C1835", tile = priv || dk ? "#2A2547" : "#F1EEFA";
        return "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'><title>" + (priv ? "Private tab" : "New tab") + "</title><style>"
                + "body{margin:0;font-family:system-ui,sans-serif;background:" + bg + ";color:" + fg + ";display:flex;flex-direction:column;align-items:center;padding:12vh 18px 30px}"
                + "h1{font-size:30px;margin:0 0 6px;letter-spacing:-.5px}h1 i{color:" + ACCENT + ";font-style:normal}p{opacity:.7;margin:0 0 26px;text-align:center;font-size:14px}"
                + ".g{display:grid;grid-template-columns:repeat(4,1fr);gap:14px 8px;width:100%;max-width:420px}"
                + ".t{display:flex;flex-direction:column;align-items:center;gap:6px;text-decoration:none;color:inherit;min-width:0}"
                + ".t span{width:52px;height:52px;border-radius:16px;background:" + tile + ";display:grid;place-items:center;font-weight:800;font-size:20px;color:" + ACCENT + "}"
                + ".t b{font-weight:500;font-size:12px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}"
                + "</style></head><body><h1>Noam<i>Browser</i></h1>"
                + (priv ? "<p>🕶 Private tab: NoamBrowser won’t save the sites you visit.</p>" : "<p>🛡 Ads and trackers are blocked.</p>")
                + "<div class=g>" + tiles + "</div></body></html>";
    }

    // ------------------------------------------------------------------ menu
    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, "New tab");
        m.add(0, 2, 0, "New private tab");
        if (cur != null && cur.wv.canGoForward()) m.add(0, 3, 0, "Forward →");
        m.add(0, 4, 0, "Reload");
        boolean web = cur != null && cur.url != null && cur.url.startsWith("http");
        if (web) {
            m.add(0, 5, 0, isBookmarked(cur.url) ? "★ Remove bookmark" : "☆ Bookmark this page");
            m.add(0, 6, 0, "Share");
            m.add(0, 7, 0, "Find in page");
            m.add(0, 8, 0, "Desktop site").setCheckable(true).setChecked(cur.desktop);
        }
        m.add(0, 9, 0, "Bookmarks");
        m.add(0, 10, 0, "History");
        m.add(0, 11, 0, "Downloads");
        if (web) m.add(0, 12, 0, "🛡 Blocked on this page: " + cur.blocked);
        m.add(0, 13, 0, "Settings");
        pm.setOnMenuItemClickListener(it -> { menuAction(it.getItemId()); return true; });
        pm.show();
    }

    private void menuAction(int id) {
        switch (id) {
            case 1: newTab(null, false, true); break;
            case 2: newTab(null, true, true); break;
            case 3: cur.wv.goForward(); break;
            case 4: if (cur.url == null || cur.url.startsWith(START)) openStart(cur); else cur.wv.reload(); break;
            case 5: toggleBookmark(); break;
            case 6: share(cur.url); break;
            case 7: findBar.setVisibility(View.VISIBLE); findText.requestFocus(); cur.wv.setFindListener((a, n, done) -> findCount.setText(n == 0 ? "0" : (a + 1) + "/" + n)); break;
            case 8: setDesktop(cur, !cur.desktop); break;
            case 9: showBookmarks(); break;
            case 10: showHistory(); break;
            case 11: startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
            case 12: toast(cur.blocked + " ads and trackers blocked on this page"); break;
            case 13: showSettings(); break;
        }
    }

    private void setDesktop(Tab t, boolean on) {
        t.desktop = on;
        WebSettings s = t.wv.getSettings();
        String ua = WebSettings.getDefaultUserAgent(this).replace("; wv)", ")").replaceAll("Version/\\S+ ", "");
        s.setUserAgentString(on ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " + ua.replaceAll(".*(Chrome/\\S+).*", "$1") + " Safari/537.36" : ua);
        s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        t.wv.reload();
    }

    private void closeFind() {
        findBar.setVisibility(View.GONE);
        if (cur != null) cur.wv.clearMatches();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(findText.getWindowToken(), 0);
    }

    private void showSettings() {
        String engine = prefs.getString("engine", "duckduckgo");
        String engineName = ENGINES[0][1];
        for (String[] e : ENGINES) if (e[0].equals(engine)) engineName = e[1];
        String[] items = {
                "Search engine: " + engineName,
                (prefs.getBoolean("adblock", true) ? "✓ " : "✗ ") + "Block ads and trackers",
                (prefs.getBoolean("block3p", true) ? "✓ " : "✗ ") + "Block third-party cookies",
                (prefs.getBoolean("restore", true) ? "✓ " : "✗ ") + "Reopen my tabs when I start",
                "Make NoamBrowser my default browser",
                "Clear browsing data…",
                "About NoamBrowser",
        };
        new AlertDialog.Builder(this).setTitle("Settings").setItems(items, (d, w) -> {
            switch (w) {
                case 0: {
                    String[] names = new String[ENGINES.length]; int sel = 0;
                    for (int i = 0; i < ENGINES.length; i++) { names[i] = ENGINES[i][1]; if (ENGINES[i][0].equals(engine)) sel = i; }
                    new AlertDialog.Builder(this).setTitle("Search engine").setSingleChoiceItems(names, sel, (dd, i) -> { prefs.edit().putString("engine", ENGINES[i][0]).apply(); dd.dismiss(); }).show();
                    break;
                }
                case 1: flip("adblock", true); break;
                case 2: {
                    flip("block3p", true);
                    for (Tab t : tabs) CookieManager.getInstance().setAcceptThirdPartyCookies(t.wv, !prefs.getBoolean("block3p", true));
                    break;
                }
                case 3: flip("restore", true); break;
                case 4: {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); toast("Tap “Browser app” and pick NoamBrowser"); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    break;
                }
                case 5: clearData(); break;
                case 6: {
                    String v = "";
                    try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
                    new AlertDialog.Builder(this).setTitle("NoamBrowser " + v).setMessage("A private browser by Noam. Ads and trackers are blocked, and nothing you do is sent to the developer.\n\nnoamtoder.com")
                            .setPositiveButton("OK", null).setNeutralButton("Check for updates", (x, y) -> newTab("https://github.com/ntoder/NoamBrowser/releases/latest", false, false)).show();
                    break;
                }
            }
        }).show();
    }

    private void flip(String k, boolean def) {
        boolean v = !prefs.getBoolean(k, def);
        prefs.edit().putBoolean(k, v).apply();
        toast((v ? "On: " : "Off: ") + k.replace("adblock", "blocking ads").replace("block3p", "blocking third-party cookies").replace("restore", "reopening tabs"));
    }

    private void clearData() {
        String[] items = {"History", "Cookies and site data", "Cached images and files"};
        boolean[] on = {true, true, true};
        new AlertDialog.Builder(this).setTitle("Clear browsing data").setMultiChoiceItems(items, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Clear", (d, w) -> {
                    if (on[0]) { prefs.edit().putString("history", "[]").apply(); for (Tab t : tabs) t.wv.clearHistory(); WebViewDatabase.getInstance(this).clearFormData(); }
                    if (on[1]) { CookieManager.getInstance().removeAllCookies(null); WebStorage.getInstance().deleteAllData(); }
                    if (on[2]) for (Tab t : tabs) t.wv.clearCache(true);
                    toast("Cleared");
                }).setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ bookmarks & history (kept on this phone)
    private JSONArray arr(String k) { try { return new JSONArray(prefs.getString(k, "[]")); } catch (Exception e) { return new JSONArray(); } }

    private boolean isBookmarked(String url) {
        JSONArray b = arr("bookmarks");
        for (int i = 0; i < b.length(); i++) if (url.equals(b.optJSONObject(i).optString("url"))) return true;
        return false;
    }

    private void toggleBookmark() {
        JSONArray b = arr("bookmarks"), out = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < b.length(); i++) { JSONObject o = b.optJSONObject(i); if (cur.url.equals(o.optString("url"))) removed = true; else out.put(o); }
        if (!removed) {
            try { out.put(new JSONObject().put("url", cur.url).put("title", TextUtils.isEmpty(cur.title) ? cur.url : cur.title)); } catch (Exception ignored) { }
        }
        prefs.edit().putString("bookmarks", out.toString()).apply();
        toast(removed ? "Bookmark removed" : "Bookmarked ★");
    }

    private void showBookmarks() {
        JSONArray b = arr("bookmarks");
        if (b.length() == 0) { toast("No bookmarks yet. Use ☆ in the menu to add one."); return; }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < b.length(); i++) names.add("★ " + b.optJSONObject(i).optString("title"));
        listDialog("Bookmarks · long-press to delete", names, pos -> cur.wv.loadUrl(b.optJSONObject(pos).optString("url")), pos -> {
            JSONArray out = new JSONArray(); for (int i = 0; i < b.length(); i++) if (i != pos) out.put(b.optJSONObject(i));
            prefs.edit().putString("bookmarks", out.toString()).apply(); toast("Deleted"); showBookmarks();
        });
    }

    private void addHistory(String url, String title) {
        JSONArray h = arr("history");
        if (h.length() > 0 && url.equals(h.optJSONObject(h.length() - 1).optString("url"))) return;
        try { h.put(new JSONObject().put("url", url).put("title", title == null ? url : title).put("t", System.currentTimeMillis())); } catch (Exception ignored) { }
        JSONArray out = h;
        if (h.length() > 1500) { out = new JSONArray(); for (int i = h.length() - 1500; i < h.length(); i++) out.put(h.optJSONObject(i)); }
        prefs.edit().putString("history", out.toString()).apply();
    }

    private void showHistory() {
        JSONArray h = arr("history");
        if (h.length() == 0) { toast("No history yet"); return; }
        List<String> names = new ArrayList<>(); List<String> urls = new ArrayList<>();
        java.text.DateFormat df = android.text.format.DateFormat.getTimeFormat(this);
        for (int i = h.length() - 1; i >= 0 && names.size() < 300; i--) {
            JSONObject o = h.optJSONObject(i);
            names.add(df.format(new java.util.Date(o.optLong("t"))) + "  " + o.optString("title")); urls.add(o.optString("url"));
        }
        listDialog("History", names, pos -> cur.wv.loadUrl(urls.get(pos)), null);
    }

    interface IntCb { void run(int i); }

    private void listDialog(String title, List<String> items, IntCb tap, IntCb longTap) {
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, items));
        AlertDialog d = new AlertDialog.Builder(this).setTitle(title).setView(list).setNegativeButton("Close", null).create();
        list.setOnItemClickListener((p, v, pos, id) -> { d.dismiss(); tap.run(pos); });
        if (longTap != null) list.setOnItemLongClickListener((p, v, pos, id) -> { d.dismiss(); longTap.run(pos); return true; });
        d.show();
    }

    // ------------------------------------------------------------------ downloads
    private String pendingDl;
    private void download(String url, String ua, String disp, String mime) {
        if (!url.startsWith("http")) { toast("This file can’t be downloaded here."); return; }
        if (Build.VERSION.SDK_INT < 29 && !has(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            pendingDl = url; requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE); return;
        }
        try {
            String name = URLUtil.guessFileName(url, disp, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) r.addRequestHeader("Cookie", cookies);
            r.addRequestHeader("User-Agent", ua != null ? ua : cur.wv.getSettings().getUserAgentString());
            if (mime != null) r.setMimeType(mime);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            toast("Downloading " + name);
        } catch (Exception e) { toast("Couldn’t download: " + e.getMessage()); }
    }

    // ------------------------------------------------------------------ permissions (camera, mic, location, Netflix)
    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private void askPermission(PermissionRequest req) {
        List<String> res = new ArrayList<>();
        for (String r : req.getResources()) res.add(r);
        // protected video (Netflix, Spotify, Disney+…) is allowed without asking, like Chrome does
        if (res.size() == 1 && res.get(0).equals(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) { req.grant(req.getResources()); return; }
        List<String> android = new ArrayList<>(); List<String> words = new ArrayList<>();
        if (res.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) { android.add(Manifest.permission.CAMERA); words.add("camera"); }
        if (res.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { android.add(Manifest.permission.RECORD_AUDIO); words.add("microphone"); }
        if (words.isEmpty()) { req.grant(req.getResources()); return; }
        new AlertDialog.Builder(this).setMessage(req.getOrigin().getHost() + " wants to use your " + TextUtils.join(" and ", words) + ".")
                .setPositiveButton("Allow", (d, w) -> {
                    List<String> need = new ArrayList<>(); for (String p : android) if (!has(p)) need.add(p);
                    if (need.isEmpty()) req.grant(req.getResources());
                    else { pendingPerm = req; requestPermissions(need.toArray(new String[0]), REQ_MEDIA); }
                })
                .setNegativeButton("Block", (d, w) -> req.deny()).setOnCancelListener(d -> req.deny()).show();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        boolean ok = results.length > 0;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
        if (code == REQ_MEDIA && pendingPerm != null) { if (ok) pendingPerm.grant(pendingPerm.getResources()); else pendingPerm.deny(); pendingPerm = null; }
        if (code == REQ_GEO && pendingGeo != null) { pendingGeo.invoke(pendingGeoOrigin, ok, false); pendingGeo = null; }
        if (code == REQ_STORAGE && pendingDl != null) { String u = pendingDl; pendingDl = null; if (ok) download(u, null, null, null); }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_FILE && fileCallback != null) { fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data)); fileCallback = null; }
    }

    // ------------------------------------------------------------------ full-screen video
    private void enterFull(View v, WebChromeClient.CustomViewCallback cb) {
        if (fullView != null) { cb.onCustomViewHidden(); return; }
        fullView = v; fullCallback = cb;
        v.setBackgroundColor(Color.BLACK);
        ((FrameLayout) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
            getWindow().getInsetsController().setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void exitFull() {
        if (fullView == null) return;
        ((FrameLayout) getWindow().getDecorView()).removeView(fullView);
        fullView = null;
        if (fullCallback != null) fullCallback.onCustomViewHidden();
        fullCallback = null;
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) getWindow().getInsetsController().show(WindowInsets.Type.systemBars());
        else getWindow().getDecorView().setSystemUiVisibility(0);
    }

    // ------------------------------------------------------------------ links from other apps
    @Override
    protected void onNewIntent(Intent intent) { super.onNewIntent(intent); handleIntent(intent); }

    private boolean handleIntent(Intent i) {
        if (i == null) return false;
        String a = i.getAction();
        if (Intent.ACTION_VIEW.equals(a) && i.getData() != null) { newTab(i.getDataString(), false, false); return true; }
        String q = null;
        if (Intent.ACTION_WEB_SEARCH.equals(a)) q = i.getStringExtra("query");
        if (Intent.ACTION_SEND.equals(a)) q = i.getStringExtra(Intent.EXTRA_TEXT);
        if (q != null && !q.trim().isEmpty()) {
            q = q.trim();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(q);
            newTab(m.find() ? m.group() : searchUrl(q), false, false);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ lifecycle
    private void saveTabs() {
        StringBuilder sb = new StringBuilder();
        for (Tab t : tabs) if (!t.priv && t.url != null && t.url.startsWith("http")) sb.append(t.url).append('\n');
        prefs.edit().putString("tabs", sb.toString()).apply();
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFull(); return; }
        if (findBar.getVisibility() == View.VISIBLE) { closeFind(); return; }
        if (address.hasFocus()) { address.clearFocus(); content.requestFocus(); return; }
        if (cur != null && cur.wv.canGoBack()) { cur.wv.goBack(); return; }
        if (cur != null && tabs.size() > 1) { closeTab(cur); return; }
        super.onBackPressed();
    }

    @Override protected void onPause() { super.onPause(); saveTabs(); CookieManager.getInstance().flush(); if (cur != null) cur.wv.onPause(); }
    @Override protected void onResume() { super.onResume(); if (cur != null) cur.wv.onResume(); }
    @Override protected void onDestroy() { for (Tab t : tabs) t.wv.destroy(); super.onDestroy(); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private void copy(String s) { ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("link", s)); toast("Copied"); }
    private void share(String s) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), "Share")); }
}
