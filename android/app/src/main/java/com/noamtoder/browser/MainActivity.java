package com.noamtoder.browser;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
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
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * NoamBrowser for Android: tabs (with a tab grid), private tabs with separate logins, ad & tracker blocking, bookmarks with
 * folders, history, passwords, NoamAccount sync with your computers, dark mode, reader view, Hebrew, downloads, find in page,
 * desktop sites, full-screen video, protected video (Netflix, Spotify), home-screen shortcuts and in-app updates.
 */
public class MainActivity extends Activity {

    // ------------------------------------------------------------------ state
    static class Tab {
        long used = System.currentTimeMillis();
        WebView wv; boolean priv; String title = ""; String url = ""; int blocked = 0; boolean desktop = false;
        Bitmap thumb, icon; boolean loginOffered = false; String lastCaptured = ""; volatile String host = ""; String generated; volatile boolean playing;
    }
    private final List<Tab> tabs = new ArrayList<>();
    private Tab cur;
    private SharedPreferences prefs;
    private Data data;
    private Vault vault;
    private Vpn vpn;
    private TextView vpnBadge;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static final HashSet<String> BLOCK = new HashSet<>();
    private static volatile boolean blockLoaded = false;
    private final java.util.Set<String> allowSites = java.util.concurrent.ConcurrentHashMap.newKeySet(); // sites where you turned blocking off
    private final java.util.concurrent.atomic.AtomicLong totalBlocked = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger> trackers = new java.util.concurrent.ConcurrentHashMap<>(), days = new java.util.concurrent.ConcurrentHashMap<>();
    private boolean darkUi;
    private boolean profilesOk;

    private EditText address;
    private TextView tabsBtn, shieldChip;
    private ImageView backBtn, fwdBtn, lockIcon, micBtn;
    private LinearLayout bottom; private View bottomLine;
    private ProgressBar progress;
    private SwipeRefreshLayout swipe;
    private FrameLayout content;
    private LinearLayout findBar, promptBar;
    private TextView promptText;
    private EditText findText;
    private TextView findCount;
    private ListPopupWindow suggest;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingPerm;
    private GeolocationPermissions.Callback pendingGeo;
    private String pendingGeoOrigin;
    private Runnable afterUnlock, afterLockFail;
    private boolean locking = false;

    private static final int REQ_FILE = 1, REQ_MEDIA = 2, REQ_GEO = 3, REQ_STORAGE = 4, REQ_UNLOCK = 5, REQ_VOICE = 6, REQ_VPN = 7;
    private static final String START = "about:blank#noam-start";
    private static final String ACCENT = "#6B4EFF";
    private static final String PRIVATE_PROFILE = "noam-private";
    private static final String MOBILE = "Mobile bookmarks";

    private static final String[][] ENGINES = {
            {"duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="},
            {"google", "Google", "https://www.google.com/search?q="},
            {"brave", "Brave Search", "https://search.brave.com/search?q="},
            {"startpage", "Startpage", "https://www.startpage.com/do/search?q="},
            {"bing", "Bing", "https://www.bing.com/search?q="},
    };

    private static String t(String s) { return T.t(s); }
    private static String f(String s, Object... a) { return T.f(s, a); }
    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }
    private boolean systemDark() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    private int fg() { return darkUi ? Color.parseColor("#EDEAFB") : Color.parseColor("#1C1835"); }
    private int bg() { return darkUi ? Color.parseColor("#17142A") : Color.WHITE; }
    private int soft() { return darkUi ? Color.parseColor("#2A2547") : Color.parseColor("#F1EEFA"); }

    // ------------------------------------------------------------------ setup
    @Override
    protected void onCreate(Bundle saved) {
        prefs = getSharedPreferences("noam", MODE_PRIVATE);
        String dark = prefs.getString("dark", "auto");
        darkUi = "on".equals(dark) || ("auto".equals(dark) && systemDark());
        // a dark theme is what lets web pages be darkened too
        setTheme(darkUi ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        super.onCreate(saved);
        T.setLanguage(prefs.getString("lang", "auto"));
        data = new Data(this);
        vault = new Vault(prefs, data);
        vpn = new Vpn(this, prefs);
        vpn.listener = (st, det) -> ui.post(() -> {
            updateVpnBadge();
            if (st.equals("on")) toast("🛡 " + t("VPN on") + " · " + det.replace("Protected by WARP · ", ""));
            else if (st.equals("error")) new AlertDialog.Builder(this).setTitle("🛡 VPN").setMessage(t("The VPN couldn’t connect.") + "\n\n" + det).setPositiveButton(t("OK"), null).show();
        });
        migrateOld();
        profilesOk = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        if (profilesOk) { try { ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE); } catch (Exception ignored) { } } // private logins never outlive the app
        loadBlocklist();
        allowSites.addAll(prefs.getStringSet("adAllow", new HashSet<>()));
        totalBlocked.set(prefs.getLong("totalBlocked", 0));
        loadStats();
        buildUi();
        CookieManager.getInstance().setAcceptCookie(true);

        String[] restore = prefs.getBoolean("restore", true) ? prefs.getString("tabs", "").split("\n") : new String[0];
        long weekAgo = System.currentTimeMillis() - 7L * 86400000; int closedOld = 0;
        for (String line : restore) {
            String[] parts = line.split("\t"); String u = parts[0];
            long used = parts.length > 1 ? parseLong(parts[1]) : System.currentTimeMillis();
            if (!u.startsWith("http")) continue;
            if (prefs.getBoolean("closeOld", false) && used < weekAgo) { closedOld++; continue; }
            newTab(u, false, false).used = used;
        }
        if (closedOld > 0) { final int n = closedOld; ui.postDelayed(() -> toast(f("Closed {0} tabs you hadn’t used for a week", n)), 1500); }
        if (!handleIntent(getIntent()) && tabs.isEmpty()) newTab(null, false, false);
        else if (cur == null && !tabs.isEmpty()) show(tabs.get(tabs.size() - 1));

        if (vault.signedIn()) syncSoon(1500);
        if (prefs.getBoolean("vpnOn", false) && android.net.VpnService.prepare(this) == null) new Thread(vpn::connect).start(); // reconnect if it was on
        ui.postDelayed(periodic, 5 * 60_000);
        if (System.currentTimeMillis() - prefs.getLong("updateChecked", 0) > 24 * 3600_000L) ui.postDelayed(() -> checkUpdate(false), 4000);
    }

    // bookmarks and history from NoamBrowser 3.3 (kept in settings) move to the new storage once
    private void migrateOld() {
        if (prefs.getBoolean("migrated34", false)) return;
        try {
            JSONArray b = new JSONArray(prefs.getString("bookmarks", "[]"));
            for (int i = 0; i < b.length(); i++) { JSONObject o = b.getJSONObject(i); if (data.findBookmark(o.optString("url")) == null) data.addBookmark(o.optString("url"), o.optString("title"), MOBILE); }
            JSONArray h = new JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < h.length(); i++) { JSONObject o = h.getJSONObject(i); data.history.put(new JSONObject().put("url", o.optString("url")).put("title", o.optString("title")).put("t", o.optLong("t")).put("visits", 1)); }
            data.saveHistory();
        } catch (Exception ignored) { }
        prefs.edit().remove("bookmarks").remove("history").putBoolean("migrated34", true).apply();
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
        int bg = bg(), fg = fg();
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);

        // ---- top: one rounded address pill with the lock, the address and the shield count
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout pillBox = new LinearLayout(this);
        pillBox.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(soft()); pill.setCornerRadius(dp(24));
        pillBox.setBackground(pill);
        pillBox.setPadding(dp(12), 0, dp(6), 0);
        lockIcon = icon(R.drawable.ic_search, 18);
        lockIcon.setOnClickListener(v -> siteInfo());
        pillBox.addView(lockIcon, new LinearLayout.LayoutParams(dp(30), dp(44)));

        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint(t("Search or type a web address"));
        address.setTextSize(15);
        address.setTextColor(fg);
        address.setHintTextColor(darkUi ? Color.parseColor("#8C86AD") : Color.parseColor("#7A7495"));
        address.setInputType(InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setBackgroundColor(Color.TRANSPARENT);
        address.setPadding(dp(4), dp(10), dp(4), dp(10));
        address.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { go(address.getText().toString()); return true; }
            return false;
        });
        address.setOnFocusChangeListener((v, has) -> { micBtn.setVisibility(has ? View.VISIBLE : View.GONE); if (has) shieldChip.setVisibility(View.GONE); if (!has) { showUrl(); updateChrome(); if (suggest != null) suggest.dismiss(); } });
        address.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { if (address.hasFocus()) suggestFor(e.toString()); }
        });
        pillBox.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        micBtn = icon(R.drawable.ic_mic, 22); micBtn.setVisibility(View.GONE);
        micBtn.setOnClickListener(v -> voiceSearch());
        pillBox.addView(micBtn, new LinearLayout.LayoutParams(dp(40), dp(44)));
        vpnBadge = new TextView(this);
        vpnBadge.setText("VPN"); vpnBadge.setTextSize(11); vpnBadge.setTypeface(Typeface.DEFAULT_BOLD); vpnBadge.setTextColor(Color.WHITE);
        GradientDrawable vb = new GradientDrawable(); vb.setColor(Color.parseColor(ACCENT)); vb.setCornerRadius(dp(10)); vpnBadge.setBackground(vb);
        vpnBadge.setPadding(dp(7), dp(3), dp(7), dp(3)); vpnBadge.setVisibility(View.GONE);
        vpnBadge.setOnClickListener(v -> vpnSheet());
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); vlp.setMarginEnd(dp(6));
        pillBox.addView(vpnBadge, vlp);
        shieldChip = new TextView(this);
        shieldChip.setTextSize(12); shieldChip.setTypeface(Typeface.DEFAULT_BOLD); shieldChip.setGravity(Gravity.CENTER);
        shieldChip.setTextColor(Color.parseColor("#1F9D55"));
        GradientDrawable chip = new GradientDrawable(); chip.setColor(darkUi ? Color.parseColor("#163A2A") : Color.parseColor("#DDF5E7")); chip.setCornerRadius(dp(14));
        shieldChip.setBackground(chip); shieldChip.setPadding(dp(9), dp(4), dp(9), dp(4));
        shieldChip.setOnClickListener(v -> siteInfo());
        pillBox.addView(shieldChip);
        bar.addView(pillBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(Color.parseColor(ACCENT)));
        root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        // pull down to reload
        swipe = new SwipeRefreshLayout(this);
        swipe.setColorSchemeColors(Color.parseColor(ACCENT));
        swipe.setProgressBackgroundColorSchemeColor(soft());
        content = new FrameLayout(this);
        swipe.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        swipe.setOnChildScrollUpCallback((parent, child) -> cur != null && cur.wv.getScrollY() > 0);
        swipe.setOnRefreshListener(() -> { if (cur != null) { if (isStart(cur)) openStart(cur); else cur.wv.reload(); } ui.postDelayed(() -> swipe.setRefreshing(false), 600); });
        root.addView(swipe, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // a bar at the bottom for questions like "Save password?"
        promptBar = new LinearLayout(this);
        promptBar.setGravity(Gravity.CENTER_VERTICAL);
        promptBar.setPadding(dp(14), dp(8), dp(6), dp(8));
        GradientDrawable pc = new GradientDrawable(); pc.setColor(soft()); pc.setCornerRadius(dp(16)); promptBar.setBackground(pc);
        promptBar.setVisibility(View.GONE);
        promptText = new TextView(this); promptText.setTextColor(fg); promptText.setTextSize(14);
        promptBar.addView(promptText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); plp.setMargins(dp(10), dp(6), dp(10), dp(6));
        root.addView(promptBar, plp);

        // find in page
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setPadding(dp(8), dp(4), dp(4), dp(4));
        findBar.setVisibility(View.GONE);
        findText = new EditText(this);
        findText.setSingleLine(true); findText.setHint(t("Find in page")); findText.setTextColor(fg);
        findText.setOnEditorActionListener((v, id, ev) -> { if (cur != null) cur.wv.findNext(true); return true; });
        findText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (cur != null) cur.wv.findAllAsync(s.toString()); }
            public void afterTextChanged(Editable e) { }
        });
        findBar.addView(findText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        findCount = new TextView(this); findCount.setTextColor(fg); findCount.setPadding(dp(8), 0, dp(8), 0);
        findBar.addView(findCount);
        findBar.addView(smallBtn("▲", v -> { if (cur != null) cur.wv.findNext(false); }));
        findBar.addView(smallBtn("▼", v -> { if (cur != null) cur.wv.findNext(true); }));
        findBar.addView(smallBtn("✕", v -> closeFind()));
        root.addView(findBar);

        // ---- bottom toolbar, like Chrome and Samsung Internet: back, forward, home, tabs, menu
        bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(6), dp(2), dp(6), dp(2));
        bottom.setBackgroundColor(bg);
        backBtn = icon(R.drawable.ic_back, 24); backBtn.setOnClickListener(v -> { if (cur != null && cur.wv.canGoBack()) cur.wv.goBack(); });
        fwdBtn = icon(R.drawable.ic_forward, 24); fwdBtn.setOnClickListener(v -> { if (cur != null && cur.wv.canGoForward()) cur.wv.goForward(); });
        ImageView home = icon(R.drawable.ic_home, 24); home.setOnClickListener(v -> { if (cur != null) openStart(cur); });
        tabsBtn = new TextView(this);
        tabsBtn.setGravity(Gravity.CENTER);
        tabsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tabsBtn.setTextSize(12);
        tabsBtn.setTextColor(fg);
        GradientDrawable box = new GradientDrawable();
        box.setStroke(dp(2), fg); box.setCornerRadius(dp(7));
        tabsBtn.setBackground(box);
        tabsBtn.setOnClickListener(v -> showTabs());
        tabsBtn.setOnLongClickListener(v -> { tabsMenu(); return true; });
        ImageView more = icon(R.drawable.ic_more, 24); more.setOnClickListener(v -> showSheet());
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, dp(52), 1);
        bottom.addView(backBtn, cell); bottom.addView(fwdBtn, new LinearLayout.LayoutParams(0, dp(52), 1)); bottom.addView(home, new LinearLayout.LayoutParams(0, dp(52), 1));
        FrameLayout tabsCell = new FrameLayout(this);
        tabsCell.addView(tabsBtn, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        tabsCell.setOnClickListener(v -> showTabs());
        tabsCell.setOnLongClickListener(v -> { tabsMenu(); return true; });
        bottom.addView(tabsCell, new LinearLayout.LayoutParams(0, dp(52), 1));
        bottom.addView(more, new LinearLayout.LayoutParams(0, dp(52), 1));
        View line = new View(this); line.setBackgroundColor(darkUi ? Color.parseColor("#2A2547") : Color.parseColor("#ECE9F6"));
        bottomLine = line;
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        root.addView(bottom);
        // swipe left or right on the toolbar to switch tabs
        final android.view.GestureDetector swipeTabs = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return false; }
            @Override public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                if (a == null || Math.abs(vx) < Math.abs(vy) * 1.5 || Math.abs(b.getX() - a.getX()) < dp(60) || tabs.size() < 2 || cur == null) return false;
                int i = tabs.indexOf(cur), n = tabs.size();
                boolean next = (vx < 0) != (getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
                show(tabs.get((i + (next ? 1 : n - 1)) % n));
                toast(tabTitle(cur));
                return true;
            }
        });
        View.OnTouchListener swipe = (v, e) -> { swipeTabs.onTouchEvent(e); return false; };
        for (int k = 0; k < bottom.getChildCount(); k++) bottom.getChildAt(k).setOnTouchListener(swipe);
        bottom.setOnTouchListener((v, e) -> swipeTabs.onTouchEvent(e));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(s.left, s.top, s.right, s.bottom);
            }
            return ins;
        });
        setContentView(root);
        // only after setContentView: before it the window has no insets controller
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ic = getWindow().getInsetsController();
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (ic != null) ic.setSystemBarsAppearance(darkUi ? 0 : light, light);
        }
    }

    private ImageView icon(int res, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(res); v.setColorFilter(fg());
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setAdjustViewBounds(false);
        int pad = Math.max(0, (24 - sizeDp) / 2);
        v.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        android.util.TypedValue tv = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) v.setBackgroundResource(tv.resourceId);
        return v;
    }

    private TextView smallBtn(String s, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(s); b.setTextSize(18); b.setPadding(dp(10), dp(6), dp(10), dp(6)); b.setTextColor(fg());
        b.setOnClickListener(l);
        return b;
    }
    private TextView pillBtn(String s, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(s); b.setTextSize(14); b.setTypeface(Typeface.DEFAULT_BOLD); b.setTextColor(Color.parseColor(ACCENT));
        b.setPadding(dp(12), dp(8), dp(12), dp(8)); b.setOnClickListener(l);
        return b;
    }

    // a question at the bottom of the screen with a few buttons; it goes away by itself after a while
    private void prompt(String text, String[] labels, Runnable[] actions) {
        promptText.setText(text);
        while (promptBar.getChildCount() > 1) promptBar.removeViewAt(1);
        for (int i = 0; i < labels.length; i++) {
            final Runnable a = actions[i];
            promptBar.addView(pillBtn(labels[i], v -> { hidePrompt(); if (a != null) a.run(); }));
        }
        promptBar.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hidePromptR); ui.postDelayed(hidePromptR, 20000);
    }
    private final Runnable hidePromptR = this::hidePrompt;
    private void hidePrompt() { promptBar.setVisibility(View.GONE); }

    // ------------------------------------------------------------------ tabs
    private Tab newTab(String url, boolean priv, boolean focus) { return newTab(url, priv, focus, false); }

    // popup: the page itself fills the new tab (window.open / target=_blank), so leave it empty
    private Tab newTab(String url, boolean priv, boolean focus, boolean popup) {
        Tab tb = new Tab();
        tb.priv = priv;
        tb.wv = makeWebView(tb);
        tabs.add(tb);
        if (popup) tb.url = ""; else if (url == null) openStart(tb); else { tb.url = url; tb.wv.loadUrl(url); }
        show(tb);
        if (focus && url == null) { address.requestFocus(); InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); address.postDelayed(() -> im.showSoftInput(address, 0), 150); }
        return tb;
    }

    private void show(Tab tb) {
        if (cur != null && cur != tb) { capture(cur, null); cur.wv.onPause(); }
        cur = tb; tb.used = System.currentTimeMillis();
        content.removeAllViews();
        if (tb.wv.getParent() != null) ((ViewGroup) tb.wv.getParent()).removeView(tb.wv);
        content.addView(tb.wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tb.wv.onResume();
        tabsBtn.setText(String.valueOf(tabs.size()));
        tabsBtn.setTextColor(tb.priv ? Color.parseColor(ACCENT) : fg());
        progress.setVisibility(View.INVISIBLE);
        hidePrompt();
        showUrl();
        updateChrome();
        setBars(true);
    }

    // a small picture of the tab for the tab grid, copied from the screen (safe on every graphics chip)
    private void capture(Tab tb, Runnable then) {
        try {
            if (Build.VERSION.SDK_INT < 26 || tb.wv.getWidth() <= 0 || tb.wv.getParent() == null || !tb.wv.isAttachedToWindow()) { if (then != null) then.run(); return; }
            int[] loc = new int[2]; tb.wv.getLocationInWindow(loc);
            int w = tb.wv.getWidth(), h = Math.min(tb.wv.getHeight(), w * 4 / 3);
            android.graphics.Rect r = new android.graphics.Rect(loc[0], loc[1], loc[0] + w, loc[1] + h);
            Bitmap b = Bitmap.createBitmap(Math.max(1, w / 3), Math.max(1, h / 3), Bitmap.Config.ARGB_8888);
            android.view.PixelCopy.request(getWindow(), r, b, res -> { if (res == android.view.PixelCopy.SUCCESS) tb.thumb = b; if (then != null) then.run(); }, ui);
        } catch (Throwable e) { if (then != null) then.run(); }
    }

    private void recoverTab(Tab tb) {
        if (!tabs.contains(tb)) return;
        WebView old = tb.wv;
        if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
        try { old.destroy(); } catch (Throwable ignored) { }
        tb.wv = makeWebView(tb);
        String url = tb.url;
        if (isStart(tb)) openStart(tb); else tb.wv.loadUrl(url);
        if (tb == cur) { cur = null; show(tb); toast(t("This page stopped working, so NoamBrowser reloaded it.")); }
    }

    private final List<String[]> closed = new ArrayList<>(); // url, title — never private tabs
    private TextView undoBar;
    private void showUndo(String[] gone) {
        if (undoBar == null) {
            undoBar = new TextView(this); undoBar.setTextColor(0xFFFFFFFF); undoBar.setTextSize(14); undoBar.setPadding(dp(18), dp(12), dp(18), dp(12));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xF0302A4A); g.setCornerRadius(dp(24)); undoBar.setBackground(g);
            undoBar.setElevation(dp(6));
        }
        if (undoBar.getParent() != null) ((ViewGroup) undoBar.getParent()).removeView(undoBar);
        undoBar.setText(t("Tab closed") + "   ·   ↩ " + t("Undo"));
        undoBar.setOnClickListener(v -> { content.removeView(undoBar); closed.remove(gone); newTab(gone[0], false, true); });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(16); content.addView(undoBar, lp);
        final TextView bar = undoBar; ui.removeCallbacks(hideUndo); hideUndo = () -> { if (bar.getParent() != null) ((ViewGroup) bar.getParent()).removeView(bar); }; ui.postDelayed(hideUndo, 4500);
    }
    private Runnable hideUndo = () -> { };
    private void showClosed() {
        if (closed.isEmpty()) { toast(t("No recently closed tabs")); return; }
        List<String> labels = new ArrayList<>(); for (int k = closed.size() - 1; k >= 0; k--) labels.add((TextUtils.isEmpty(closed.get(k)[1]) ? closed.get(k)[0] : closed.get(k)[1]) + "\n" + closed.get(k)[0]);
        listDialog("↩ " + t("Recently closed"), labels, pos -> { String[] g = closed.remove(closed.size() - 1 - pos); newTab(g[0], false, true); }, null);
    }

    private void closeTab(Tab tb) {
        int i = tabs.indexOf(tb);
        if (!tb.priv && !isStart(tb) && !TextUtils.isEmpty(tb.url)) { String[] g = {tb.url, tb.title}; closed.add(g); if (closed.size() > 25) closed.remove(0); if (tabs.size() > 1) ui.post(() -> showUndo(g)); }
        tabs.remove(tb);
        content.removeView(tb.wv);
        tb.wv.stopLoading();
        tb.wv.destroy();
        if (tb.priv && profilesOk) {
            boolean anyPriv = false; for (Tab x : tabs) if (x.priv) anyPriv = true;
            if (!anyPriv) ui.postDelayed(() -> { try { ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE); } catch (Exception ignored) { } }, 500); // forget private logins
        }
        if (tabs.isEmpty()) { cur = null; newTab(null, false, false); return; }
        if (tb == cur) { cur = null; show(tabs.get(Math.max(0, i - 1))); }
        tabsBtn.setText(String.valueOf(tabs.size()));
        saveTabs();
    }

    // the tab grid: a picture of every tab, tap to switch, ✕ to close
    private void showTabs() {
        if (cur != null && !showingTabs) { showingTabs = true; capture(cur, () -> { showingTabs = false; showTabsNow(); }); return; }
        showTabsNow();
    }
    private boolean showingTabs = false;
    private String lastNoteSite = "";
    private void showTabsNow() {
        Dialog d = new Dialog(this, darkUi ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setBackgroundColor(bg());
        box.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) { android.graphics.Insets b = ins.getInsets(WindowInsets.Type.systemBars()); v.setPadding(b.left, b.top, b.right, b.bottom); }
            else v.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom());
            return ins;
        });
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(16), dp(10), dp(8), dp(6));
        TextView title = new TextView(this); title.setText(tabsLabel()); title.setTextSize(20); title.setTypeface(Typeface.DEFAULT_BOLD); title.setTextColor(fg());
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        head.addView(pillBtn("+ " + t("New tab"), v -> { d.dismiss(); newTab(null, false, true); }));
        head.addView(pillBtn("🕶", v -> { d.dismiss(); newTab(null, true, true); }));
        if (vault.signedIn()) head.addView(pillBtn("💻", v -> { d.dismiss(); showRemoteTabs(); }));
        head.addView(pillBtn(t("Close all"), v -> { d.dismiss(); for (Tab x : new ArrayList<>(tabs)) closeTab(x); }));
        box.addView(head);
        GridView grid = new GridView(this);
        grid.setNumColumns(getResources().getConfiguration().screenWidthDp > 600 ? 3 : 2);
        grid.setHorizontalSpacing(dp(10)); grid.setVerticalSpacing(dp(10)); grid.setPadding(dp(10), dp(4), dp(10), dp(10)); grid.setClipToPadding(false);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return tabs.size(); }
            public Object getItem(int i) { return tabs.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                Tab x = tabs.get(i);
                LinearLayout card = new LinearLayout(MainActivity.this); card.setOrientation(LinearLayout.VERTICAL);
                GradientDrawable g = new GradientDrawable(); g.setColor(soft()); g.setCornerRadius(dp(14));
                if (x == cur) g.setStroke(dp(3), Color.parseColor(ACCENT));
                card.setBackground(g); card.setPadding(dp(6), dp(6), dp(6), dp(6)); card.setClipToOutline(true);
                LinearLayout top = new LinearLayout(MainActivity.this); top.setGravity(Gravity.CENTER_VERTICAL);
                TextView name = new TextView(MainActivity.this); name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.END); name.setTextSize(12); name.setTextColor(fg());
                name.setText((x.priv ? "🕶 " : "") + tabTitle(x)); name.setPadding(dp(4), 0, 0, 0);
                top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView close = smallBtn("✕", v -> { closeTab(x); notifyDataSetChanged(); title.setText(tabsLabel()); });
                close.setTextSize(14); top.addView(close);
                card.addView(top);
                ImageView img = new ImageView(MainActivity.this); img.setScaleType(ImageView.ScaleType.CENTER_CROP); img.setBackgroundColor(bg());
                if (x.thumb != null) img.setImageBitmap(x.thumb);
                card.addView(img, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));
                card.setOnClickListener(v -> { d.dismiss(); show(x); });
                return card;
            }
        });
        box.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        d.setContentView(box);
        d.show();
    }
    private String tabsLabel() { return tabs.size() == 1 ? t("1 tab") : f("{0} tabs", tabs.size()); }
    private String tabTitle(Tab x) { if (isStart(x)) return t(x.priv ? "Private tab" : "New tab"); return TextUtils.isEmpty(x.title) ? x.url : x.title; }
    private boolean isStart(Tab x) { return x.url == null || x.url.isEmpty() || x.url.startsWith(START) || x.url.equals("about:blank"); }

    // ------------------------------------------------------------------ the web view
    private WebView makeWebView(Tab tb) {
        WebView wv = new WebView(this);
        // private tabs get their own cookies and logins, wiped when the last private tab closes
        if (tb.priv && profilesOk) { try { ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE); WebViewCompat.setProfile(wv, PRIVATE_PROFILE); } catch (Exception ignored) { } }
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setBlockNetworkImage(prefs.getBoolean("noImages", false));
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(prefs.getInt("textZoom", 100));
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, darkUi);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        // Chrome's normal user agent without the "wv" mark, so sites (and Netflix) treat it like a real browser
        s.setUserAgentString(s.getUserAgentString().replace("; wv)", ")").replaceAll("Version/\\S+ ", ""));
        if (tb.priv) { s.setCacheMode(WebSettings.LOAD_NO_CACHE); s.setSaveFormData(false); }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !prefs.getBoolean("block3p", true));
        wv.addJavascriptInterface(new PwBridge(tb), "NoamPw");
        if (prefs.getBoolean("youtube", true) && ytJs() != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try { WebViewCompat.addDocumentStartJavaScript(wv, ytJs(), new HashSet<>(java.util.Arrays.asList("https://*.youtube.com", "https://youtube.com"))); } catch (Exception ignored) { }
        }

        wv.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                if (!req.isForMainFrame() && prefs.getBoolean("adblock", true) && !allowSites.contains(tb.host) && isBlocked(req.getUrl().getHost())) {
                    tb.blocked++; totalBlocked.incrementAndGet(); countTracker(req.getUrl().getHost());
                    if (tb == cur) { ui.removeCallbacks(chromeR); ui.postDelayed(chromeR, 250); }
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl(); String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
                if (sch.equals("http") || sch.equals("https") || sch.equals("about") || sch.equals("data") || sch.equals("blob")) return false;
                if (sch.equals("noam")) { // links on the start page
                    String what = u.getSchemeSpecificPart().replace("/", "");
                    if (what.equals("account")) showAccount(); else if (what.equals("bookmarks")) showBookmarks(""); else if (what.equals("history")) showHistory();
                    else if (what.equals("customize")) customizeStart();
                    else if (what.equals("zmanim")) pickCity();
                    else if (what.startsWith("hide")) { String h = u.getQueryParameter("h"); if (h != null) { java.util.Set<String> hid = new HashSet<>(prefs.getStringSet("hiddenTiles", new HashSet<>())); hid.add(h); prefs.edit().putStringSet("hiddenTiles", hid).apply(); openStart(tb); } }
                    return true;
                }
                // mailto:, tel:, intent:, market:… open the right app
                try {
                    Intent i = sch.equals("intent") ? Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, u);
                    i.addCategory(Intent.CATEGORY_BROWSABLE); i.setComponent(null); i.setSelector(null);
                    startActivity(i);
                } catch (Exception e) {
                    if (sch.equals("intent")) {
                        try { String fb = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url"); if (fb != null && fb.startsWith("http")) view.loadUrl(fb); } catch (Exception ignored) { }
                    }
                }
                return true;
            }
            // if a page's renderer crashes (bad page, out of memory, graphics driver), only that tab reloads; the app keeps running
            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                ui.post(() -> recoverTab(tb));
                return true;
            }
            @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tb.blocked = 0; tb.url = url; tb.loginOffered = false; tb.lastCaptured = "";
                String h = Uri.parse(url).getHost(); tb.host = h == null ? "" : h.toLowerCase(Locale.ROOT);
                if (tb == cur) { progress.setVisibility(View.VISIBLE); showUrl(); updateChrome(); }
            }
            @Override public void onPageCommitVisible(WebView view, String url) { if (url.startsWith("http")) cosmetic(tb, view); }
            @Override public void onPageFinished(WebView view, String url) {
                tb.url = url;
                if (url.startsWith("http")) cosmetic(tb, view);
                if (tb == cur) { progress.setVisibility(View.INVISIBLE); showUrl(); updateChrome(); }
                if (!tb.priv && url.startsWith("http")) data.addHistory(url, view.getTitle());
                if (url.startsWith("http")) view.evaluateJavascript(PW_JS, null);
                if (tb == cur && url.startsWith("http")) { String site = Data.siteOf(tb.host); if (!data.noteFor(site).isEmpty() && !site.equals(lastNoteSite)) { lastNoteSite = site; String n = data.noteFor(site); prompt("📝 " + (n.length() > 60 ? n.substring(0, 60) + "…" : n), new String[]{t("Open")}, new Runnable[]{() -> siteNote()}); } }
                saveTabs();
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int p) { if (tb == cur) progress.setProgress(p); }
            @Override public void onReceivedTitle(WebView view, String title) { tb.title = title; if (tb == cur) updateChrome(); }
            @Override public void onReceivedIcon(WebView view, Bitmap icon) { tb.icon = icon; }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { enterFull(v, cb); }
            @Override public void onHideCustomView() { exitFull(); }
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message msg) {
                if (!userGesture) return false; // no pop-ups the user didn't ask for
                Tab nt = newTab(null, tb.priv, false, true);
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
                final String host = Uri.parse(origin).getHost();
                Runnable allow = () -> {
                    if (has(Manifest.permission.ACCESS_FINE_LOCATION)) cb.invoke(origin, true, false);
                    else { pendingGeo = cb; pendingGeoOrigin = origin; requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_GEO); }
                };
                String saved = sitePerm(host, "location");
                if ("allow".equals(saved)) { allow.run(); return; }
                if ("block".equals(saved)) { cb.invoke(origin, false, false); return; }
                CheckBox remember = rememberBox();
                new AlertDialog.Builder(MainActivity.this).setMessage(f("{0} wants to know your location.", host)).setView(wrap(remember))
                        .setPositiveButton(t("Allow"), (d, w) -> { if (remember.isChecked()) setSitePerm(host, "location", "allow"); allow.run(); })
                        .setNegativeButton(t("Block"), (d, w) -> { if (remember.isChecked()) setSitePerm(host, "location", "block"); cb.invoke(origin, false, false); }).show();
            }
        });

        wv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (tb != cur || !prefs.getBoolean("hideBars", true)) return;
            if (y - oy > dp(8) && y > dp(120)) setBars(false); else if (oy - y > dp(8) || y < dp(40)) setBars(true);
        });
        wv.setDownloadListener((url, ua, disp, mime, len) -> download(url, ua, disp, mime));
        wv.setOnLongClickListener(v -> longPress(tb));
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
    private boolean longPress(Tab tb) {
        WebView.HitTestResult h = tb.wv.getHitTestResult();
        final String link = h.getExtra();
        int type = h.getType();
        if (link == null || type == WebView.HitTestResult.UNKNOWN_TYPE || type == WebView.HitTestResult.EDIT_TEXT_TYPE) return false;
        boolean img = type == WebView.HitTestResult.IMAGE_TYPE || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE;
        String[] items = img ? new String[]{t("Open image in new tab"), t("Download image"), t("Copy image address")} : new String[]{t("Open in new tab"), t("Open in private tab"), t("Copy link"), t("Share link")};
        new AlertDialog.Builder(this).setTitle(link).setItems(items, (d, w) -> {
            if (img) {
                if (w == 0) newTab(link, tb.priv, false); else if (w == 1) download(link, null, null, null); else copy(link);
            } else {
                if (w == 0) { newTab(link, tb.priv, false); show(tb); toast(t("Opened in a new tab")); }
                else if (w == 1) newTab(link, true, false);
                else if (w == 2) copy(link);
                else share(link);
            }
        }).show();
        return true;
    }

    // ------------------------------------------------------------------ passwords on web pages
    // Finds login forms, offers to fill saved logins, and notices when you log in so it can offer to save.
    // The page can only *tell* NoamBrowser about a login you typed; it can never read saved passwords.
    private static final String PW_JS = "(function(){if(window.__noamPw)return;window.__noamPw=1;"
            + "function vis(e){return !!(e.offsetWidth||e.offsetHeight||e.getClientRects().length)}"
            + "function userFor(p){var f=p.form||document;var a=[].slice.call(f.querySelectorAll('input'));var i=a.indexOf(p);for(var k=i-1;k>=0;k--){var t=(a[k].type||'text').toLowerCase();if((t=='text'||t=='email'||t=='tel')&&vis(a[k]))return a[k]}return null}"
            + "function grab(){var ps=[].slice.call(document.querySelectorAll('input[type=password]')).filter(function(p){return p.value});if(!ps.length)return;var p=ps[0],u=userFor(p);try{NoamPw.captured(u?u.value:'',p.value)}catch(e){}}"
            + "document.addEventListener('submit',grab,true);"
            + "document.addEventListener('click',function(e){var b=e.target&&e.target.closest&&e.target.closest('button,input[type=submit],[role=button],a');if(b)setTimeout(grab,0)},true);"
            + "document.addEventListener('keydown',function(e){if(e.key=='Enter'&&e.target&&e.target.type=='password')grab()},true);"
            + "window.addEventListener('pagehide',grab);"
            + "function newPw(){var a=[].filter.call(document.querySelectorAll('input[type=password]'),vis);return a.length&&(a.some(function(e){return /new-password/.test(e.autocomplete)})||a.length>=2&&!a[0].value)}"
            + "function med(){var p=[].some.call(document.querySelectorAll('video,audio'),function(m){return !m.paused&&!m.ended});try{NoamPw.media(p)}catch(x){}}"
            + "['play','playing','pause','ended'].forEach(function(t){document.addEventListener(t,med,true)});"
            + "var asked=0;document.addEventListener('focusin',function(e){if(!asked&&e.target&&e.target.type=='password'&&newPw()){asked=1;try{NoamPw.newPassword()}catch(x){}}},true);"
            + "var n=0;(function look(){if([].some.call(document.querySelectorAll('input[type=password]'),vis)){try{NoamPw.hasLogin()}catch(e){}return}if(++n<15)setTimeout(look,1000)})();"
            + "})();";

    // hide cookie-consent pop-ups and the empty boxes ads leave behind (like the desktop's Shields)
    private static final String COOKIE_CSS = "#onetrust-banner-sdk,#onetrust-consent-sdk,.onetrust-pc-dark-filter,#CybotCookiebotDialog,#CybotCookiebotDialogBodyUnderlay,.fc-consent-root,.qc-cmp2-container,#qc-cmp2-container,#didomi-host,#truste-consent-track,.truste_box_overlay,#cookie-law-info-bar,.cc-window,.cc-banner,#cookie-notice,.cky-consent-container,.cky-overlay,#usercentrics-root,.sp_veil,[id^=sp_message_container],#cmpbox,#cmpbox2,.cmpboxBG,#gdpr-cookie-notice,.osano-cm-window,#iubenda-cs-banner,.termly-styles-root,#cookiescript_injected,.cookie-consent-banner,#hs-eu-cookie-confirmation{display:none!important}"
            + "body.didomi-popup-open,body.sp-message-open,html.sp-message-open,body.qc-cmp-ui-showing{overflow:auto!important}";
    private static final String ADS_CSS = "ins.adsbygoogle,.adsbygoogle,[id^=google_ads_iframe],[id^=div-gpt-ad],[data-ad-slot],amp-ad,amp-embed[type=taboola],[id^=taboola-],.trc_related_container,.OUTBRAIN,[data-widget-id^=outbrain],[aria-label=Advertisement],.ad-container,.ad-slot,.adslot,.advertisement,.sponsored-ad{display:none!important}";
    private void cosmetic(Tab tb, WebView view) {
        if (allowSites.contains(tb.host)) return;
        String css = (prefs.getBoolean("cookies", true) ? COOKIE_CSS : "") + (prefs.getBoolean("adblock", true) ? ADS_CSS : "");
        if (css.isEmpty()) return;
        view.evaluateJavascript("(function(c){if(document.getElementById('noam-cosmetic'))return;var s=document.createElement('style');s.id='noam-cosmetic';s.textContent=c;(document.head||document.documentElement).appendChild(s)})(" + JSONObject.quote(css) + ")", null);
    }

    private String fillJs(String user, String pass) {
        return "(function(u,p){var pw=[].filter.call(document.querySelectorAll('input[type=password]'),function(e){return e.offsetWidth||e.offsetHeight})[0]||document.querySelector('input[type=password]');if(!pw)return;"
                + "function set(e,v){var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');d.set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}"
                + "var f=pw.form||document,a=[].slice.call(f.querySelectorAll('input')),i=a.indexOf(pw),uel=null;for(var k=i-1;k>=0;k--){var t=(a[k].type||'text').toLowerCase();if(t=='text'||t=='email'||t=='tel'){uel=a[k];break}}"
                + "if(uel&&u)set(uel,u);set(pw,p)})(" + JSONObject.quote(user) + "," + JSONObject.quote(pass) + ")";
    }

    private static String originOf(String url) {
        try { Uri u = Uri.parse(url); if (u.getScheme() == null || u.getHost() == null) return null; return u.getScheme() + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : ""); } catch (Exception e) { return null; }
    }

    class PwBridge {
        final Tab tb;
        PwBridge(Tab tb) { this.tb = tb; }
        @JavascriptInterface public void hasLogin() { runOnUiThread(() -> offerFill(tb)); }
        @JavascriptInterface public void media(boolean playing) { tb.playing = playing; }
        @JavascriptInterface public void newPassword() { runOnUiThread(() -> offerGenerate(tb)); }
        @JavascriptInterface public void captured(String user, String pass) {
            if (pass == null || pass.isEmpty() || pass.length() > 512) return;
            String u = user == null ? "" : user.trim();
            runOnUiThread(() -> offerSave(tb, u, pass));
        }
    }

    private void offerFill(Tab tb) {
        if (tb != cur || tb.loginOffered) return;
        String origin = originOf(tb.wv.getUrl()); if (origin == null) return;
        List<JSONObject> list = data.passwordsFor(origin);
        if (list.isEmpty()) return;
        tb.loginOffered = true;
        if (list.size() == 1) {
            JSONObject p = list.get(0);
            String who = p.optString("username").isEmpty() ? Uri.parse(origin).getHost() : p.optString("username");
            prompt("🔑 " + f("Fill {0}", who) + "?", new String[]{t("Fill login")}, new Runnable[]{() -> fill(tb, p)});
        } else {
            prompt("🔑 " + t("Fill login") + "?", new String[]{t("Fill login")}, new Runnable[]{() -> {
                String[] names = new String[list.size()]; for (int i = 0; i < names.length; i++) names[i] = list.get(i).optString("username");
                new AlertDialog.Builder(this).setTitle(Uri.parse(origin).getHost()).setItems(names, (d, w) -> fill(tb, list.get(w))).show();
            }});
        }
    }
    private void fill(Tab tb, JSONObject p) {
        // only into the page the login belongs to (it may have navigated away since)
        if (!p.optString("origin").equals(originOf(tb.wv.getUrl()))) return;
        tb.wv.evaluateJavascript(fillJs(p.optString("username"), p.optString("password")), null);
        try { p.put("used", Data.now()); data.savePasswords(); } catch (Exception ignored) { }
    }
    // signing up somewhere: offer a strong password, fill it in, and save it when the form is sent
    private void offerGenerate(Tab tb) {
        if (tb != cur || tb.priv || !prefs.getBoolean("savePasswords", true)) return;
        prompt("🔐 " + t("Use a strong password? NoamBrowser will remember it."), new String[]{t("Use it")}, new Runnable[]{() -> {
            String pw = strongPassword();
            tb.generated = pw;
            tb.wv.evaluateJavascript("(function(p){[].forEach.call(document.querySelectorAll('input[type=password]'),function(e){if(e.value)return;var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');d.set.call(e,p);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))})})(" + JSONObject.quote(pw) + ")", null);
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("NoamBrowser", pw));
            toast(t("Strong password filled in (and copied)"));
        }});
    }
    static String strongPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*-_?";
        java.security.SecureRandom r = new java.security.SecureRandom(); StringBuilder b = new StringBuilder();
        while (true) {
            b.setLength(0); for (int i = 0; i < 18; i++) b.append(chars.charAt(r.nextInt(chars.length())));
            String p = b.toString();
            if (p.matches(".*[A-Z].*") && p.matches(".*[a-z].*") && p.matches(".*\\d.*") && p.matches(".*[!@#$%&*\\-_?].*")) return p;
        }
    }

    private void offerSave(Tab tb, String user, String pass) {
        if (tb.priv || !prefs.getBoolean("savePasswords", true)) return;
        String origin = originOf(tb.wv.getUrl()); if (origin == null || !origin.startsWith("http")) return;
        String key = user + "\n" + pass; if (key.equals(tb.lastCaptured)) return; tb.lastCaptured = key;
        if (pass.equals(tb.generated)) { data.savePassword(origin, user, pass); tb.generated = null; toast(t("Password saved")); syncSoon(3000); return; }
        if (data.isNever(origin)) return;
        JSONObject existing = data.findPassword(origin, user);
        if (existing != null && pass.equals(existing.optString("password"))) return;
        String host = Uri.parse(origin).getHost();
        prompt("🔑 " + f(existing == null ? "Save password for {0}?" : "Update password for {0}?", host),
                new String[]{t("Save"), t("Never")},
                new Runnable[]{() -> { data.savePassword(origin, user, pass); toast(t("Password saved")); syncSoon(3000); }, () -> data.addNever(origin)});
    }

    // ------------------------------------------------------------------ navigation
    private void go(String text) {
        text = text.trim();
        if (text.isEmpty() || cur == null) return;
        if (suggest != null) suggest.dismiss();
        cur.wv.loadUrl(toUrl(text));
        address.clearFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(), 0);
    }
    // search shortcuts, same as the desktop app: "yt cats", "w Jerusalem", "maps pizza"
    private static final String[][] SHORTCUTS = {
            {"yt", "https://m.youtube.com/results?search_query=%s"}, {"w", "https://en.m.wikipedia.org/w/index.php?search=%s"}, {"wiki", "https://en.m.wikipedia.org/w/index.php?search=%s"},
            {"wh", "https://he.m.wikipedia.org/w/index.php?search=%s"}, {"g", "https://www.google.com/search?q=%s"}, {"ddg", "https://duckduckgo.com/?q=%s"}, {"b", "https://search.brave.com/search?q=%s"},
            {"maps", "https://www.google.com/maps/search/%s"}, {"img", "https://duckduckgo.com/?ia=images&iax=images&q=%s"}, {"news", "https://duckduckgo.com/?ia=news&iar=news&q=%s"},
            {"gh", "https://github.com/search?q=%s"}, {"tr", "https://translate.google.com/?sl=auto&tl=en&text=%s"}, {"he", "https://translate.google.com/?sl=auto&tl=iw&text=%s"},
            {"amz", "https://www.amazon.com/s?k=%s"}, {"so", "https://stackoverflow.com/search?q=%s"}, {"mdn", "https://developer.mozilla.org/en-US/search?q=%s"}, {"npm", "https://www.npmjs.com/search?q=%s"},
    };
    private static String shortcutName(String k) {
        switch (k) {
            case "yt": return "YouTube"; case "w": case "wiki": return "Wikipedia"; case "wh": return "ויקיפדיה"; case "g": return "Google"; case "ddg": return "DuckDuckGo";
            case "b": return "Brave"; case "maps": return "Google Maps"; case "img": return "Images"; case "news": return "News"; case "gh": return "GitHub";
            case "tr": return "Translate → English"; case "he": return "Translate → עברית"; case "amz": return "Amazon"; case "so": return "Stack Overflow"; case "mdn": return "MDN"; case "npm": return "npm";
        }
        return k;
    }

    // ---------------- instant answers in the address bar: sums and unit conversions
    private static String num(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return null;
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) return String.format(Locale.ROOT, "%,d", (long) Math.rint(v));
        String r = String.format(Locale.ROOT, "%,.6f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
        return r;
    }
    private static final class Calc {
        final String s; int i = 0; Calc(String s) { this.s = s; }
        double parse() { double v = expr(); if (i < s.length()) throw new RuntimeException(); return v; }
        double expr() { double v = term(); while (i < s.length()) { char c = s.charAt(i); if (c == '+') { i++; v += term(); } else if (c == '-') { i++; v -= term(); } else break; } return v; }
        double term() { double v = power(); while (i < s.length()) { char c = s.charAt(i); if (c == '*') { i++; v *= power(); } else if (c == '/') { i++; v /= power(); } else if (c == '%') { i++; v = v / 100 * (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '(') ? power() : 1); } else break; } return v; }
        double power() { double b = unary(); if (i < s.length() && s.charAt(i) == '^') { i++; return Math.pow(b, power()); } return b; }
        double unary() { if (i < s.length() && s.charAt(i) == '-') { i++; return -unary(); } if (i < s.length() && s.charAt(i) == '+') { i++; return unary(); } return atom(); }
        double atom() {
            if (i < s.length() && s.charAt(i) == '(') { i++; double v = expr(); if (i >= s.length() || s.charAt(i) != ')') throw new RuntimeException(); i++; return v; }
            if (s.startsWith("sqrt(", i)) { i += 4; return Math.sqrt(atom()); }
            if (s.startsWith("pi", i)) { i += 2; return Math.PI; }
            int st = i; while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            if (st == i) throw new RuntimeException(); return Double.parseDouble(s.substring(st, i));
        }
    }
    static String calcAnswer(String q) {
        String e = q.replace(" ", "").replace(",", "").replace("×", "*").replace("x", "*").replace("÷", "/").replace("−", "-").replace("**", "^");
        if (e.startsWith("=")) e = e.substring(1);
        String bare = e.replace("sqrt(", "(").replace("pi", "3");
        if (!bare.matches("[0-9.+\\-*/%^()]+") || !bare.matches(".*\\d.*") || !e.matches(".*([+*/%^]|\\d-|\\)-|sqrt|pi).*") || e.matches("0\\d.*")) return null;
        try { String r = num(new Calc(e).parse()); return r == null ? null : r; } catch (Exception ex) { return null; }
    }
    private static final String[][] UNITS = { // name, kind, factor to base unit, default partner
            {"km", "len", "1000", "mi"}, {"m", "len", "1", "ft"}, {"cm", "len", "0.01", "in"}, {"mm", "len", "0.001", "in"}, {"mi", "len", "1609.344", "km"}, {"ft", "len", "0.3048", "m"},
            {"in", "len", "0.0254", "cm"}, {"yd", "len", "0.9144", "m"}, {"kg", "mass", "1", "lb"}, {"g", "mass", "0.001", "oz"}, {"lb", "mass", "0.45359237", "kg"}, {"oz", "mass", "0.028349523", "g"},
            {"l", "vol", "1", "gal"}, {"ml", "vol", "0.001", "cup"}, {"gal", "vol", "3.785411784", "l"}, {"cup", "vol", "0.2365882", "ml"}, {"c", "temp", "1", "f"}, {"f", "temp", "1", "c"},
            {"kmh", "speed", "1", "mph"}, {"mph", "speed", "1.609344", "kmh"},
    };
    private static String unitOf(String u) {
        u = u.toLowerCase(Locale.ROOT).replace("°", "").replace("/", "");
        switch (u) {
            case "kms": case "kilometer": case "kilometers": case "kilometre": case "kilometres": case "קמ": case "ק\"מ": return "km";
            case "meter": case "meters": case "metre": case "metres": case "מטר": return "m";
            case "centimeter": case "centimeters": case "סמ": case "ס\"מ": return "cm";
            case "mile": case "miles": return "mi"; case "foot": case "feet": return "ft"; case "inch": case "inches": return "in"; case "yard": case "yards": return "yd";
            case "kilo": case "kilos": case "kilogram": case "kilograms": case "קילו": case "קג": case "ק\"ג": return "kg";
            case "gram": case "grams": case "גרם": return "g"; case "lbs": case "pound": case "pounds": return "lb"; case "ounce": case "ounces": return "oz";
            case "liter": case "liters": case "litre": case "litres": case "ליטר": return "l"; case "gallon": case "gallons": return "gal"; case "cups": return "cup";
            case "celsius": return "c"; case "fahrenheit": return "f"; case "kph": case "kmph": return "kmh";
        }
        return u;
    }
    static String unitAnswer(String q) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(-?[\\d.,]+)\\s*([^\\s\\d]+?)(?:\\s+(?:to|in|into|ל|ב|=)\\s*([^\\s\\d]+))?$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(q.trim());
        if (!m.find()) return null;
        String[] from = null, to = null; String fu = unitOf(m.group(2));
        for (String[] u : UNITS) if (u[0].equals(fu)) from = u;
        if (from == null) return null;
        String tu = m.group(3) != null ? unitOf(m.group(3)) : from[3];
        for (String[] u : UNITS) if (u[0].equals(tu)) to = u;
        if (to == null || !to[1].equals(from[1]) || to == from) return null;
        double v; try { v = Double.parseDouble(m.group(1).replace(",", "")); } catch (Exception e) { return null; }
        double r = from[1].equals("temp") ? (from[0].equals("c") ? v * 9 / 5 + 32 : (v - 32) * 5 / 9) : v * Double.parseDouble(from[2]) / Double.parseDouble(to[2]);
        String nice = String.format(Locale.ROOT, Math.abs(r) >= 100 ? "%,.1f" : "%,.3f", r).replaceAll("0+$", "").replaceAll("\\.$", "");
        String lbl = to[0].equals("c") ? "°C" : to[0].equals("f") ? "°F" : to[0].equals("kmh") ? "km/h" : to[0];
        return num(v) + " " + (from[0].equals("c") ? "°C" : from[0].equals("f") ? "°F" : from[0].equals("kmh") ? "km/h" : from[0]) + " = " + nice + " " + lbl;
    }

    private static String shortcutUrl(String text) {
        int sp = text.indexOf(' '); if (sp < 1) return null;
        String k = text.substring(0, sp).toLowerCase(Locale.ROOT), q = text.substring(sp + 1).trim(); if (q.isEmpty()) return null;
        for (String[] s : SHORTCUTS) if (s[0].equals(k)) { try { return s[1].replace("%s", URLEncoder.encode(q, "UTF-8").replace("+", "%20")); } catch (Exception e) { return null; } }
        return null;
    }
    private String toUrl(String text) {
        String sc = shortcutUrl(text); if (sc != null) return sc;
        if (text.matches("(?i)^(https?|about|data|view-source):.*")) return text;
        if (!text.contains(" ") && (text.matches("^[\\w.-]+\\.[a-zA-Z]{2,}(:\\d+)?(/.*)?$") || text.matches("^localhost(:\\d+)?(/.*)?$") || text.matches("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$"))) return "https://" + text;
        return searchUrl(text);
    }

    private String searchUrl(String q) {
        String id = prefs.getString("engine", "duckduckgo");
        String base = ENGINES[0][2];
        for (String[] e : ENGINES) if (e[0].equals(id)) base = e[2];
        try { return base + URLEncoder.encode(q, "UTF-8"); } catch (Exception e) { return base + q; }
    }

    private void showUrl() {
        if (cur == null || address.hasFocus()) return;
        address.setText(isStart(cur) ? "" : cur.url);
    }

    // suggestions under the address bar: your bookmarks and history
    private void suggestFor(String q) {
        q = q.trim().toLowerCase(Locale.ROOT);
        if (q.length() < 1) { if (suggest != null) suggest.dismiss(); return; }
        final List<String[]> rows = new ArrayList<>(); HashSet<String> seen = new HashSet<>();
        String calc = calcAnswer(q);
        if (calc != null) rows.add(new String[]{"🧮 = " + calc, "copy:" + calc.replace(",", "")});
        String conv = unitAnswer(q);
        if (conv != null) rows.add(new String[]{"📏 " + conv, "copy:" + conv.substring(conv.indexOf("= ") + 2)});
        String sc = shortcutUrl(q);
        if (sc != null) { int sp = q.indexOf(' '); rows.add(new String[]{"⚡ " + f("Search {0} for “{1}”", shortcutName(q.substring(0, sp)), q.substring(sp + 1).trim()), sc}); }
        for (int i = 0; i < data.bookmarks.length() && rows.size() < 3 + (calc != null ? 1 : 0) + (conv != null ? 1 : 0) + (sc != null ? 1 : 0); i++) {
            JSONObject b = data.bookmarks.optJSONObject(i); String u = b.optString("url"), ti = b.optString("title");
            if ((u.toLowerCase(Locale.ROOT).contains(q) || ti.toLowerCase(Locale.ROOT).contains(q)) && seen.add(u)) rows.add(new String[]{"★ " + ti, u});
        }
        for (int i = data.history.length() - 1; i >= 0 && rows.size() < 7; i--) {
            JSONObject h = data.history.optJSONObject(i); String u = h.optString("url"), ti = h.optString("title");
            if ((u.toLowerCase(Locale.ROOT).replaceFirst("^https?://(www\\.)?", "").startsWith(q) || ti.toLowerCase(Locale.ROOT).contains(q)) && seen.add(u)) rows.add(new String[]{"🕘 " + ti, u});
        }
        final String asked = q;
        if (q.length() >= 2 && prefs.getBoolean("suggest", true) && (cur == null || !cur.priv)) {
            suggestQ = q;
            ui.removeCallbacks(suggestR);
            suggestR = () -> new Thread(() -> {
                List<String> got = new ArrayList<>();
                try {
                    HttpURLConnection h = (HttpURLConnection) new URL("https://duckduckgo.com/ac/?type=list&q=" + URLEncoder.encode(asked, "UTF-8")).openConnection();
                    h.setConnectTimeout(4000); h.setReadTimeout(4000);
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
                    JSONArray a = new JSONArray(sb.toString()).optJSONArray(1);
                    for (int i = 0; a != null && i < a.length() && got.size() < 5; i++) got.add(a.getString(i));
                } catch (Exception ignored) { }
                ui.post(() -> {
                    if (!asked.equals(suggestQ) || !address.hasFocus() || got.isEmpty()) return;
                    for (String g : got) rows.add(new String[]{"🔍 " + g, searchUrl(g)});
                    showSuggest(rows);
                });
            }).start();
            ui.postDelayed(suggestR, 180);
        }
        if (rows.isEmpty()) { if (suggest != null) suggest.dismiss(); return; }
        showSuggest(rows);
    }
    private String suggestQ = ""; private Runnable suggestR = () -> { };
    private void showSuggest(final List<String[]> rows) {
        List<String> labels = new ArrayList<>(); for (String[] r : rows) labels.add(r[0].startsWith("🔍") || r[0].startsWith("⚡") ? r[0] : r[1].startsWith("copy:") ? r[0] + "\n" + t("Tap to copy") : r[0] + "\n" + r[1]);
        if (suggest == null) { suggest = new ListPopupWindow(this); suggest.setAnchorView(address); suggest.setModal(false); suggest.setInputMethodMode(ListPopupWindow.INPUT_METHOD_NEEDED); }
        suggest.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent); tv.setTextSize(13); tv.setMaxLines(2); tv.setEllipsize(TextUtils.TruncateAt.END); return tv;
            }
        });
        suggest.setOnItemClickListener((p, v, pos, id) -> {
            String u = rows.get(pos)[1];
            if (u.startsWith("copy:")) {
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("NoamBrowser", u.substring(5)));
                toast(f("Copied {0}", u.substring(5))); suggest.dismiss(); return;
            }
            if (!rows.get(pos)[0].startsWith("🔍") && !rows.get(pos)[0].startsWith("⚡")) address.setText(u); go(u);
        });
        suggest.setWidth(address.getWidth());
        suggest.show();
    }

    // the NoamBrowser start page, with your bookmarks and most-visited sites
    private void openStart(Tab tb) {
        tb.url = START; tb.title = "";
        tb.wv.loadDataWithBaseURL(START, startHtml(tb.priv), "text/html", "utf-8", null);
    }

    private String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    private String startHtml(boolean priv) {
        StringBuilder tiles = new StringBuilder();
        List<String[]> top = new ArrayList<>(); HashSet<String> hostsUsed = new HashSet<>();
        try {
            // favourites: bookmarks on the bookmarks bar and in Mobile bookmarks first
            for (String folder : new String[]{"", MOBILE}) for (JSONObject b : data.inFolder(folder)) {
                if (top.size() >= 8) break; String h = Uri.parse(b.optString("url")).getHost(); if (h == null || !hostsUsed.add(h)) continue;
                top.add(new String[]{b.optString("url"), b.optString("title")});
            }
            java.util.LinkedHashMap<String, Integer> hosts = new java.util.LinkedHashMap<>();
            for (int i = data.history.length() - 1; i >= 0 && i > data.history.length() - 1500; i--) {
                JSONObject o = data.history.optJSONObject(i); String host = Uri.parse(o.optString("url")).getHost(); if (host == null) continue;
                Integer n = hosts.get(host); hosts.put(host, (n == null ? 0 : n) + Math.max(1, o.optInt("visits", 1)));
            }
            List<java.util.Map.Entry<String, Integer>> es = new ArrayList<>(hosts.entrySet());
            es.sort((a, c) -> c.getValue() - a.getValue());
            for (java.util.Map.Entry<String, Integer> e : es) { if (top.size() >= 12) break; if (!hostsUsed.add(e.getKey())) continue; top.add(new String[]{"https://" + e.getKey() + "/", e.getKey().replaceFirst("^www\\.", "")}); }
        } catch (Exception ignored) { }
        java.util.Set<String> hidden = prefs.getStringSet("hiddenTiles", new HashSet<>());
        for (String[] s : top) {
            String host = Uri.parse(s[0]).getHost(); if (host == null || host.isEmpty() || hidden.contains(host)) continue;
            String letter = host.replaceFirst("^www\\.", "").substring(0, 1).toUpperCase(Locale.ROOT);
            String name = TextUtils.isEmpty(s[1]) ? host.replaceFirst("^www\\.", "") : s[1];
            tiles.append("<a class=t href=\"").append(esc(s[0])).append("\"><s onclick=\"event.preventDefault();event.stopPropagation();location.href='noam://hide?h=").append(esc(host)).append("'\">✕</s><span><img src=\"https://icons.duckduckgo.com/ip3/").append(esc(host)).append(".ico\" alt=\"\" onerror=\"this.remove()\"><em>").append(esc(letter)).append("</em></span><b>").append(esc(name)).append("</b></a>");
        }
        boolean dk = darkUi || priv;
        int bgi = Math.max(0, Math.min(BACKGROUNDS.length - 1, prefs.getInt("startBg", 0)));
        String bg = priv ? "linear-gradient(160deg,#1B1330,#2A1650)" : BACKGROUNDS[bgi][dk ? 2 : 1];
        String fg = dk ? "#EDEAFB" : "#1C1835", tile = dk ? "rgba(255,255,255,.08)" : "#FFFFFF", sub = dk ? "#A9A3C9" : "#6E6890";
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hello = t(hr < 5 ? "Good night" : hr < 12 ? "Good morning" : hr < 17 ? "Good afternoon" : hr < 21 ? "Good evening" : "Good night");
        if (vault.signedIn()) hello += ", " + vault.user;
        String note = priv ? "🕶 " + t(profilesOk ? "Private tab: NoamBrowser won’t save the sites you visit, and your logins here are separate." : "Private tab: NoamBrowser won’t save the sites you visit.")
                : "🛡 " + f("{0} ads and trackers blocked so far", String.format(Locale.getDefault(), "%,d", totalBlocked.get()));
        String engine = searchUrl("").replace("\"", "");
        String links = "<div class=l><a href='noam://bookmarks'>⭐ " + esc(t("Bookmarks")) + "</a><a href='noam://history'>🕘 " + esc(t("History")) + "</a>"
                + "<a href='#' onclick=\"document.body.classList.toggle('edit');return false\">✏️ " + esc(t("Edit")) + "</a><a href='noam://customize'>🎨 " + esc(t("Background")) + "</a>"
                + (vault.signedIn() ? "" : "<a href='noam://account'>☁️ " + esc(t("Sign in")) + "</a>") + "</div>";
        return "<!doctype html><html dir='" + (T.hebrew ? "rtl" : "ltr") + "'><head><meta name=viewport content='width=device-width,initial-scale=1'><meta name=color-scheme content='" + (dk ? "dark" : "light") + "'><title>" + esc(t(priv ? "Private tab" : "New tab")) + "</title><style>"
                + "*{box-sizing:border-box}html{min-height:100%;background:" + bg + "}body{margin:0;font-family:system-ui,sans-serif;color:" + fg + ";display:flex;flex-direction:column;align-items:center;padding:9vh 18px 30px;min-height:100vh}"
                + ".logo{font-size:15px;font-weight:800;letter-spacing:.3px;direction:ltr;opacity:.9}.logo i{color:" + ACCENT + ";font-style:normal}"
                + "h1{font-size:28px;margin:6px 0 18px;font-weight:700;text-align:center}"
                + "form{width:100%;max-width:520px;display:flex;align-items:center;background:" + tile + ";border-radius:28px;padding:4px 6px 4px 18px;box-shadow:0 6px 24px rgba(60,40,140," + (dk ? ".35" : ".12") + ")}"
                + "form input{flex:1;border:0;outline:0;background:transparent;font:16px system-ui;color:inherit;padding:12px 4px;min-width:0}"
                + "form button{border:0;width:44px;height:44px;border-radius:50%;background:" + ACCENT + ";color:#fff;font-size:18px}"
                + ".g{display:grid;grid-template-columns:repeat(4,1fr);gap:18px 8px;width:100%;max-width:460px;margin-top:30px}"
                + ".t{display:flex;flex-direction:column;align-items:center;gap:7px;text-decoration:none;color:inherit;min-width:0}"
                + ".t span{position:relative;width:56px;height:56px;border-radius:18px;background:" + tile + ";display:grid;place-items:center;box-shadow:0 3px 12px rgba(60,40,140," + (dk ? ".3" : ".10") + ")}"
                + ".t span img{width:28px;height:28px;border-radius:6px;position:relative;z-index:1;background:" + tile + "}.t span em{position:absolute;font-style:normal;font-weight:800;font-size:20px;color:" + ACCENT + "}"
                + ".t b{font-weight:500;font-size:12px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}"
                + ".t{position:relative}.t s{display:none;position:absolute;top:-6px;right:6px;z-index:3;width:22px;height:22px;border-radius:50%;background:#E5484D;color:#fff;font:700 12px/22px system-ui;text-align:center;text-decoration:none}body.edit .t s{display:block}body.edit .t span{animation:w .3s infinite alternate}@keyframes w{from{transform:rotate(-3deg)}to{transform:rotate(3deg)}}"
                + "p{color:" + sub + ";margin:26px 0 0;text-align:center;font-size:13px;max-width:420px}"
                + ".l{display:flex;gap:10px;margin-top:18px;flex-wrap:wrap;justify-content:center}.l a{color:inherit;text-decoration:none;background:" + tile + ";padding:10px 16px;border-radius:99px;font-size:14px;box-shadow:0 2px 8px rgba(60,40,140,.08)}"
                + "</style></head><body><div class=logo>Noam<i>Browser</i></div><h1>" + esc(hello) + "</h1>"
                + "<form onsubmit=\"var q=this.q.value.trim();if(q)location.href='" + esc(engine) + "'+encodeURIComponent(q);return false\"><input name=q placeholder=\"" + esc(t("Search the web")) + "\" autocomplete=off><button aria-label=go>➜</button></form>"
                + (priv ? "" : zmanimCard(dk)) + "<div class=g>" + tiles + "</div><p>" + esc(note) + "</p>" + (priv ? "" : links) + "</body></html>";
    }

    // ------------------------------------------------------------------ privacy report
    private static String ytCode;
    private String ytJs() {
        if (ytCode == null) { try (java.io.InputStream in = getAssets().open("youtube.js")) { ytCode = new String(readFully(in), "UTF-8"); } catch (Exception e) { ytCode = ""; } }
        return ytCode.isEmpty() ? null : ytCode;
    }

    private static String today() { return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date()); }
    private void countTracker(String host) {
        if (host == null) return;
        trackers.computeIfAbsent(Data.siteOf(host), k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
        days.computeIfAbsent(today(), k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
    }
    private void loadStats() {
        try {
            JSONObject o = new JSONObject(prefs.getString("stats", "{}"));
            JSONObject tr = o.optJSONObject("trackers"), dy = o.optJSONObject("days");
            for (JSONObject src : new JSONObject[]{tr, dy}) {
                if (src == null) continue; JSONArray names = src.names();
                for (int i = 0; names != null && i < names.length(); i++) (src == tr ? trackers : days).put(names.getString(i), new java.util.concurrent.atomic.AtomicInteger(src.optInt(names.getString(i))));
            }
        } catch (Exception ignored) { }
    }
    private void saveStats() {
        try {
            prefs.edit().putLong("totalBlocked", totalBlocked.get()).apply();
            List<java.util.Map.Entry<String, java.util.concurrent.atomic.AtomicInteger>> l = new ArrayList<>(trackers.entrySet());
            l.sort((a, b) -> b.getValue().get() - a.getValue().get());
            JSONObject tr = new JSONObject(); for (int i = 0; i < Math.min(300, l.size()); i++) tr.put(l.get(i).getKey(), l.get(i).getValue().get());
            JSONObject dy = new JSONObject(); long cutoff = System.currentTimeMillis() - 40L * 86400000; java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            for (java.util.Map.Entry<String, java.util.concurrent.atomic.AtomicInteger> e : days.entrySet()) { try { if (df.parse(e.getKey()).getTime() >= cutoff) dy.put(e.getKey(), e.getValue().get()); } catch (Exception ignored) { } }
            prefs.edit().putString("stats", new JSONObject().put("trackers", tr).put("days", dy).toString()).apply();
        } catch (Exception ignored) { }
    }
    private void privacyReport() {
        saveStats();
        long total = totalBlocked.get();
        List<java.util.Map.Entry<String, java.util.concurrent.atomic.AtomicInteger>> l = new ArrayList<>(trackers.entrySet());
        l.sort((a, b) -> b.getValue().get() - a.getValue().get());
        StringBuilder top = new StringBuilder(); int max = l.isEmpty() ? 1 : l.get(0).getValue().get();
        for (int i = 0; i < Math.min(10, l.size()); i++) { int n = l.get(i).getValue().get(); top.append("<div class=r><span>").append(esc(l.get(i).getKey())).append("</span><i style='width:").append(Math.max(4, n * 100 / max)).append("%'></i><b>").append(String.format(Locale.getDefault(), "%,d", n)).append("</b></div>"); }
        StringBuilder bars = new StringBuilder(); int dmax = 1; String[] keys = new String[7]; int[] vals = new int[7];
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US), lab = new java.text.SimpleDateFormat("EEE", Locale.getDefault());
        for (int i = 6; i >= 0; i--) { java.util.Date d = new java.util.Date(System.currentTimeMillis() - i * 86400000L); keys[6 - i] = lab.format(d); java.util.concurrent.atomic.AtomicInteger v = days.get(df.format(d)); vals[6 - i] = v == null ? 0 : v.get(); dmax = Math.max(dmax, vals[6 - i]); }
        for (int i = 0; i < 7; i++) bars.append("<div class=c><i style='height:").append(Math.max(3, vals[i] * 100 / dmax)).append("%'></i><small>").append(esc(keys[i])).append("</small></div>");
        long secs = total / 4, mb = total * 25 / 1024; // rough: ~¼ second and ~25 KB per blocked request
        boolean dk = darkUi; String bgc = dk ? "#17142A" : "#FBFAFF", fgc = dk ? "#EDEAFB" : "#1C1835", card = dk ? "#221C40" : "#FFFFFF", sub = dk ? "#A9A3C9" : "#6E6890";
        String html = "<!doctype html><html dir='" + (T.hebrew ? "rtl" : "ltr") + "'><meta name=viewport content='width=device-width,initial-scale=1'><style>body{margin:0;padding:18px;font-family:system-ui;background:" + bgc + ";color:" + fgc + "}"
                + ".big{background:linear-gradient(135deg,#6B4EFF,#1F9D55);color:#fff;border-radius:22px;padding:22px;text-align:center}.big b{display:block;font-size:44px;letter-spacing:-1px}.big span{opacity:.9}"
                + ".two{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:12px 0}.k{background:" + card + ";border-radius:18px;padding:14px;text-align:center}.k b{display:block;font-size:22px}.k span{color:" + sub + ";font-size:13px}"
                + "h3{margin:22px 4px 10px;font-size:16px}.chart{display:flex;gap:8px;align-items:flex-end;height:120px;background:" + card + ";border-radius:18px;padding:14px}.c{flex:1;display:flex;flex-direction:column;align-items:center;height:100%;justify-content:flex-end}.c i{width:100%;background:#6B4EFF;border-radius:6px 6px 2px 2px}.c small{color:" + sub + ";margin-top:6px;font-size:11px}"
                + ".r{display:grid;grid-template-columns:1fr 34% auto;gap:10px;align-items:center;background:" + card + ";border-radius:14px;padding:10px 14px;margin:6px 0;font-size:14px}.r span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.r i{height:8px;border-radius:4px;background:#1F9D55;display:block}.r b{font-size:13px}</style>"
                + "<div class=big><b>" + String.format(Locale.getDefault(), "%,d", total) + "</b><span>" + esc(t("ads and trackers blocked")) + "</span></div>"
                + "<div class=two><div class=k><b>⏱ " + (secs >= 3600 ? (secs / 3600) + " " + esc(t("hr")) : (secs / 60) + " " + esc(t("min"))) + "</b><span>" + esc(t("time saved (about)")) + "</span></div><div class=k><b>📶 " + (mb >= 1024 ? String.format(Locale.US, "%.1f GB", mb / 1024f) : mb + " MB") + "</b><span>" + esc(t("data saved (about)")) + "</span></div></div>"
                + "<h3>" + esc(t("Last 7 days")) + "</h3><div class=chart>" + bars + "</div>"
                + "<h3>" + esc(t("Who tried to track you most")) + "</h3>" + (top.length() == 0 ? "<p style='color:" + sub + "'>" + esc(t("Nothing yet. Browse a bit and come back!")) + "</p>" : top.toString());
        WebView w = new WebView(this); w.setBackgroundColor(bg());
        w.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        Dialog d = new Dialog(this, darkUi ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setBackgroundColor(bg());
        box.setOnApplyWindowInsetsListener((v, ins) -> { if (Build.VERSION.SDK_INT >= 30) { android.graphics.Insets b = ins.getInsets(WindowInsets.Type.systemBars()); v.setPadding(b.left, b.top, b.right, b.bottom); } return ins; });
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(16), dp(10), dp(6), dp(4));
        TextView ti = new TextView(this); ti.setText("📊 " + t("Privacy report")); ti.setTextSize(20); ti.setTypeface(Typeface.DEFAULT_BOLD); ti.setTextColor(fg());
        head.addView(ti, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView x = icon(R.drawable.ic_close, 24); x.setOnClickListener(v -> d.dismiss()); head.addView(x, new LinearLayout.LayoutParams(dp(48), dp(48)));
        box.addView(head); box.addView(w, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        d.setContentView(box); d.show();
    }

    // ------------------------------------------------------------------ downloads, inside the app
    private void showDownloads() {
        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        final List<long[]> ids = new ArrayList<>(); final List<String> labels = new ArrayList<>(); final List<String> mimes = new ArrayList<>();
        ListView list = new ListView(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        list.setAdapter(ad);
        Runnable fill = () -> {
            ids.clear(); labels.clear(); mimes.clear();
            try (Cursor c = dm.query(new DownloadManager.Query())) {
                while (c != null && c.moveToNext()) {
                    long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                    String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                    int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    long got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)), all = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    String size = android.text.format.Formatter.formatShortFileSize(this, all > 0 ? all : got);
                    String state = st == DownloadManager.STATUS_SUCCESSFUL ? "✅ " + size : st == DownloadManager.STATUS_FAILED ? "⚠️ " + t("Failed") : st == DownloadManager.STATUS_PAUSED ? "⏸ " + t("Paused") : "⬇️ " + (all > 0 ? (got * 100 / all) + "%" : android.text.format.Formatter.formatShortFileSize(this, got));
                    ids.add(new long[]{id, st}); labels.add(title + "\n" + state); mimes.add(c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)));
                }
            } catch (Exception ignored) { }
            java.util.Collections.reverse(ids); java.util.Collections.reverse(labels); java.util.Collections.reverse(mimes);
            ad.notifyDataSetChanged();
        };
        fill.run();
        if (labels.isEmpty()) { toast(t("No downloads yet")); return; }
        AlertDialog d = new AlertDialog.Builder(this).setTitle("⬇️ " + t("Downloads")).setView(list).setPositiveButton(t("Close"), null)
                .setNeutralButton(t("All files"), (x, y) -> startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))).create();
        Runnable tick = new Runnable() { public void run() { if (!d.isShowing()) return; fill.run(); ui.postDelayed(this, 1000); } };
        list.setOnItemClickListener((p, v, pos, id) -> {
            if (ids.get(pos)[1] != DownloadManager.STATUS_SUCCESSFUL) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(dm.getUriForDownloadedFile(ids.get(pos)[0]), mimes.get(pos)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
            catch (Exception e) { toast(t("No app on this device can open that file.")); }
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> { dm.remove(ids.get(pos)[0]); fill.run(); toast(t("Deleted")); return true; });
        d.show(); ui.postDelayed(tick, 1000);
    }

    // ------------------------------------------------------------------ the toolbar's live state: back/forward, lock, shield count
    private final Runnable chromeR = this::updateChrome;
    private void updateChrome() {
        if (cur == null || backBtn == null) return;
        backBtn.setAlpha(cur.wv.canGoBack() ? 1f : .3f);
        fwdBtn.setAlpha(cur.wv.canGoForward() ? 1f : .3f);
        boolean web = cur.url != null && cur.url.startsWith("http"), secure = web && cur.url.startsWith("https");
        lockIcon.setImageResource(!web ? R.drawable.ic_search : secure ? R.drawable.ic_lock : R.drawable.ic_info);
        lockIcon.setColorFilter(web && !secure ? Color.parseColor("#D9822B") : fg());
        boolean off = web && (allowSites.contains(cur.host) || !prefs.getBoolean("adblock", true));
        shieldChip.setVisibility(web && !address.hasFocus() ? View.VISIBLE : View.GONE);
        Drawable sh = getDrawable(R.drawable.ic_shield).mutate();
        int col = off ? Color.parseColor("#8C86AD") : Color.parseColor("#1F9D55");
        sh.setTint(col); sh.setBounds(0, 0, dp(13), dp(13));
        shieldChip.setCompoundDrawablesRelative(sh, null, null, null); shieldChip.setCompoundDrawablePadding(dp(4));
        shieldChip.setTextColor(col);
        shieldChip.setText(off ? t("Off") : String.valueOf(cur.blocked));
    }

    // tap the lock or the shield: is the site secure, what was blocked, and blocking on/off for this site
    private void siteInfo() {
        if (cur == null || cur.url == null || !cur.url.startsWith("http")) { address.requestFocus(); return; }
        final String host = cur.host; final boolean off = allowSites.contains(host);
        String msg = (cur.url.startsWith("https") ? "🔒 " + t("The connection to this site is secure.") : "⚠️ " + t("This site isn’t secure. Don’t type passwords or card numbers here."))
                + "\n\n🛡 " + (off ? t("Ad and tracker blocking is off for this site.") : f("{0} ads and trackers blocked on this page", cur.blocked))
                + "\n\n" + f("{0} blocked since you installed NoamBrowser", String.format(Locale.getDefault(), "%,d", totalBlocked.get()));
        new AlertDialog.Builder(this).setTitle(host).setMessage(msg)
                .setPositiveButton(t(off ? "Turn blocking back on" : "Turn off blocking on this site"), (d, w) -> {
                    if (off) allowSites.remove(host); else allowSites.add(host);
                    prefs.edit().putStringSet("adAllow", new HashSet<>(allowSites)).apply();
                    cur.wv.reload();
                })
                .setNeutralButton("📊 " + t("Privacy report"), (d, w) -> privacyReport())
                .setNegativeButton(t("Close"), null).show();
    }

    // ------------------------------------------------------------------ the menu: a sheet that slides up from the bottom
    private void showSheet() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16), dp(10), dp(16), dp(16));
        GradientDrawable sbg = new GradientDrawable(); sbg.setColor(bg()); float r = dp(26); sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(sbg);
        View handle = new View(this); GradientDrawable hg = new GradientDrawable(); hg.setColor(darkUi ? Color.parseColor("#4A4468") : Color.parseColor("#D9D4EA")); hg.setCornerRadius(dp(3)); handle.setBackground(hg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(40), dp(5)); hlp.gravity = Gravity.CENTER_HORIZONTAL; hlp.bottomMargin = dp(12);
        box.addView(handle, hlp);
        final boolean web = cur != null && cur.url != null && cur.url.startsWith("http");
        if (web) {
            LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(4), 0, 0, dp(10));
            LinearLayout txt = new LinearLayout(this); txt.setOrientation(LinearLayout.VERTICAL);
            TextView tt = new TextView(this); tt.setText(TextUtils.isEmpty(cur.title) ? cur.host : cur.title); tt.setTextColor(fg()); tt.setTextSize(16); tt.setTypeface(Typeface.DEFAULT_BOLD); tt.setSingleLine(true); tt.setEllipsize(TextUtils.TruncateAt.END);
            TextView hh = new TextView(this); hh.setText(cur.host); hh.setTextColor(darkUi ? Color.parseColor("#A9A3C9") : Color.parseColor("#6E6890")); hh.setTextSize(13); hh.setSingleLine(true);
            txt.addView(tt); txt.addView(hh);
            head.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            ImageView star = icon(data.findBookmark(cur.url) != null ? R.drawable.ic_star : R.drawable.ic_star_border, 24);
            if (data.findBookmark(cur.url) != null) star.setColorFilter(Color.parseColor(ACCENT));
            star.setOnClickListener(v -> { d.dismiss(); bookmarkThis(); });
            ImageView shr = icon(R.drawable.ic_share, 24); shr.setOnClickListener(v -> { d.dismiss(); share(cur.url); });
            ImageView rl = icon(R.drawable.ic_refresh, 24); rl.setOnClickListener(v -> { d.dismiss(); cur.wv.reload(); });
            head.addView(star, new LinearLayout.LayoutParams(dp(44), dp(44))); head.addView(shr, new LinearLayout.LayoutParams(dp(44), dp(44))); head.addView(rl, new LinearLayout.LayoutParams(dp(44), dp(44)));
            box.addView(head);
            // quick settings for this page
            HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            chips.addView(chip("A−", v -> zoomText(-15)));
            chips.addView(chip(prefs.getInt("textZoom", 100) + "%", null));
            chips.addView(chip("A+", v -> zoomText(15)));
            chips.addView(chip((cur.desktop ? "✓ " : "") + "🖥 " + t("Desktop site"), v -> { d.dismiss(); setDesktop(cur, !cur.desktop); }));
            chips.addView(chip((darkUi ? "✓ " : "") + "🌙 " + t("Dark mode"), v -> { d.dismiss(); prefs.edit().putString("dark", darkUi ? "off" : "on").apply(); saveTabs(); recreate(); }));
            hs.addView(chips); box.addView(hs);
        }
        HorizontalScrollView hs2 = new HorizontalScrollView(this); hs2.setHorizontalScrollBarEnabled(false);
        LinearLayout chips2 = new LinearLayout(this); chips2.setPadding(0, dp(8), 0, 0);
        boolean vOn = vpn.state.equals("on");
        TextView vchip = chip((vOn ? "✓ " : "") + "🛡 VPN" + (vOn ? " · " + t("On") : ""), v -> { d.dismiss(); vpnSheet(); });
        if (vOn) { GradientDrawable g = new GradientDrawable(); g.setColor(Color.parseColor(ACCENT)); g.setCornerRadius(dp(18)); vchip.setBackground(g); vchip.setTextColor(Color.WHITE); }
        chips2.addView(vchip);
        hs2.addView(chips2); box.addView(hs2);
        List<Object[]> tiles = new ArrayList<>();
        tiles.add(new Object[]{"➕", t("New tab"), (Runnable) () -> newTab(null, false, true)});
        tiles.add(new Object[]{"🕶", t("Private tab"), (Runnable) () -> newTab(null, true, true)});
        tiles.add(new Object[]{"⭐", t("Bookmarks"), (Runnable) () -> showBookmarks("")});
        tiles.add(new Object[]{"🕘", t("History"), (Runnable) this::showHistory});
        tiles.add(new Object[]{"🔑", t("Passwords"), (Runnable) () -> unlockThen(this::showPasswords)});
        tiles.add(new Object[]{"⬇️", t("Downloads"), (Runnable) this::showDownloads});
        tiles.add(new Object[]{"📊", t("Privacy report"), (Runnable) this::privacyReport});
        tiles.add(new Object[]{"📚", t("Reading list"), (Runnable) this::showReading});
        tiles.add(new Object[]{"✅", t("To-dos"), (Runnable) this::showTodos});
        if (web) {
            tiles.add(new Object[]{"📖", t("Reader view"), (Runnable) this::reader});
            tiles.add(new Object[]{"🔊", t("Read aloud"), (Runnable) this::readAloud});
            tiles.add(new Object[]{"📸", t("Screenshot"), (Runnable) this::screenshot});
            tiles.add(new Object[]{"🔍", t("Find in page"), (Runnable) () -> { findBar.setVisibility(View.VISIBLE); findText.requestFocus(); cur.wv.setFindListener((a, n, done) -> findCount.setText(n == 0 ? "0" : (a + 1) + "/" + n)); }});
            tiles.add(new Object[]{"🌐", t("Translate"), (Runnable) this::translate});
            tiles.add(new Object[]{"🖨️", t("Print / PDF"), (Runnable) this::print});
            tiles.add(new Object[]{"📱", t("Add to home screen"), (Runnable) this::addToHome});
            tiles.add(new Object[]{"🔳", t("QR code"), (Runnable) this::showQr});
            tiles.add(new Object[]{"📝", t(data.noteFor(Data.siteOf(cur.host)).isEmpty() ? "Site note" : "Your note"), (Runnable) this::siteNote});
            tiles.add(new Object[]{data.findReading(cur.url) != null ? "✅" : "📚", t(data.findReading(cur.url) != null ? "In reading list" : "Read later"), (Runnable) () -> { if (data.findReading(cur.url) == null) { data.addReading(cur.url, cur.title); toast("📚 " + t("Saved to your reading list")); syncSoon(3000); } else showReading(); }});
            if (vault.signedIn() && !cur.priv) tiles.add(new Object[]{"📲", t("Send to device"), (Runnable) this::sendToDevice});
        }
        if (vault.signedIn()) tiles.add(new Object[]{"💻", t("Other devices"), (Runnable) this::showRemoteTabs});
        tiles.add(new Object[]{"☁️", vault.signedIn() ? vault.user : t("Sign in"), (Runnable) this::showAccount});
        tiles.add(new Object[]{"↩", t("Recently closed"), (Runnable) this::showClosed});
        tiles.add(new Object[]{"🔐", t("Site settings"), (Runnable) this::siteSettings});
        tiles.add(new Object[]{"⚙️", t("Settings"), (Runnable) this::showSettings});
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % 4 == 0) { row = new LinearLayout(this); row.setPadding(0, dp(8), 0, 0); box.addView(row); }
            Object[] tl = tiles.get(i); final Runnable run = (Runnable) tl[2];
            row.addView(tile((String) tl[0], (String) tl[1], v -> { d.dismiss(); run.run(); }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        for (int k = tiles.size() % 4; k != 0 && k < 4; k++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels, dp(560)), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        d.show();
    }

    private View tile(String emoji, String label, View.OnClickListener l) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_HORIZONTAL); v.setPadding(dp(2), dp(4), dp(2), dp(4));
        TextView e = new TextView(this); e.setText(emoji); e.setTextSize(22); e.setGravity(Gravity.CENTER);
        GradientDrawable c = new GradientDrawable(); c.setShape(GradientDrawable.OVAL); c.setColor(soft()); e.setBackground(c);
        v.addView(e, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView n = new TextView(this); n.setText(label); n.setTextSize(11.5f); n.setTextColor(fg()); n.setGravity(Gravity.CENTER); n.setMaxLines(2); n.setEllipsize(TextUtils.TruncateAt.END); n.setPadding(0, dp(5), 0, 0);
        v.addView(n);
        android.util.TypedValue tv = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) v.setBackgroundResource(tv.resourceId);
        v.setOnClickListener(l);
        return v;
    }
    private TextView chip(String text, View.OnClickListener l) {
        TextView c = new TextView(this); c.setText(text); c.setTextSize(13); c.setTextColor(fg()); c.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable g = new GradientDrawable(); g.setColor(soft()); g.setCornerRadius(dp(18)); c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMarginEnd(dp(8)); c.setLayoutParams(lp);
        if (l != null) c.setOnClickListener(l);
        return c;
    }
    private boolean barsShown = true;
    private void setBars(boolean on) {
        if (on == barsShown || bottom == null) return;
        barsShown = on;
        bottom.setVisibility(on ? View.VISIBLE : View.GONE);
        bottomLine.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void focusAddress() {
        address.requestFocus();
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        address.postDelayed(() -> im.showSoftInput(address, 0), 150);
    }

    // ------------------------------------------------------------------ to-dos and notes (the same ones as on your computer)
    private void showTodos() {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16), dp(4), dp(16), 0);
        LinearLayout add = new LinearLayout(this); add.setGravity(Gravity.CENTER_VERTICAL);
        EditText in = new EditText(this); in.setHint(t("Add a to-do")); in.setSingleLine(true); in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        add.addView(in, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView plus = pillBtn("＋", null); add.addView(plus);
        box.addView(add);
        ListView list = new ListView(this); list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        box.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));
        final List<JSONObject>[] items = new List[1];
        Runnable fill = () -> {
            items[0] = data.todoList();
            List<String> labels = new ArrayList<>(); for (JSONObject x : items[0]) labels.add(x.optString("text"));
            list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_multiple_choice, labels));
            for (int k = 0; k < items[0].size(); k++) list.setItemChecked(k, items[0].get(k).optBoolean("done"));
        };
        fill.run();
        Runnable doAdd = () -> { String x = in.getText().toString().trim(); if (x.isEmpty()) return; data.addTodo(x); in.setText(""); fill.run(); syncSoon(3000); };
        plus.setOnClickListener(v -> doAdd.run());
        in.setOnEditorActionListener((v, id, ev) -> { doAdd.run(); return true; });
        list.setOnItemClickListener((p, v, pos, id) -> { data.toggleTodo(items[0].get(pos)); syncSoon(3000); ui.postDelayed(fill, 250); });
        list.setOnItemLongClickListener((p, v, pos, id) -> { data.removeTodo(items[0].get(pos)); fill.run(); syncSoon(3000); toast(t("Deleted")); return true; });
        new AlertDialog.Builder(this).setTitle("✅ " + t("To-dos")).setView(box).setPositiveButton(t("Done"), null).show();
    }

    private void siteNote() {
        final String site = Data.siteOf(cur.host); if (site.isEmpty()) return;
        EditText in = new EditText(this); in.setText(data.noteFor(site)); in.setHint(t("Write anything about this site…")); in.setMinLines(4); in.setGravity(Gravity.TOP);
        LinearLayout box = new LinearLayout(this); box.setPadding(dp(20), dp(8), dp(20), 0); box.addView(in, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this).setTitle("📝 " + f("Note for {0}", site)).setView(box)
                .setPositiveButton(t("Save"), (d, w) -> { data.setNote(site, in.getText().toString()); syncSoon(3000); updateChrome(); })
                .setNeutralButton(t("Delete"), (d, w) -> { data.setNote(site, ""); syncSoon(3000); })
                .setNegativeButton(t("Cancel"), null).show();
    }

    // ------------------------------------------------------------------ the built-in VPN (Cloudflare WARP, only for NoamBrowser)
    private void updateVpnBadge() {
        if (vpnBadge == null) return;
        boolean on = vpn.state.equals("on"), busy = vpn.state.equals("connecting");
        vpnBadge.setVisibility(on || busy ? View.VISIBLE : View.GONE);
        vpnBadge.setText(busy ? "VPN…" : "VPN");
        vpnBadge.setAlpha(busy ? .6f : 1f);
    }
    private void toggleVpn() {
        if (vpn.state.equals("on") || vpn.state.equals("connecting")) { new Thread(vpn::disconnect).start(); toast("🛡 " + t("VPN off")); return; }
        Intent ask = android.net.VpnService.prepare(this);
        if (ask != null) { try { startActivityForResult(ask, REQ_VPN); } catch (Exception e) { toast(t("The VPN couldn’t connect.")); } return; }
        toast("🛡 " + t("Connecting the VPN…")); updateVpnBadge();
        new Thread(vpn::connect).start();
        ui.postDelayed(this::updateVpnBadge, 200);
    }
    private void vpnSheet() {
        boolean on = vpn.state.equals("on");
        new AlertDialog.Builder(this).setTitle("🛡 " + t("VPN") + (on ? " · " + t("On") : ""))
                .setMessage((on ? vpn.detail + "\n\n" : "") + t("The VPN hides your real location and IP address from the sites you visit, and encrypts your traffic on public Wi-Fi. It uses Cloudflare WARP, it’s free, and it only covers NoamBrowser, not your other apps."))
                .setPositiveButton(t(on ? "Turn off" : "Turn on"), (d, w) -> toggleVpn())
                .setNegativeButton(t("Close"), null).show();
    }

    // ------------------------------------------------------------------ site settings: remembered permissions and sites with blocking turned off
    private JSONObject perms() { try { return new JSONObject(prefs.getString("sitePerms", "{}")); } catch (Exception e) { return new JSONObject(); } }
    private String sitePerm(String host, String kind) { JSONObject o = perms().optJSONObject(host); return o == null ? null : o.optString(kind, null); }
    private void setSitePerm(String host, String kind, String v) {
        try { JSONObject all = perms(); JSONObject o = all.optJSONObject(host); if (o == null) o = new JSONObject(); if (v == null) o.remove(kind); else o.put(kind, v); if (o.length() == 0) all.remove(host); else all.put(host, o); prefs.edit().putString("sitePerms", all.toString()).apply(); } catch (Exception ignored) { }
    }
    private CheckBox rememberBox() { CheckBox c = new CheckBox(this); c.setText(t("Remember my choice for this site")); c.setChecked(true); return c; }
    private View wrap(View v) { FrameLayout f = new FrameLayout(this); f.setPadding(dp(20), dp(4), dp(20), 0); f.addView(v); return f; }
    private String permLabel(String kind, String v) {
        String k = t(kind.equals("location") ? "Location" : kind.equals("camera") ? "Camera" : kind.equals("mic") ? "Microphone" : "Camera and microphone");
        return k + ": " + t(v.equals("allow") ? "Allowed" : "Blocked");
    }
    private void siteSettings() {
        final List<String[]> rows = new ArrayList<>(); List<String> labels = new ArrayList<>();
        JSONObject all = perms(); JSONArray names = all.names();
        for (int i = 0; names != null && i < names.length(); i++) {
            String host = names.optString(i); JSONObject o = all.optJSONObject(host); JSONArray ks = o == null ? null : o.names();
            for (int k = 0; ks != null && k < ks.length(); k++) { rows.add(new String[]{"perm", host, ks.optString(k)}); labels.add(host + "\n     " + permLabel(ks.optString(k), o.optString(ks.optString(k)))); }
        }
        for (String h : new java.util.TreeSet<>(allowSites)) { rows.add(new String[]{"ads", h, ""}); labels.add(h + "\n     🛡 " + t("Ad blocking off")); }
        if (rows.isEmpty()) { new AlertDialog.Builder(this).setTitle("⚙️ " + t("Site settings")).setMessage(t("Nothing saved yet. When a site asks for your camera, microphone or location, NoamBrowser remembers your answer here.")).setPositiveButton(t("OK"), null).show(); return; }
        listDialog("⚙️ " + t("Site settings") + " · " + t("tap to reset"), labels, pos -> {
            String[] r = rows.get(pos);
            if (r[0].equals("perm")) setSitePerm(r[1], r[2], null);
            else { allowSites.remove(r[1]); prefs.edit().putStringSet("adAllow", new HashSet<>(allowSites)).apply(); }
            toast(t("Reset")); siteSettings();
        }, null);
    }

    // ------------------------------------------------------------------ start page: background and hidden sites
    private static final String[][] BACKGROUNDS = {
            {"Lavender", "linear-gradient(160deg,#FBFAFF,#EEE9FF)", "linear-gradient(160deg,#151229,#211A45)"},
            {"Sunset", "linear-gradient(160deg,#FFF4EC,#FFD9E2)", "linear-gradient(160deg,#2A1426,#3B1A2C)"},
            {"Ocean", "linear-gradient(160deg,#EAF6FF,#D3ECFF)", "linear-gradient(160deg,#0D1B2A,#13304A)"},
            {"Forest", "linear-gradient(160deg,#EEF8F0,#D6F0DC)", "linear-gradient(160deg,#0F1F17,#173326)"},
            {"Sand", "linear-gradient(160deg,#FBF7EF,#F1E6D2)", "linear-gradient(160deg,#1F1A12,#2E2619)"},
            {"Plain", "#FFFFFF", "#121212"},
    };
    // name (English, Hebrew), lat, lon, time zone, minutes before sunset for candle lighting
    private static final String[][] CITIES = {
            {"Jerusalem", "ירושלים", "31.769", "35.2163", "Asia/Jerusalem", "40"}, {"Beit Shemesh", "בית שמש", "31.7470", "34.9881", "Asia/Jerusalem", "30"},
            {"Bnei Brak", "בני ברק", "32.0807", "34.8338", "Asia/Jerusalem", "20"}, {"Tel Aviv", "תל אביב", "32.0853", "34.7818", "Asia/Jerusalem", "20"},
            {"Petah Tikva", "פתח תקווה", "32.0840", "34.8878", "Asia/Jerusalem", "20"}, {"Modi'in Illit", "מודיעין עילית", "31.9333", "35.0410", "Asia/Jerusalem", "30"},
            {"Elad", "אלעד", "32.0522", "34.9510", "Asia/Jerusalem", "20"}, {"Haifa", "חיפה", "32.7940", "34.9896", "Asia/Jerusalem", "30"},
            {"Beitar Illit", "ביתר עילית", "31.6969", "35.1150", "Asia/Jerusalem", "40"}, {"New York", "ניו יורק", "40.7128", "-74.0060", "America/New_York", "18"},
            {"Lakewood", "לייקווד", "40.0821", "-74.2097", "America/New_York", "18"}, {"London", "לונדון", "51.5074", "-0.1278", "Europe/London", "18"},
    };
    private static String zmanimCode;
    private String zmanimJs() {
        if (zmanimCode == null) { try (java.io.InputStream in = getAssets().open("zmanim.js")) { zmanimCode = new String(readFully(in), "UTF-8"); } catch (Exception e) { zmanimCode = ""; } }
        return zmanimCode;
    }
    private String zmanimCard(boolean dk) {
        int ci = prefs.getInt("zmanimCity", 0); if (ci < 0 || zmanimJs().isEmpty()) return "";
        String[] c = CITIES[Math.min(ci, CITIES.length - 1)];
        String names = T.hebrew ? "{sunrise:'הנץ',shma:'סוף זמן ק\"ש',tefila:'סוף זמן תפילה',chatzot:'חצות',minchaGedola:'מנחה גדולה',plag:'פלג המנחה',candles:'הדלקת נרות',sunset:'שקיעה',tzeit:'צאת הכוכבים'}"
                : "{sunrise:'Sunrise',shma:'Latest Shema',tefila:'Latest Shacharit',chatzot:'Chatzot',minchaGedola:'Mincha Gedola',plag:'Plag',candles:'Candles',sunset:'Sunset',tzeit:'Nightfall'}";
        String tile = dk ? "rgba(255,255,255,.08)" : "#FFFFFF";
        return "<a class=z href='noam://zmanim' id=zc style='display:none'></a><style>.z{display:block;width:100%;max-width:520px;margin-top:22px;background:" + tile + ";border-radius:20px;padding:14px 16px;color:inherit;text-decoration:none;box-shadow:0 3px 14px rgba(60,40,140," + (dk ? ".3" : ".10") + ")}"
                + ".z .h{display:flex;justify-content:space-between;gap:8px;font-size:13px;opacity:.8}.z .h b{font-size:15px;opacity:1}.z .r{display:flex;gap:6px;margin-top:10px;overflow-x:auto;scrollbar-width:none}"
                + ".z .r div{flex:0 0 auto;padding:7px 10px;border-radius:12px;background:rgba(107,78,255,.08);font-size:12px;text-align:center}.z .r div b{display:block;font-size:14px;margin-top:2px}.z .r div.n{background:" + ACCENT + ";color:#fff}.z .r div.p{opacity:.45}</style>"
                + "<script>" + zmanimJs() + "</script><script>(function R(){try{var Z=window.NoamZmanim,c={lat:" + c[2] + ",lon:" + c[3] + ",tz:'" + c[4] + "'},now=new Date(),day=now,z=Z.zmanim(c,now);if(z.polar)return;"
                + "var tomorrow=now>z.tzeit;if(tomorrow){day=new Date(+now+864e5);z=Z.zmanim(c,day);}"
                + "var N=" + names + ",wd=new Intl.DateTimeFormat('en-US',{weekday:'short',timeZone:c.tz}).format(day),fri=wd==='Fri',sat=wd==='Sat';if(fri)z.candles=new Date(+z.sunset-" + c[5] + "*60000);"
                + "if(sat){N=Object.assign({},N,{tzeit:" + (T.hebrew ? "'מוצאי שבת'" : "'Shabbat ends'") + "});z.tzeit=new Date(Math.max(+z.tzeit,+z.sunset+40*60000));}"
                + "var dd=Z.hebrewDate(new Date(+z.chatzot),c.tz),mo=dd.month,dn=dd.day,ev=null,fast=false;"
                + "if(mo==='Tevet'&&dn===10||mo==='Tamuz'&&(dn===17&&!sat||dn===18&&wd==='Sun')||mo==='Tishri'&&(dn===3&&!sat||dn===4&&wd==='Sun')||(mo==='Adar'||mo==='Adar II')&&(dn===13&&!sat&&wd!=='Fri'||dn===11&&wd==='Thu'))fast=true;"
                + "var L=" + (T.hebrew ? "{fast:'תענית',kip:'יום כיפור',av:'תשעה באב',rc:'ראש חודש',ch:'חנוכה',pu:'פורים',fb:'תחילת הצום',fe:'סוף הצום'}" : "{fast:'Fast day',kip:'Yom Kippur',av:'Tisha B\\'Av',rc:'Rosh Chodesh',ch:'Chanukah',pu:'Purim',fb:'Fast begins',fe:'Fast ends'}") + ";"
                + "if(fast)ev=L.fast;if(mo==='Tishri'&&dn===10)ev=L.kip;if(mo==='Av'&&(dn===9&&!sat||dn===10&&wd==='Sun'))ev=L.av;"
                + "if(!ev&&(dn===1&&mo!=='Tishri'||dn===30))ev=L.rc;if(mo==='Kislev'&&dn>=25||mo==='Tevet'&&dn<=(Z.hebrewDate(new Date(+day-3*864e5),c.tz).month==='Kislev'&&Z.hebrewDate(new Date(+day-3*864e5),c.tz).day===30?3:2)&&dn<=3)ev=(ev?ev+' · ':'')+L.ch;"
                + "if((mo==='Adar'||mo==='Adar II')&&dn===14)ev=L.pu;"
                + "if(fast){N=Object.assign({},N,{alot:L.fb,tzeit:L.fe});}"
                + "var keys=(fast?['alot']:[]).concat(['sunrise','shma','tefila','chatzot','minchaGedola','plag']).concat(fri?['candles']:[]).concat(['sunset','tzeit']),"
                + "hd=Z.hebrewDate(tomorrow||now>z.sunset?new Date(+now+864e5):now,c.tz),fmt=function(t){return t.toLocaleTimeString('" + (T.hebrew ? "he-IL" : "en-GB") + "',{hour:'2-digit',minute:'2-digit',timeZone:c.tz})};"
                + "var tag=tomorrow?" + (T.hebrew ? "'מחר · '" : "'Tomorrow · '") + ":'';if(fri)tag+=" + (T.hebrew ? "'ערב שבת · '" : "'Erev Shabbat · '") + ";if(sat)tag+=" + (T.hebrew ? "'שבת שלום · '" : "'Shabbat Shalom · '") + ";" + "if(ev)tag+=ev+' · ';"
                + "var nx=keys.find(function(k){return z[k]>now}),h='<div class=h><b>'+(" + (T.hebrew ? "hd.he" : "hd.en") + ")+'</b><span>'+tag+'" + esc(T.hebrew ? c[1] : c[0]) + "</span></div><div class=r>';"
                + "keys.forEach(function(k){h+='<div class=\"'+(k===nx?'n':z[k]<now?'p':'')+'\">'+N[k]+'<b>'+fmt(z[k])+'</b></div>'});var e=document.getElementById('zc');e.innerHTML=h+'</div>';e.style.display='block';"
                + "var n=e.querySelector('.n');if(n)n.scrollIntoView({inline:'center',block:'nearest'});"
                + "setTimeout(R,Math.max(6e4,(nx?z[nx]-now:36e5)+2e3));}catch(x){}})();</script>";
    }
    private void pickCity() {
        String[] names = new String[CITIES.length + 1];
        for (int i = 0; i < CITIES.length; i++) names[i] = T.hebrew ? CITIES[i][1] : CITIES[i][0];
        names[CITIES.length] = "✗ " + t("Don’t show zmanim");
        int sel = prefs.getInt("zmanimCity", 0); if (sel < 0) sel = CITIES.length;
        new AlertDialog.Builder(this).setTitle("🕯 " + t("Zmanim for")).setSingleChoiceItems(names, sel, (d, w) -> {
            prefs.edit().putInt("zmanimCity", w == CITIES.length ? -1 : w).apply(); d.dismiss();
            for (Tab x : tabs) if (isStart(x) && x.url.startsWith(START)) openStart(x);
        }).show();
    }
    private void customizeStart() {
        String[] names = new String[BACKGROUNDS.length + 2];
        for (int i = 0; i < BACKGROUNDS.length; i++) names[i] = "🎨 " + t(BACKGROUNDS[i][0]);
        names[BACKGROUNDS.length] = "🕯 " + t("Zmanim and Hebrew date") + "…";
        names[BACKGROUNDS.length + 1] = "👁 " + t("Show hidden sites again");
        new AlertDialog.Builder(this).setTitle(t("Customize the start page")).setItems(names, (d, w) -> {
            if (w == BACKGROUNDS.length) { pickCity(); return; }
            if (w < BACKGROUNDS.length) prefs.edit().putInt("startBg", w).apply();
            else prefs.edit().remove("hiddenTiles").apply();
            for (Tab x : tabs) if (isStart(x) && x.url.startsWith(START)) openStart(x);
        }).show();
    }

    private void tabsMenu() {
        String[] items = {t("New tab"), "🕶 " + t("New private tab"), t("Close this tab"), t("Close all tabs")};
        new AlertDialog.Builder(this).setItems(items, (d, w) -> {
            if (w == 0) newTab(null, false, true); else if (w == 1) newTab(null, true, true);
            else if (w == 2 && cur != null) closeTab(cur); else if (w == 3) for (Tab x : new ArrayList<>(tabs)) closeTab(x);
        }).show();
    }

    private void voiceSearch() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, t("Say what you’re looking for"));
        if (T.hebrew) i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
        try { startActivityForResult(i, REQ_VOICE); } catch (Exception e) { toast(t("Voice search isn’t available on this device.")); }
    }

    private void showReading() {
        List<JSONObject> l = data.readingList();
        if (l.isEmpty()) { toast(t("Your reading list is empty. Use “Read later” in the menu to save pages.")); return; }
        List<String> labels = new ArrayList<>();
        for (JSONObject r : l) labels.add((r.optBoolean("read") ? "✓  " : "📄  ") + r.optString("title"));
        listDialog("📚 " + t("Reading list"), labels, pos -> { JSONObject r = l.get(pos); data.markRead(r, true); syncSoon(3000); openHere(r.optString("url")); },
                pos -> { JSONObject r = l.get(pos);
                    new AlertDialog.Builder(this).setTitle(r.optString("title")).setItems(new String[]{t(r.optBoolean("read") ? "Mark as unread" : "Mark as read"), t("Delete")}, (d, w) -> {
                        if (w == 0) data.markRead(r, !r.optBoolean("read")); else data.removeReading(r);
                        syncSoon(3000); showReading();
                    }).show(); });
    }

    // a QR code of this page, so another phone can open it with its camera
    private void showQr() {
        String js;
        try (java.io.InputStream in = getAssets().open("qrcode.js")) { js = new String(readFully(in), "UTF-8"); } catch (Exception e) { return; }
        String url = cur.url;
        WebView w = new WebView(this);
        w.getSettings().setJavaScriptEnabled(true);
        w.setBackgroundColor(Color.WHITE);
        String html = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='margin:0;display:grid;place-items:center;background:#fff;font:13px system-ui;color:#555'>"
                + "<div id=q style='width:240px;height:240px'></div><p style='word-break:break-all;text-align:center;padding:0 16px;max-width:280px'>" + esc(url) + "</p>"
                + "<script>" + js.replace("</script", "<\\/script") + "</script><script>var q=qrcode(0,'M');q.addData(" + JSONObject.quote(url) + ");q.make();document.getElementById('q').innerHTML=q.createSvgTag({cellSize:6,margin:2,scalable:true});</script>";
        w.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null);
        new AlertDialog.Builder(this).setTitle("🔳 " + t("QR code")).setView(w).setPositiveButton(t("Close"), null).setNeutralButton(t("Share link"), (d, x) -> share(url)).show();
    }
    private static byte[] readFully(java.io.InputStream in) throws Exception { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toByteArray(); }

    // read the article aloud with the phone's own voice (works in Hebrew too)
    private android.speech.tts.TextToSpeech tts; private boolean ttsReady = false;
    private static final String TEXT_JS = "(function(){var best=document.body,score=0;document.querySelectorAll('article,main,div,section').forEach(function(el){var s=0;el.querySelectorAll(':scope > p, :scope > div > p').forEach(function(p){s+=p.innerText.length});if(s>score){score=s;best=el}});var h=document.querySelector('h1');return ((h?h.innerText+'. ':'')+(score>300?[].map.call(best.querySelectorAll('p,h2,h3,li'),function(p){return p.innerText}).join('\\n'):document.body.innerText)).slice(0,60000)})()";
    private void readAloud() {
        if (tts != null && tts.isSpeaking()) { tts.stop(); hidePrompt(); return; }
        final Tab tb = cur;
        tb.wv.evaluateJavascript(TEXT_JS, res -> {
            String text; try { text = (String) new org.json.JSONTokener(res).nextValue(); } catch (Exception e) { text = null; }
            if (text == null || text.trim().length() < 20) { toast(t("There’s nothing to read on this page.")); return; }
            final String body = text;
            Runnable speak = () -> {
                boolean he = body.matches("(?s).*[\\u0590-\\u05FF].*");
                tts.setLanguage(he ? new Locale("iw", "IL") : Locale.getDefault());
                int i = 0, n = 0;
                while (i < body.length()) {
                    int end = Math.min(body.length(), i + 3500); int cut = body.lastIndexOf('.', end); if (cut > i + 500 && end < body.length()) end = cut + 1;
                    tts.speak(body.substring(i, end), n == 0 ? android.speech.tts.TextToSpeech.QUEUE_FLUSH : android.speech.tts.TextToSpeech.QUEUE_ADD, null, "noam" + n);
                    i = end; n++;
                }
                prompt("🔊 " + t("Reading aloud…"), new String[]{t("Stop")}, new Runnable[]{() -> tts.stop()});
                ui.removeCallbacks(hidePromptR);
            };
            if (tts != null && ttsReady) speak.run();
            else tts = new android.speech.tts.TextToSpeech(this, st -> { ttsReady = st == android.speech.tts.TextToSpeech.SUCCESS; if (ttsReady) ui.post(speak); else toast(t("Read aloud isn’t available on this device.")); });
        });
    }

    // a picture of the page, saved to your photos and ready to share
    private void screenshot() {
        if (Build.VERSION.SDK_INT < 29) { toast(t("Screenshots need Android 10 or newer.")); return; }
        final Tab tb = cur; capture(tb, null);
        int[] loc = new int[2]; tb.wv.getLocationInWindow(loc);
        Bitmap b = Bitmap.createBitmap(tb.wv.getWidth(), tb.wv.getHeight(), Bitmap.Config.ARGB_8888);
        android.view.PixelCopy.request(getWindow(), new android.graphics.Rect(loc[0], loc[1], loc[0] + tb.wv.getWidth(), loc[1] + tb.wv.getHeight()), b, res -> {
            if (res != android.view.PixelCopy.SUCCESS) { toast(t("Couldn’t take the screenshot.")); return; }
            try {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "NoamBrowser-" + System.currentTimeMillis() + ".png");
                cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NoamBrowser");
                Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                prompt("📸 " + t("Screenshot saved to your photos"), new String[]{t("Share")}, new Runnable[]{() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), t("Share")))});
            } catch (Exception e) { toast(t("Couldn’t take the screenshot.")); }
        }, ui);
    }

    private void zoomText(int delta) {
        int z = Math.max(70, Math.min(200, prefs.getInt("textZoom", 100) + delta));
        prefs.edit().putInt("textZoom", z).apply();
        for (Tab x : tabs) x.wv.getSettings().setTextZoom(z);
        toast(t("Text size") + ": " + z + "%");
    }
    private void translate() {
        try { cur.wv.loadUrl("https://translate.google.com/translate?sl=auto&tl=" + (T.hebrew ? "iw" : "en") + "&u=" + URLEncoder.encode(cur.url, "UTF-8")); } catch (Exception ignored) { }
    }
    private void print() {
        android.print.PrintManager pm = (android.print.PrintManager) getSystemService(PRINT_SERVICE);
        String name = TextUtils.isEmpty(cur.title) ? cur.host : cur.title;
        if (pm != null) pm.print(name, cur.wv.createPrintDocumentAdapter(name), null);
    }

    // ------------------------------------------------------------------ menu (old popup, kept for keyboards with a Menu key)
    @Override public boolean onKeyUp(int code, KeyEvent e) { if (code == KeyEvent.KEYCODE_MENU) { showSheet(); return true; } return super.onKeyUp(code, e); }
    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        boolean web = cur != null && cur.url != null && cur.url.startsWith("http");
        m.add(0, 1, 0, t("New tab"));
        m.add(0, 2, 0, "🕶 " + t("New private tab"));
        if (cur != null && cur.wv.canGoForward()) m.add(0, 3, 0, t("Forward") + " →");
        if (web) {
            m.add(0, 5, 0, data.findBookmark(cur.url) != null ? "★ " + t("Edit bookmark") : "☆ " + t("Bookmark this page"));
            m.add(0, 6, 0, t("Share"));
            m.add(0, 7, 0, t("Find in page"));
            m.add(0, 14, 0, "📖 " + t("Reader view"));
            m.add(0, 8, 0, t("Desktop site")).setCheckable(true).setChecked(cur.desktop);
            m.add(0, 15, 0, t("Add to home screen"));
            if (vault.signedIn() && !cur.priv) m.add(0, 19, 0, "📲 " + t("Send to device"));
        }
        if (vault.signedIn()) m.add(0, 18, 0, "💻 " + t("Tabs on your other devices"));
        m.add(0, 9, 0, t("Bookmarks"));
        m.add(0, 10, 0, t("History"));
        m.add(0, 16, 0, t("Passwords"));
        m.add(0, 11, 0, t("Downloads"));
        m.add(0, 17, 0, "☁ " + (vault.signedIn() ? vault.user : t("NoamAccount")));
        if (web) m.add(0, 12, 0, "🛡 " + f("Blocked on this page: {0}", cur.blocked));
        m.add(0, 13, 0, t("Settings"));
        pm.setOnMenuItemClickListener(it -> { menuAction(it.getItemId()); return true; });
        pm.show();
    }

    private void menuAction(int id) {
        switch (id) {
            case 1: newTab(null, false, true); break;
            case 2: newTab(null, true, true); break;
            case 3: cur.wv.goForward(); break;
            case 5: bookmarkThis(); break;
            case 6: share(cur.url); break;
            case 7: findBar.setVisibility(View.VISIBLE); findText.requestFocus(); cur.wv.setFindListener((a, n, done) -> findCount.setText(n == 0 ? "0" : (a + 1) + "/" + n)); break;
            case 8: setDesktop(cur, !cur.desktop); break;
            case 9: showBookmarks(""); break;
            case 10: showHistory(); break;
            case 11: startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
            case 12: toast(f("{0} ads and trackers blocked on this page", cur.blocked)); break;
            case 13: showSettings(); break;
            case 14: reader(); break;
            case 15: addToHome(); break;
            case 16: unlockThen(this::showPasswords); break;
            case 17: showAccount(); break;
            case 18: showRemoteTabs(); break;
            case 19: sendToDevice(); break;
        }
    }

    private void setDesktop(Tab tb, boolean on) {
        tb.desktop = on;
        WebSettings s = tb.wv.getSettings();
        String ua = WebSettings.getDefaultUserAgent(this).replace("; wv)", ")").replaceAll("Version/\\S+ ", "");
        s.setUserAgentString(on ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " + ua.replaceAll(".*(Chrome/\\S+).*", "$1") + " Safari/537.36" : ua);
        s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        tb.wv.reload();
    }

    private void closeFind() {
        findBar.setVisibility(View.GONE);
        if (cur != null) cur.wv.clearMatches();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(findText.getWindowToken(), 0);
    }

    // reader view: just the article, in big clean text
    private static final String READER_JS = "(function(){var best=null,score=0;document.querySelectorAll('article,main,div,section').forEach(function(el){var s=0;el.querySelectorAll(':scope > p, :scope > div > p').forEach(function(p){s+=p.innerText.length});if(s>score){score=s;best=el}});"
            + "if(!best||score<500)return null;var c=best.cloneNode(true);c.querySelectorAll('script,style,iframe,form,nav,aside,button,svg,noscript,input,select,textarea,object,embed').forEach(function(x){x.remove()});"
            + "c.querySelectorAll('*').forEach(function(e){[].slice.call(e.attributes).forEach(function(a){if(/^on/i.test(a.name)||a.name=='style'||a.name=='class'||a.name=='id'||(a.name=='href'&&/^\\s*javascript:/i.test(a.value)))e.removeAttribute(a.name)});if(e.tagName=='IMG'){if(e.dataset&&e.dataset.src)e.src=e.dataset.src;e.removeAttribute('srcset')}});"
            + "var h=document.querySelector('h1');return JSON.stringify({title:(h&&h.innerText)||document.title,html:c.innerHTML,site:location.hostname})})()";

    private void reader() {
        final Tab tb = cur; if (tb == null) return;
        tb.wv.evaluateJavascript(READER_JS, res -> {
            try {
                if (res == null || res.equals("null")) { toast(t("Can’t open reader view on this page.")); return; }
                JSONObject o = new JSONObject(new org.json.JSONTokener(res).nextValue().toString());
                boolean dk = darkUi;
                String html = "<!doctype html><html dir=auto><head><meta name=viewport content='width=device-width,initial-scale=1'><meta http-equiv=Content-Security-Policy content=\"script-src 'none'\"><title>" + esc(o.optString("title")) + "</title><style>"
                        + "body{margin:0 auto;max-width:680px;padding:22px 20px 60px;font:19px/1.65 Georgia,'Noto Serif',serif;background:" + (dk ? "#17142A" : "#FBF8F1") + ";color:" + (dk ? "#E9E5F8" : "#24201A") + "}"
                        + "h1{font:700 27px/1.25 system-ui,sans-serif;margin:6px 0 4px}small{opacity:.6;font:13px system-ui,sans-serif}img,video,figure{max-width:100%;height:auto}a{color:" + ACCENT + "}pre{white-space:pre-wrap}"
                        + "</style></head><body><small>📖 " + esc(o.optString("site")) + "</small><h1>" + esc(o.optString("title")) + "</h1>" + o.optString("html") + "</body></html>";
                tb.wv.loadDataWithBaseURL(tb.url, html, "text/html", "utf-8", tb.url);
            } catch (Exception e) { toast(t("Can’t open reader view on this page.")); }
        });
    }

    private void addToHome() {
        if (Build.VERSION.SDK_INT < 26 || cur == null) return;
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) return;
        Icon icon = cur.icon != null ? Icon.createWithBitmap(Bitmap.createScaledBitmap(cur.icon, 96, 96, true)) : Icon.createWithResource(this, R.mipmap.ic_launcher);
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(cur.url), this, MainActivity.class);
        String label = TextUtils.isEmpty(cur.title) ? Uri.parse(cur.url).getHost() : cur.title;
        ShortcutInfo info = new ShortcutInfo.Builder(this, "site-" + Math.abs(cur.url.hashCode())).setShortLabel(label.length() > 24 ? label.substring(0, 24) : label).setIcon(icon).setIntent(open).build();
        sm.requestPinShortcut(info, null);
    }

    // ------------------------------------------------------------------ settings
    private void showSettings() {
        String engine = prefs.getString("engine", "duckduckgo");
        String engineName = ENGINES[0][1];
        for (String[] e : ENGINES) if (e[0].equals(engine)) engineName = e[1];
        String dark = prefs.getString("dark", "auto"), lang = prefs.getString("lang", "auto");
        String[] items = {
                "☁ " + (vault.signedIn() ? f("Signed in as {0}", vault.user) : t("NoamAccount")),
                t("Search engine") + ": " + engineName,
                (prefs.getBoolean("adblock", true) ? "✓ " : "✗ ") + t("Block ads and trackers"),
                (prefs.getBoolean("block3p", true) ? "✓ " : "✗ ") + t("Block third-party cookies"),
                (prefs.getBoolean("savePasswords", true) ? "✓ " : "✗ ") + t("Offer to save passwords"),
                (prefs.getBoolean("restore", true) ? "✓ " : "✗ ") + t("Reopen my tabs when I start"),
                (prefs.getBoolean("closeOld", false) ? "✓ " : "✗ ") + t("Close tabs I haven’t used for a week"),
                (prefs.getBoolean("hideBars", true) ? "✓ " : "✗ ") + t("Hide the toolbar while scrolling"),
                (prefs.getBoolean("cookies", true) ? "✓ " : "✗ ") + t("Hide cookie pop-ups"),
                (prefs.getBoolean("pip", true) ? "✓ " : "✗ ") + t("Keep full-screen videos playing in a small window"),
                (prefs.getBoolean("youtube", true) ? "✓ " : "✗ ") + t("Block YouTube ads"),
                (prefs.getBoolean("suggest", true) ? "✓ " : "✗ ") + t("Search suggestions (from DuckDuckGo)"),
                (prefs.getBoolean("bgAudio", false) ? "✓ " : "✗ ") + t("Keep playing audio when I leave the app"),
                (prefs.getBoolean("lockPrivate", false) ? "✓ " : "✗ ") + t("Lock private tabs with my screen lock"),
                (prefs.getBoolean("noImages", false) ? "✓ " : "✗ ") + t("Data saver: don’t load pictures"),
                "🌙 " + t("Dark mode") + ": " + t(dark.equals("on") ? "On" : dark.equals("off") ? "Off" : "Follow the phone"),
                "🔠 " + t("Text size") + ": " + prefs.getInt("textZoom", 100) + "%",
                "🌐 " + t("Language") + ": " + (lang.equals("he") ? "עברית" : lang.equals("en") ? "English" : t("Follow the phone")),
                t("Make NoamBrowser my default browser"),
                t("Clear browsing data"),
                t("Check for updates"),
                t("About NoamBrowser"),
        };
        new AlertDialog.Builder(this).setTitle(t("Settings")).setItems(items, (d, w) -> {
            switch (w) {
                case 0: showAccount(); break;
                case 1: {
                    String[] names = new String[ENGINES.length]; int sel = 0;
                    for (int i = 0; i < ENGINES.length; i++) { names[i] = ENGINES[i][1]; if (ENGINES[i][0].equals(engine)) sel = i; }
                    new AlertDialog.Builder(this).setTitle(t("Search engine")).setSingleChoiceItems(names, sel, (dd, i) -> { prefs.edit().putString("engine", ENGINES[i][0]).apply(); dd.dismiss(); showSettings(); }).show();
                    break;
                }
                case 2: flip("adblock"); showSettings(); break;
                case 3: flip("block3p"); for (Tab x : tabs) CookieManager.getInstance().setAcceptThirdPartyCookies(x.wv, !prefs.getBoolean("block3p", true)); showSettings(); break;
                case 4: flip("savePasswords"); showSettings(); break;
                case 5: flip("restore"); showSettings(); break;
                case 8: flip("cookies"); showSettings(); break;
                case 9: flip("pip"); showSettings(); break;
                case 10: flip("youtube"); toast(t("Takes effect in new tabs")); showSettings(); break;
                case 11: flip("suggest"); showSettings(); break;
                case 12: prefs.edit().putBoolean("bgAudio", !prefs.getBoolean("bgAudio", false)).apply(); showSettings(); break;
                case 13: prefs.edit().putBoolean("lockPrivate", !prefs.getBoolean("lockPrivate", false)).apply(); showSettings(); break;
                case 7: flip("hideBars"); setBars(true); showSettings(); break;
                case 6: prefs.edit().putBoolean("closeOld", !prefs.getBoolean("closeOld", false)).apply(); showSettings(); break;
                case 14: prefs.edit().putBoolean("noImages", !prefs.getBoolean("noImages", false)).apply(); for (Tab x : tabs) x.wv.getSettings().setBlockNetworkImage(prefs.getBoolean("noImages", false)); if (cur != null && prefs.getBoolean("noImages", false) == false) cur.wv.reload(); showSettings(); break;
                case 15: {
                    String[] opts = {t("Follow the phone"), t("On"), t("Off")}; String[] keys = {"auto", "on", "off"};
                    int sel = dark.equals("on") ? 1 : dark.equals("off") ? 2 : 0;
                    new AlertDialog.Builder(this).setTitle(t("Dark mode")).setSingleChoiceItems(opts, sel, (dd, i) -> { prefs.edit().putString("dark", keys[i]).apply(); dd.dismiss(); saveTabs(); recreate(); }).show();
                    break;
                }
                case 16: {
                    String[] opts = {"85%", "100%", "115%", "130%", "150%"}; int[] vals = {85, 100, 115, 130, 150};
                    int sel = 1; for (int i = 0; i < vals.length; i++) if (vals[i] == prefs.getInt("textZoom", 100)) sel = i;
                    new AlertDialog.Builder(this).setTitle(t("Text size")).setSingleChoiceItems(opts, sel, (dd, i) -> { prefs.edit().putInt("textZoom", vals[i]).apply(); for (Tab x : tabs) x.wv.getSettings().setTextZoom(vals[i]); dd.dismiss(); }).show();
                    break;
                }
                case 17: {
                    String[] opts = {t("Follow the phone"), "English", "עברית"}; String[] keys = {"auto", "en", "he"};
                    int sel = lang.equals("en") ? 1 : lang.equals("he") ? 2 : 0;
                    new AlertDialog.Builder(this).setTitle(t("Language")).setSingleChoiceItems(opts, sel, (dd, i) -> { prefs.edit().putString("lang", keys[i]).apply(); dd.dismiss(); saveTabs(); recreate(); }).show();
                    break;
                }
                case 18: {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); toast(t("Tap “Browser app” and pick NoamBrowser")); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    break;
                }
                case 19: clearData(); break;
                case 20: checkUpdate(true); break;
                case 21: {
                    new AlertDialog.Builder(this).setTitle("NoamBrowser " + version()).setMessage(t("A private browser by Noam. Ads and trackers are blocked, and nothing you do is sent to the developer.") + "\n\nnoamtoder.com")
                            .setPositiveButton(t("OK"), null).setNeutralButton(t("Check for updates"), (x, y) -> checkUpdate(true)).show();
                    break;
                }
            }
        }).show();
    }

    private static long parseLong(String s) { try { return Long.parseLong(s.trim()); } catch (Exception e) { return System.currentTimeMillis(); } }
    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    private void flip(String k) { prefs.edit().putBoolean(k, !prefs.getBoolean(k, true)).apply(); }

    private void clearData() {
        String[] items = {t("History"), t("Cookies and site data"), t("Cached images and files")};
        boolean[] on = {true, true, true};
        new AlertDialog.Builder(this).setTitle(t("Clear browsing data")).setMultiChoiceItems(items, on, (d, w, c) -> on[w] = c)
                .setPositiveButton(t("Clear"), (d, w) -> {
                    if (on[0]) { data.history = new JSONArray(); data.saveHistory(); for (Tab x : tabs) x.wv.clearHistory(); WebViewDatabase.getInstance(this).clearFormData(); }
                    if (on[1]) { CookieManager.getInstance().removeAllCookies(null); WebStorage.getInstance().deleteAllData(); }
                    if (on[2]) for (Tab x : tabs) x.wv.clearCache(true);
                    toast(t("Cleared"));
                }).setNegativeButton(t("Cancel"), null).show();
    }

    // ------------------------------------------------------------------ bookmarks (with folders, like on your computer)
    private void bookmarkThis() {
        JSONObject b = data.findBookmark(cur.url);
        if (b == null) { data.addBookmark(cur.url, cur.title, MOBILE); toast("★ " + t("Bookmarked")); syncSoon(3000); b = data.findBookmark(cur.url); }
        editBookmark(b);
    }

    private void editBookmark(JSONObject b) {
        if (b == null) return;
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = new EditText(this); name.setText(b.optString("title")); name.setHint(t("Name"));
        box.addView(name);
        TextView fl = new TextView(this); fl.setText(t("Folder")); fl.setPadding(0, dp(10), 0, 0); box.addView(fl);
        List<String> folders = data.allFolders(); if (!folders.contains(MOBILE)) folders.add(MOBILE);
        List<String> labels = new ArrayList<>(); for (String x : folders) labels.add(x.isEmpty() ? t("Bookmarks bar") : x);
        Spinner sp = new Spinner(this); sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        sp.setSelection(Math.max(0, folders.indexOf(b.optString("folder", ""))));
        box.addView(sp);
        new AlertDialog.Builder(this).setTitle(t("Edit bookmark")).setView(box)
                .setPositiveButton(t("Save"), (d, w) -> { data.editBookmark(b, name.getText().toString().trim(), folders.get(sp.getSelectedItemPosition())); syncSoon(3000); })
                .setNeutralButton(t("Remove bookmark"), (d, w) -> { data.removeBookmark(b); toast(t("Bookmark removed")); syncSoon(3000); })
                .setNegativeButton(t("Cancel"), null).show();
    }

    private void showBookmarks(String folder) {
        if (data.bookmarks.length() == 0) { toast(t("No bookmarks yet")); return; }
        final List<String> subs = data.subfolders(folder);
        final List<JSONObject> items = data.inFolder(folder);
        List<String> labels = new ArrayList<>();
        if (!folder.isEmpty()) labels.add("‹ " + (folder.contains(Data.SEP) ? folder.substring(folder.lastIndexOf(Data.SEP) + Data.SEP.length()) : folder));
        for (String s : subs) labels.add("📁 " + s.substring(s.lastIndexOf(Data.SEP) < 0 ? 0 : s.lastIndexOf(Data.SEP) + Data.SEP.length()));
        for (JSONObject b : items) labels.add("★ " + b.optString("title"));
        final int off = folder.isEmpty() ? 0 : 1;
        String title = folder.isEmpty() ? t("Bookmarks") : folder;
        listDialog(title, labels, pos -> {
            if (pos < off) { int k = folder.lastIndexOf(Data.SEP); showBookmarks(k < 0 ? "" : folder.substring(0, k)); }
            else if (pos - off < subs.size()) showBookmarks(subs.get(pos - off));
            else openHere(items.get(pos - off - subs.size()).optString("url"));
        }, pos -> { if (pos - off >= subs.size()) editBookmark(items.get(pos - off - subs.size())); });
    }

    private void openHere(String url) { if (cur == null) newTab(url, false, false); else cur.wv.loadUrl(url); }

    // ------------------------------------------------------------------ history
    private void showHistory() {
        if (data.history.length() == 0) { toast(t("No history yet")); return; }
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        EditText search = new EditText(this); search.setHint("🔍 " + t("Search history")); search.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(dp(16), 0, dp(16), 0);
        box.addView(search, lp);
        ListView list = new ListView(this);
        box.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        final List<String> urls = new ArrayList<>();
        Runnable fill = () -> {
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<String> names = new ArrayList<>(); urls.clear();
            Calendar c = Calendar.getInstance(); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0);
            long today = c.getTimeInMillis(), yesterday = today - 86400_000L; String lastGroup = "";
            java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(this), df = android.text.format.DateFormat.getMediumDateFormat(this);
            for (int i = data.history.length() - 1; i >= 0 && names.size() < 400; i--) {
                JSONObject o = data.history.optJSONObject(i); String u = o.optString("url"), ti = o.optString("title");
                if (!q.isEmpty() && !u.toLowerCase(Locale.ROOT).contains(q) && !ti.toLowerCase(Locale.ROOT).contains(q)) continue;
                long tm = o.optLong("t"); String g = tm >= today ? t("Today") : tm >= yesterday ? t("Yesterday") : df.format(new java.util.Date(tm));
                if (!g.equals(lastGroup)) { names.add("— " + g + " —"); urls.add(null); lastGroup = g; }
                names.add(tf.format(new java.util.Date(tm)) + "  " + ti); urls.add(u);
            }
            list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        };
        fill.run();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { fill.run(); }
            public void afterTextChanged(Editable e) { }
        });
        AlertDialog d = new AlertDialog.Builder(this).setTitle(t("History")).setView(box).setNegativeButton(t("Close"), null)
                .setNeutralButton(t("Clear history"), (x, y) -> { data.history = new JSONArray(); data.saveHistory(); toast(t("Cleared")); }).create();
        list.setOnItemClickListener((p, v, pos, id) -> { if (urls.get(pos) != null) { d.dismiss(); openHere(urls.get(pos)); } });
        d.show();
    }

    interface IntCb { void run(int i); }

    private void listDialog(String title, List<String> items, IntCb tap, IntCb longTap) {
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, items));
        AlertDialog d = new AlertDialog.Builder(this).setTitle(title).setView(list).setNegativeButton(t("Close"), null).create();
        list.setOnItemClickListener((p, v, pos, id) -> { d.dismiss(); tap.run(pos); });
        if (longTap != null) list.setOnItemLongClickListener((p, v, pos, id) -> { d.dismiss(); longTap.run(pos); return true; });
        d.show();
    }

    // ------------------------------------------------------------------ saved passwords (after unlocking the phone)
    @SuppressWarnings("deprecation")
    private void unlockThen(Runnable r) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) { r.run(); return; }
        Intent i = km.createConfirmDeviceCredentialIntent(t("Confirm it’s you"), t("Unlock your phone to see your passwords"));
        if (i == null) { r.run(); return; }
        afterUnlock = r;
        startActivityForResult(i, REQ_UNLOCK);
    }

    private void showPasswords() {
        if (data.passwords.length() == 0) { new AlertDialog.Builder(this).setTitle(t("Passwords")).setMessage(t("No saved passwords yet. When you log in to a site, NoamBrowser offers to save it.")).setPositiveButton(t("OK"), null).show(); return; }
        List<JSONObject> all = new ArrayList<>(); for (int i = 0; i < data.passwords.length(); i++) all.add(data.passwords.optJSONObject(i));
        all.sort((a, b) -> a.optString("origin").compareTo(b.optString("origin")));
        List<String> labels = new ArrayList<>();
        for (JSONObject p : all) labels.add("🔑 " + Uri.parse(p.optString("origin")).getHost() + "\n     " + p.optString("username"));
        listDialog(t("Passwords"), labels, pos -> {
            JSONObject p = all.get(pos);
            String[] acts = {t("Copy username"), t("Copy password"), t("Show password"), t("Open"), t("Delete password")};
            new AlertDialog.Builder(this).setTitle(Uri.parse(p.optString("origin")).getHost() + " · " + p.optString("username")).setItems(acts, (d, w) -> {
                if (w == 0) copy(p.optString("username"));
                else if (w == 1) copy(p.optString("password"));
                else if (w == 2) new AlertDialog.Builder(this).setMessage(p.optString("password")).setPositiveButton(t("OK"), null).show();
                else if (w == 3) newTab(p.optString("origin"), false, false);
                else { data.removePassword(p); toast(t("Delete")); }
            }).show();
        }, null);
    }

    // ------------------------------------------------------------------ NoamAccount
    private boolean syncing = false;
    private final Runnable periodic = new Runnable() { public void run() { if (vault.signedIn()) syncSoon(0); ui.postDelayed(this, 5 * 60_000); } };
    private final Runnable syncNow = this::syncInBackground;
    private void syncSoon(long ms) { if (vault == null || !vault.signedIn()) return; ui.removeCallbacks(syncNow); ui.postDelayed(syncNow, ms); }
    private void syncInBackground() {
        if (syncing || !vault.signedIn()) return;
        syncing = true;
        new Thread(() -> {
            String got = "";
            try { got = vault.sync(); } catch (Exception ignored) { }
            final String g = got;
            ui.post(() -> {
                syncing = false;
                if (g.contains("bookmarks") || g.contains("history")) for (Tab x : tabs) if (isStart(x) && x.url.startsWith(START)) openStart(x);
                if (accountRefresh != null) accountRefresh.run();
                showIncoming();
            });
        }).start();
    }
    private Runnable accountRefresh;

    // ------------------------------------------------------------------ tabs across devices
    private void showIncoming() {
        List<JSONObject> got;
        synchronized (vault.incoming) { got = new ArrayList<>(vault.incoming); vault.incoming.clear(); }
        if (got.isEmpty()) return;
        if (got.size() == 1) {
            JSONObject x = got.get(0);
            prompt("📲 " + f("Tab from {0}: {1}", x.optString("from"), x.optString("title")), new String[]{t("Open")}, new Runnable[]{() -> newTab(x.optString("url"), false, false)});
        } else {
            prompt("📲 " + f("{0} tabs from your other devices", got.size()), new String[]{t("Open")}, new Runnable[]{() -> { for (JSONObject x : got) newTab(x.optString("url"), false, false); }});
        }
    }

    private void showRemoteTabs() {
        if (!vault.signedIn()) { showAccount(); return; }
        JSONArray r = vault.remoteTabs;
        if (r.length() == 0) { toast(t("No open tabs on your other devices right now")); syncSoon(0); return; }
        List<String> labels = new ArrayList<>(); final List<String> urls = new ArrayList<>();
        for (int i = 0; i < r.length(); i++) {
            JSONObject d = r.optJSONObject(i); JSONArray tbs = d.optJSONArray("tabs");
            labels.add((d.optString("platform").equals("android") ? "📱 " : "💻 ") + d.optString("name")); urls.add(null);
            for (int k = 0; tbs != null && k < tbs.length(); k++) { JSONObject x = tbs.optJSONObject(k); labels.add("     " + x.optString("title")); urls.add(x.optString("url")); }
        }
        listDialog(t("Tabs on your other devices"), labels, pos -> { if (urls.get(pos) != null) newTab(urls.get(pos), false, false); }, null);
    }

    private void sendToDevice() {
        if (!vault.signedIn()) { showAccount(); return; }
        final List<JSONObject> others = new ArrayList<>();
        for (int i = 0; i < vault.devices.length(); i++) { JSONObject d = vault.devices.optJSONObject(i); if (d != null && !vault.deviceId().equals(d.optString("device"))) others.add(d); }
        if (others.isEmpty()) { toast(t("Sign in on your computer to send tabs to it")); return; }
        String[] names = new String[others.size()]; for (int i = 0; i < names.length; i++) names[i] = others.get(i).optString("name");
        final String url = cur.url, title = cur.title;
        new AlertDialog.Builder(this).setTitle("📲 " + t("Send to device")).setItems(names, (d, w) -> {
            try { vault.sendTab(others.get(w).optString("device"), url, title); syncSoon(0); toast(f("Sent to {0}. It opens there the next time it syncs.", names[w])); } catch (Exception e) { toast(e.getMessage()); }
        }).show();
    }

    private void showAccount() {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(22), dp(8), dp(22), dp(4));
        ScrollView sv = new ScrollView(this); sv.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("☁ NoamAccount").setView(sv);
        if (!vault.signedIn()) {
            TextView about = new TextView(this); about.setText(t("Sign in with the same NoamAccount as on your computer. Bookmarks, history and passwords sync, encrypted so only you can read them.")); about.setPadding(0, 0, 0, dp(10));
            box.addView(about);
            EditText user = new EditText(this); user.setHint(t("Username")); user.setSingleLine(true); user.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); box.addView(user);
            EditText pass = new EditText(this); pass.setHint(t("Password")); pass.setSingleLine(true); pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); box.addView(pass);
            TextView err = new TextView(this); err.setTextColor(Color.parseColor("#D33")); err.setPadding(0, dp(6), 0, 0); box.addView(err);
            AlertDialog d = b.setPositiveButton(t("Sign in"), null).setNeutralButton(t("Create account"), null).setNegativeButton(t("Cancel"), null).create();
            d.setOnShowListener(x -> {
                View.OnClickListener go = v -> {
                    boolean create = v == d.getButton(AlertDialog.BUTTON_NEUTRAL);
                    String u = user.getText().toString(), p = pass.getText().toString();
                    if (u.trim().isEmpty() || p.isEmpty()) return;
                    err.setTextColor(fg()); err.setText(t("Signing in… (this takes a few seconds)"));
                    d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false); d.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
                    new Thread(() -> {
                        String e = null;
                        try { vault.signIn(u, p, create); } catch (Exception ex) { e = ex.getMessage(); }
                        final String fe = e;
                        ui.post(() -> {
                            if (fe != null && !vault.signedIn()) { err.setTextColor(Color.parseColor("#D33")); err.setText(fe); d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); d.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true); return; }
                            d.dismiss(); toast(f("Signed in as {0}", vault.user));
                            for (Tab tb : tabs) if (isStart(tb) && tb.url.startsWith(START)) openStart(tb);
                            showAccount();
                        });
                    }).start();
                };
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(go);
                d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(go);
            });
            d.show();
            return;
        }
        TextView who = new TextView(this); who.setTextSize(17); who.setTypeface(Typeface.DEFAULT_BOLD); who.setText(f("Signed in as {0}", vault.user)); box.addView(who);
        TextView state = new TextView(this); state.setPadding(0, dp(4), 0, dp(10)); box.addView(state);
        Switch sp = new Switch(this); sp.setText(t("Sync passwords")); sp.setChecked(vault.syncPasswords()); sp.setOnCheckedChangeListener((v, c) -> prefs.edit().putBoolean("syncPasswords", c).apply()); box.addView(sp);
        Switch sh = new Switch(this); sh.setText(t("Sync history")); sh.setChecked(vault.syncHistory()); sh.setOnCheckedChangeListener((v, c) -> prefs.edit().putBoolean("syncHistory", c).apply()); box.addView(sh);
        TextView devs = new TextView(this); devs.setPadding(0, dp(12), 0, 0); box.addView(devs);
        accountRefresh = () -> {
            state.setText(syncing ? t("Syncing…") : !vault.error.isEmpty() ? "⚠ " + vault.error : vault.last == 0 ? t("Never synced") : f("Last synced: {0}", android.text.format.DateUtils.getRelativeTimeSpanString(vault.last)));
            StringBuilder s = new StringBuilder(t("Your devices") + ":\n");
            for (int i = 0; i < vault.devices.length(); i++) { JSONObject dv = vault.devices.optJSONObject(i); if (dv == null) continue; s.append("• ").append(dv.optString("name")).append(vault.deviceId().equals(dv.optString("device")) ? " (" + t("this phone") + ")" : "").append("\n"); }
            devs.setText(s.toString().trim());
        };
        accountRefresh.run();
        AlertDialog d = b.setPositiveButton(t("Sync now"), null).setNeutralButton(t("Sign out"), (x, y) -> {
            CheckBox cb = new CheckBox(this); cb.setText(t("Remove this phone from your account too")); cb.setChecked(true);
            LinearLayout w = new LinearLayout(this); w.setPadding(dp(20), dp(10), dp(20), 0); w.addView(cb);
            new AlertDialog.Builder(this).setTitle(t("Sign out")).setView(w).setPositiveButton(t("Sign out"), (q, r) -> new Thread(() -> { vault.signOut(cb.isChecked()); ui.post(() -> { for (Tab tb : tabs) if (isStart(tb) && tb.url.startsWith(START)) openStart(tb); toast(t("Sign out")); }); }).start()).setNegativeButton(t("Cancel"), null).show();
        }).setNegativeButton(t("Close"), null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { syncSoon(0); state.setText(t("Syncing…")); }));
        d.setOnDismissListener(x -> accountRefresh = null);
        d.show();
    }

    // ------------------------------------------------------------------ updates (from GitHub releases)
    private void checkUpdate(boolean manual) {
        prefs.edit().putLong("updateChecked", System.currentTimeMillis()).apply();
        new Thread(() -> {
            String err = null, newer = null, apk = null;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL("https://api.github.com/repos/ntoder/NoamBrowser/releases/latest").openConnection();
                h.setRequestProperty("Accept", "application/vnd.github+json"); h.setConnectTimeout(12000); h.setReadTimeout(20000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream()))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
                JSONObject rel = new JSONObject(sb.toString());
                String tag = rel.optString("tag_name").replaceFirst("^v", "");
                JSONArray assets = rel.optJSONArray("assets");
                for (int i = 0; assets != null && i < assets.length(); i++) { String n = assets.getJSONObject(i).optString("name"); if (n.endsWith("-android.apk")) apk = assets.getJSONObject(i).optString("browser_download_url"); }
                if (apk != null && newerThan(tag, version())) newer = tag;
            } catch (Exception e) { err = t("Couldn’t check for updates."); }
            final String fe = err, fn = newer, fa = apk;
            ui.post(() -> {
                if (fn != null) prompt("⬆ " + f("NoamBrowser {0} is available.", fn), new String[]{t("Update"), t("Not now")}, new Runnable[]{() -> installUpdate(fa, fn), null});
                else if (manual) toast(fe != null ? fe : t("You have the newest version."));
            });
        }).start();
    }
    static boolean newerThan(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parse(x[i]) : 0, q = i < y.length ? parse(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
    private static int parse(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (Exception e) { return 0; } }

    private void installUpdate(String url, String ver) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast(t("Allow NoamBrowser to install updates, then tap Update again."));
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            ui.postDelayed(() -> checkUpdate(false), 15000);
            return;
        }
        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.setTitle("NoamBrowser " + ver); r.setMimeType("application/vnd.android.package-archive");
        r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "NoamBrowser-" + ver + ".apk");
        long id = dm.enqueue(r);
        toast(t("Downloading the update…"));
        ui.postDelayed(new Runnable() {
            int tries = 0;
            public void run() {
                try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
                    if (c != null && c.moveToFirst()) {
                        int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                        if (st == DownloadManager.STATUS_SUCCESSFUL) {
                            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(dm.getUriForDownloadedFile(id), "application/vnd.android.package-archive")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                            saveTabs(); startActivity(i); return;
                        }
                        if (st == DownloadManager.STATUS_FAILED) { toast(t("Couldn’t check for updates.")); return; }
                    }
                } catch (Exception ignored) { }
                if (++tries < 600) ui.postDelayed(this, 1000);
            }
        }, 1000);
    }

    // ------------------------------------------------------------------ downloads
    private String pendingDl;
    private void download(String url, String ua, String disp, String mime) {
        if (!url.startsWith("http")) { toast(t("This file can’t be downloaded here.")); return; }
        if (Build.VERSION.SDK_INT < 29 && !has(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            pendingDl = url; requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE); return;
        }
        try {
            String name = URLUtil.guessFileName(url, disp, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            if (cur == null || !cur.priv) { String cookies = CookieManager.getInstance().getCookie(url); if (cookies != null) r.addRequestHeader("Cookie", cookies); }
            r.addRequestHeader("User-Agent", ua != null ? ua : cur.wv.getSettings().getUserAgentString());
            if (mime != null) r.setMimeType(mime);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            toast(f("Downloading {0}", name));
        } catch (Exception e) { toast(e.getMessage()); }
    }

    // ------------------------------------------------------------------ permissions (camera, mic, location, Netflix)
    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private void askPermission(PermissionRequest req) {
        List<String> res = new ArrayList<>();
        for (String r : req.getResources()) res.add(r);
        // protected video (Netflix, Spotify, Disney+…) is allowed without asking, like Chrome does
        if (res.size() == 1 && res.get(0).equals(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) { req.grant(req.getResources()); return; }
        List<String> android = new ArrayList<>();
        boolean cam = res.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE), mic = res.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
        if (cam) android.add(Manifest.permission.CAMERA);
        if (mic) android.add(Manifest.permission.RECORD_AUDIO);
        if (!cam && !mic) { req.grant(req.getResources()); return; }
        String what = t(cam && mic ? "camera and microphone" : cam ? "camera" : "microphone");
        final String host = req.getOrigin().getHost(), kind = cam && mic ? "cammic" : cam ? "camera" : "mic";
        Runnable allow = () -> {
            List<String> need = new ArrayList<>(); for (String p : android) if (!has(p)) need.add(p);
            if (need.isEmpty()) req.grant(req.getResources());
            else { pendingPerm = req; requestPermissions(need.toArray(new String[0]), REQ_MEDIA); }
        };
        String saved = sitePerm(host, kind);
        if ("allow".equals(saved)) { allow.run(); return; }
        if ("block".equals(saved)) { req.deny(); return; }
        CheckBox remember = rememberBox();
        new AlertDialog.Builder(this).setMessage(f("{0} wants to use your {1}.", host, what)).setView(wrap(remember))
                .setPositiveButton(t("Allow"), (d, w) -> { if (remember.isChecked()) setSitePerm(host, kind, "allow"); allow.run(); })
                .setNegativeButton(t("Block"), (d, w) -> { if (remember.isChecked()) setSitePerm(host, kind, "block"); req.deny(); }).setOnCancelListener(d -> req.deny()).show();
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
    protected void onActivityResult(int code, int result, Intent d) {
        super.onActivityResult(code, result, d);
        if (code == REQ_FILE && fileCallback != null) { fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, d)); fileCallback = null; }
        if (code == REQ_VPN) { if (result == RESULT_OK) { toast("🛡 " + t("Connecting the VPN…")); new Thread(vpn::connect).start(); ui.postDelayed(this::updateVpnBadge, 200); } else toast(t("The VPN needs your OK to connect.")); }
        if (code == REQ_VOICE && result == RESULT_OK && d != null) {
            java.util.ArrayList<String> said = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (said != null && !said.isEmpty()) { address.setText(said.get(0)); go(said.get(0)); }
        }
        if (code == REQ_UNLOCK) { Runnable r = afterUnlock, fail = afterLockFail; afterUnlock = null; afterLockFail = null; if (result == RESULT_OK) { if (r != null) r.run(); } else if (fail != null) fail.run(); }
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

    // ------------------------------------------------------------------ picture-in-picture: a full-screen video keeps playing in a small window
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (fullView != null && Build.VERSION.SDK_INT >= 26 && prefs.getBoolean("pip", true)) {
            try { enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16, 9)).build()); } catch (Exception ignored) { }
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean inPip, Configuration c) {
        super.onPictureInPictureModeChanged(inPip, c);
        if (!inPip && fullView != null && cur != null) cur.wv.onResume();
    }

    // ------------------------------------------------------------------ links from other apps
    @Override
    protected void onNewIntent(Intent intent) { super.onNewIntent(intent); handleIntent(intent); }

    private boolean handleIntent(Intent i) {
        if (i == null) return false;
        String a = i.getAction();
        if (a != null && a.startsWith("com.noamtoder.browser.")) { // home-screen shortcuts, the widget and the quick-settings tile
            final String what = a.substring(22);
            ui.post(() -> {
                switch (what) {
                    case "NEW_TAB": newTab(null, false, true); break;
                    case "PRIVATE_TAB": newTab(null, true, true); break;
                    case "READING": showReading(); break;
                    case "TODOS": showTodos(); break;
                    case "SEARCH": if (cur == null || !isStart(cur)) newTab(null, false, true); else focusAddress(); break;
                    case "VOICE": voiceSearch(); break;
                    case "VPN": vpnSheet(); break;
                    case "VPN_ON": if (!vpn.state.equals("on")) toggleVpn(); break;
                }
            });
            return what.equals("NEW_TAB") || what.equals("PRIVATE_TAB") || what.equals("SEARCH");
        }
        if (Intent.ACTION_VIEW.equals(a) && i.getData() != null) {
            String u = i.getDataString();
            if (u != null && (u.startsWith("http://") || u.startsWith("https://"))) { newTab(u, false, false); return true; }
            return false;
        }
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
        StringBuilder sb = new StringBuilder(); JSONArray open = new JSONArray();
        for (Tab x : tabs) if (!x.priv && x.url != null && x.url.startsWith("http")) {
            sb.append(x.url).append('\t').append(x.used).append('\n');
            try { open.put(new JSONObject().put("url", x.url).put("title", TextUtils.isEmpty(x.title) ? x.url : x.title)); } catch (Exception ignored) { }
        }
        prefs.edit().putString("tabs", sb.toString()).apply();
        if (vault != null) vault.openTabs = open;
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFull(); return; }
        if (findBar.getVisibility() == View.VISIBLE) { closeFind(); return; }
        if (promptBar.getVisibility() == View.VISIBLE) { hidePrompt(); return; }
        if (address.hasFocus()) { address.clearFocus(); content.requestFocus(); return; }
        if (cur != null && cur.wv.canGoBack()) { cur.wv.goBack(); return; }
        if (cur != null && tabs.size() > 1) { closeTab(cur); return; }
        super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause();
        paused = true;
        if (Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode()) { saveStats(); return; }
        saveStats(); saveTabs(); CookieManager.getInstance().flush();
        if (cur != null && !(cur.playing && prefs.getBoolean("bgAudio", false))) cur.wv.onPause(); // keep music and podcasts playing if you asked for that
        syncSoon(0);
    }
    private boolean paused = false;
    @Override protected void onResume() { super.onResume();
        if (paused && cur != null && cur.priv && prefs.getBoolean("lockPrivate", false) && !locking) {
            locking = true; content.setVisibility(View.INVISIBLE);
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null && km.isDeviceSecure()) {
                afterUnlock = () -> { content.setVisibility(View.VISIBLE); locking = false; };
                afterLockFail = () -> { locking = false; content.setVisibility(View.VISIBLE); for (Tab x : new ArrayList<>(tabs)) if (x.priv) closeTab(x); toast(t("Private tabs closed")); };
                @SuppressWarnings("deprecation") Intent i = km.createConfirmDeviceCredentialIntent(t("Confirm it’s you"), t("Unlock to see your private tabs"));
                if (i != null) startActivityForResult(i, REQ_UNLOCK); else { content.setVisibility(View.VISIBLE); locking = false; }
            } else { content.setVisibility(View.VISIBLE); locking = false; }
        }
        paused = false;
        if (cur != null) cur.wv.onResume(); if (vault != null && vault.signedIn() && System.currentTimeMillis() - vault.last > 60_000) syncSoon(800); }
    @Override protected void onDestroy() { if (tts != null) tts.shutdown(); ui.removeCallbacksAndMessages(null); for (Tab x : tabs) x.wv.destroy(); super.onDestroy(); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private void copy(String s) { ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("NoamBrowser", s)); toast(t("Copied")); }
    private void share(String s) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), t("Share"))); }
}
