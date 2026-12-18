package cz.privatni.prohlizec;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Patterns;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {

    private static final String HOME_URL = "file:///android_asset/start.html";
    private static final int REQ_FILE = 10;
    private static final int REQ_STORAGE = 11;

    /** Název a adresa pro hledání. Pořadí musí sedět se start.html. */
    private static final String[][] ENGINES = {
            {"DuckDuckGo", "https://duckduckgo.com/?q="},
            {"Google", "https://www.google.com/search?q="},
            {"Seznam", "https://search.seznam.cz/?q="},
            {"Startpage", "https://www.startpage.com/do/search?q="},
    };
    /** Výchozí vyhledávač: Google. */
    private static final int DEFAULT_ENGINE = 1;

    /** Skryje běžné reklamní rámečky, které po zablokování zůstanou prázdné. */
    private static final String COSMETIC_JS = "(function(){"
            + "if(document.getElementById('__sp_ab'))return;"
            + "var s=document.createElement('style');s.id='__sp_ab';"
            + "s.textContent='ins.adsbygoogle,.adsbygoogle,[id^=\"div-gpt-ad\"],[id^=\"google_ads_iframe\"],"
            + "[data-google-query-id],iframe[src*=\"doubleclick.net\"],iframe[src*=\"googlesyndication.com\"],"
            + "amp-ad,amp-embed[type=\"taboola\"],[id^=\"taboola-\"],.trc_related_container,.OUTBRAIN,"
            + "[data-ad-slot],[id^=\"ssp-zone\"],[id^=\"sklik\"]"
            + "{display:none!important}';"
            + "(document.head||document.documentElement).appendChild(s);})();";

    private WebView web;
    private LinearLayout mainUi;
    private FrameLayout webContainer;
    private FrameLayout fullscreen;
    private EditText urlBar;
    private ProgressBar progress;
    private ImageButton btnBack;
    private ImageButton btnForward;
    private ImageButton btnReload;
    private TextView shield;

    private SharedPreferences prefs;
    private volatile boolean adblockOn = true;
    private boolean imagesOn = true;
    private int engine;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicInteger blockedOnPage = new AtomicInteger();
    private final AtomicBoolean shieldUpdatePosted = new AtomicBoolean();
    /** Doména otevřené stránky; když ji uživatel otevřel sám, její vlastní obsah neblokujeme. */
    private volatile String pageSite;

    private boolean isLoading;
    private boolean clearHistoryOnLoad;
    private long lastBackPress;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private ValueCallback<Uri[]> filePathCallback;
    private String[] pendingDownload;

    // ------------------------------------------------------------------ životní cyklus

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nejdřív smazat zbytky z minula, teprve potom vytvořit WebView.
        Privacy.wipeDiskOnce(this);
        AdBlocker.load(this);

        prefs = getSharedPreferences("nastaveni", MODE_PRIVATE);
        adblockOn = prefs.getBoolean("adblock", true);
        imagesOn = prefs.getBoolean("images", true);
        engine = prefs.getInt("engine", DEFAULT_ENGINE);
        if (engine < 0 || engine >= ENGINES.length) engine = DEFAULT_ENGINE;

        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        setContentView(R.layout.activity_main);
        mainUi = findViewById(R.id.main_ui);
        webContainer = findViewById(R.id.web_container);
        fullscreen = findViewById(R.id.fullscreen);
        urlBar = findViewById(R.id.url_bar);
        progress = findViewById(R.id.progress);
        btnBack = findViewById(R.id.btn_back);
        btnForward = findViewById(R.id.btn_forward);
        btnReload = findViewById(R.id.btn_reload);
        shield = findViewById(R.id.shield);

        setupSystemBars();
        setupToolbar();
        setupBack();
        web = createWebView();

        String restored = state != null ? state.getString("url") : null;
        if (!handleIntent(getIntent())) {
            if (restored != null && !restored.startsWith(HOME_URL)) web.loadUrl(restored);
            else loadHome();
        }
        updateNav();
        updateShield();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        // Jen aktuální adresa, žádná historie.
        if (web != null && web.getUrl() != null) out.putString("url", web.getUrl());
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) {
            web.onPause();
            web.pauseTimers();
        }
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            web.resumeTimers();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            if (isFinishing()) Privacy.wipeRuntime(this, web);
            webContainer.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------ WebView

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createWebView() {
        WebView w = new WebView(this);
        w.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);           // potřebuje většina webů, při ukončení se maže
        s.setCacheMode(WebSettings.LOAD_DEFAULT); // cache jen po dobu relace = rychlé načítání
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(false);      // žádná vyskakovací okna
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        //noinspection deprecation
        s.setSaveFormData(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setBlockNetworkImage(!imagesOn);
        s.setOffscreenPreRaster(true);
        // Bez značky "wv" weby posílají plnou mobilní verzi jako běžnému prohlížeči.
        String ua = s.getUserAgentString();
        if (ua != null) {
            s.setUserAgentString(ua.replace("; wv)", ")").replaceAll("Version/\\d+\\.\\d+ ", ""));
        }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, false); // sledovací cookies třetích stran ne

        if (Build.VERSION.SDK_INT >= 26) {
            w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }

        w.setWebViewClient(new Client());
        w.setWebChromeClient(new Chrome());
        w.setDownloadListener((url, userAgent, contentDisposition, mimeType, length) ->
                startDownload(url, userAgent, contentDisposition, mimeType));
        w.setOnLongClickListener(v -> onWebLongClick());

        webContainer.addView(w);
        return w;
    }

    private final class Client extends WebViewClient {

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            return handleNavigation(req.getUrl(), req.isForMainFrame(),
                    req.hasGesture() || req.isRedirect());
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            if (!adblockOn || req.isForMainFrame()) return null;
            Uri u = req.getUrl();
            String scheme = u.getScheme();
            if (!"http".equals(scheme) && !"https".equals(scheme)) return null;
            String host = u.getHost();
            if (!AdBlocker.isBlocked(host)) return null;
            String site = pageSite;
            if (site != null && host != null && (host.equals(site) || host.endsWith("." + site))) {
                return null; // obsah stránky, kterou si uživatel výslovně otevřel
            }
            blockedOnPage.incrementAndGet();
            postShieldUpdate();
            return new WebResourceResponse("text/plain", "utf-8",
                    new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            isLoading = true;
            blockedOnPage.set(0);
            String host = Uri.parse(url).getHost();
            pageSite = (host != null && AdBlocker.isBlocked(host)) ? siteOf(host) : null;
            progress.setProgress(5);
            progress.setVisibility(View.VISIBLE);
            updateUrlBar(url);
            updateNav();
            updateShield();
        }

        @Override
        public void onPageCommitVisible(WebView view, String url) {
            if (adblockOn) view.evaluateJavascript(COSMETIC_JS, null);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            isLoading = false;
            if (clearHistoryOnLoad) {
                clearHistoryOnLoad = false;
                view.clearHistory();
            }
            if (adblockOn) view.evaluateJavascript(COSMETIC_JS, null);
            progress.setVisibility(View.INVISIBLE);
            updateUrlBar(view.getUrl());
            updateNav();
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            updateUrlBar(url);
            updateNav();
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // Spadlý vykreslovací proces: WebView zahodit a založit nový, aplikace nespadne.
            if (view == web) {
                webContainer.removeView(web);
                web.destroy();
                web = createWebView();
                loadHome();
                toast("Stránka spadla, načteno znovu");
            }
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {

        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            progress.setProgress(Math.max(5, newProgress));
            if (newProgress >= 100) progress.setVisibility(View.INVISIBLE);
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (customView != null) {
                callback.onCustomViewHidden();
                return;
            }
            customView = view;
            customViewCallback = callback;
            fullscreen.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            fullscreen.setVisibility(View.VISIBLE);
            mainUi.setVisibility(View.GONE);
            setSystemBarsHidden(true);
        }

        @Override
        public void onHideCustomView() {
            exitFullscreen();
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (filePathCallback != null) filePathCallback.onReceiveValue(null);
            filePathCallback = callback;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE);
                return true;
            } catch (ActivityNotFoundException e) {
                filePathCallback = null;
                toast("Není aplikace pro výběr souboru");
                return false;
            }
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            request.deny(); // kamera ani mikrofon pro weby
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin,
                                                       GeolocationPermissions.Callback callback) {
            callback.invoke(origin, false, false); // poloha se nesdílí
        }
    }

    // ------------------------------------------------------------------ navigace

    private void loadHome() {
        web.loadUrl(HOME_URL + "#" + engine);
    }

    private void navigate(String input) {
        String url = toUrl(input);
        if (url == null) return;
        hideKeyboard();
        urlBar.clearFocus();
        web.requestFocus();
        web.loadUrl(url);
    }

    private String toUrl(String input) {
        String t = input == null ? "" : input.trim();
        if (t.isEmpty()) return null;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return t;
        if (lower.equals("about:blank")) return t;
        if (!t.contains(" ") && (t.contains(".") || lower.startsWith("localhost"))
                && Patterns.WEB_URL.matcher(t).matches()) {
            return "https://" + t;
        }
        return ENGINES[engine][1] + Uri.encode(t);
    }

    /** @return true = WebView adresu nenačte (řešíme ji sami nebo ji blokujeme). */
    private boolean handleNavigation(Uri uri, boolean mainFrame, boolean userInitiated) {
        String scheme = uri.getScheme();
        if (scheme == null) return true;
        scheme = scheme.toLowerCase(Locale.ROOT);
        switch (scheme) {
            case "http":
            case "https":
            case "about":
            case "data":
            case "blob":
                return false;
            case "file":
                return !uri.toString().startsWith("file:///android_asset/");
            default:
                break;
        }
        // Odkazy do jiných aplikací jen na kliknutí uživatele, ne automaticky ze stránky.
        if (!mainFrame || !userInitiated) return true;
        final String url = uri.toString();
        switch (scheme) {
            case "tel":
            case "mailto":
            case "sms":
            case "geo":
                openExternal(url);
                break;
            default:
                new AlertDialog.Builder(this)
                        .setMessage("Stránka chce otevřít jinou aplikaci. Povolit?")
                        .setPositiveButton("Otevřít", (d, w) -> openExternal(url))
                        .setNegativeButton("Zrušit", null)
                        .show();
        }
        return true;
    }

    private void openExternal(String url) {
        Intent intent = null;
        try {
            if (url.startsWith("intent:")) {
                intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            }
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            String fallback = intent != null ? intent.getStringExtra("browser_fallback_url") : null;
            if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                web.loadUrl(fallback);
            } else {
                toast("Žádná aplikace tento odkaz neumí otevřít");
            }
        } catch (Exception e) {
            toast("Odkaz nelze otevřít");
        }
    }

    private boolean handleIntent(Intent intent) {
        if (intent == null || web == null) return false;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            String scheme = intent.getData().getScheme();
            if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                web.loadUrl(intent.getDataString());
                return true;
            }
        } else if (Intent.ACTION_WEB_SEARCH.equals(action)) {
            String url = toUrl(intent.getStringExtra(SearchManager.QUERY));
            if (url != null) {
                web.loadUrl(url);
                return true;
            }
        }
        return false;
    }

    private static String siteOf(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        int last = h.lastIndexOf('.');
        if (last <= 0) return h;
        int prev = h.lastIndexOf('.', last - 1);
        return prev < 0 ? h : h.substring(prev + 1);
    }

    // ------------------------------------------------------------------ horní lišta

    private void setupToolbar() {
        btnBack.setOnClickListener(v -> {
            if (web.canGoBack()) web.goBack();
        });
        btnForward.setOnClickListener(v -> {
            if (web.canGoForward()) web.goForward();
        });
        btnReload.setOnClickListener(v -> {
            if (isLoading) web.stopLoading();
            else web.reload();
        });
        findViewById(R.id.btn_menu).setOnClickListener(this::showMenu);
        shield.setOnClickListener(v -> showShieldDialog());

        urlBar.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                navigate(urlBar.getText().toString());
                return true;
            }
            return false;
        });
        urlBar.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && web != null) updateUrlBar(web.getUrl());
        });
    }

    private void updateUrlBar(String url) {
        if (urlBar.hasFocus()) return;
        if (url == null || url.startsWith(HOME_URL) || url.equals("about:blank")) {
            urlBar.setText("");
        } else {
            urlBar.setText(url);
        }
    }

    private void updateNav() {
        if (web == null) return;
        boolean back = web.canGoBack();
        boolean fwd = web.canGoForward();
        btnBack.setEnabled(back);
        btnBack.setAlpha(back ? 1f : 0.35f);
        btnForward.setEnabled(fwd);
        btnForward.setAlpha(fwd ? 1f : 0.35f);
        btnReload.setImageResource(isLoading ? R.drawable.ic_close : R.drawable.ic_refresh);
    }

    private void postShieldUpdate() {
        if (shieldUpdatePosted.compareAndSet(false, true)) {
            ui.postDelayed(() -> {
                shieldUpdatePosted.set(false);
                updateShield();
            }, 250);
        }
    }

    private void updateShield() {
        shield.setText(adblockOn ? String.valueOf(blockedOnPage.get()) : "vyp");
        shield.setAlpha(adblockOn ? 1f : 0.45f);
    }

    private void showShieldDialog() {
        String msg = adblockOn
                ? "Na této stránce zablokováno požadavků: " + blockedOnPage.get()
                + "\nReklamních domén v seznamu: " + AdBlocker.size()
                : "Blokování reklam je vypnuté.";
        new AlertDialog.Builder(this)
                .setTitle("Blokování reklam")
                .setMessage(msg)
                .setPositiveButton(adblockOn ? "Vypnout" : "Zapnout", (d, w) -> setAdblock(!adblockOn))
                .setNegativeButton("Zavřít", null)
                .show();
    }

    private void setAdblock(boolean on) {
        adblockOn = on;
        prefs.edit().putBoolean("adblock", on).apply();
        updateShield();
        web.reload();
    }

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, "Nová relace (smazat vše)");
        m.add(0, 2, 1, "Blokovat reklamy").setCheckable(true).setChecked(adblockOn);
        m.add(0, 3, 2, "Načítat obrázky").setCheckable(true).setChecked(imagesOn);
        m.add(0, 4, 3, "Vyhledávač: " + ENGINES[engine][0]);
        m.add(0, 5, 4, "Aktualizovat seznam reklam");
        m.add(0, 6, 5, "Sdílet odkaz");
        m.add(0, 7, 6, "Ukončit a smazat vše");
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    newSession();
                    break;
                case 2:
                    setAdblock(!adblockOn);
                    break;
                case 3:
                    imagesOn = !imagesOn;
                    prefs.edit().putBoolean("images", imagesOn).apply();
                    web.getSettings().setBlockNetworkImage(!imagesOn);
                    toast(imagesOn ? "Obrázky zapnuty" : "Obrázky vypnuty – rychlejší načítání");
                    if (imagesOn) web.reload();
                    break;
                case 4:
                    chooseEngine();
                    break;
                case 5:
                    updateBlocklist();
                    break;
                case 6:
                    shareUrl(web.getUrl());
                    break;
                case 7:
                    exitAndWipe();
                    break;
                default:
                    return false;
            }
            return true;
        });
        pm.show();
    }

    private void chooseEngine() {
        String[] names = new String[ENGINES.length];
        for (int i = 0; i < ENGINES.length; i++) names[i] = ENGINES[i][0];
        new AlertDialog.Builder(this)
                .setTitle("Vyhledávač")
                .setSingleChoiceItems(names, engine, (d, which) -> {
                    engine = which;
                    prefs.edit().putInt("engine", which).apply();
                    d.dismiss();
                    String url = web.getUrl();
                    if (url == null || url.startsWith(HOME_URL)) loadHome();
                })
                .show();
    }

    private void updateBlocklist() {
        toast("Stahuji aktuální seznam reklam…");
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            String msg;
            try {
                msg = "Seznam aktualizován: " + AdBlocker.update(app) + " domén";
            } catch (Exception e) {
                msg = "Aktualizace selhala: " + e.getMessage();
            }
            final String m = msg;
            ui.post(() -> Toast.makeText(app, m, Toast.LENGTH_LONG).show());
        }, "adblock-update").start();
    }

    private void newSession() {
        Privacy.wipeRuntime(this, web);
        blockedOnPage.set(0);
        clearHistoryOnLoad = true;
        loadHome();
        toast("Vše smazáno, nová relace");
    }

    private void exitAndWipe() {
        Privacy.wipeRuntime(this, web);
        finishAndRemoveTask();
    }

    // ------------------------------------------------------------------ tlačítko zpět

    private void setupBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
    }

    /** Jen Android 12 a starší; novější verze volají callback ze setupBack(). */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (customView != null) {
            exitFullscreen();
        } else if (urlBar.hasFocus()) {
            urlBar.clearFocus();
            hideKeyboard();
        } else if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            long now = System.currentTimeMillis();
            if (now - lastBackPress < 2000) {
                exitAndWipe();
            } else {
                lastBackPress = now;
                toast("Znovu stiskněte Zpět pro ukončení a smazání všeho");
            }
        }
    }

    // ------------------------------------------------------------------ celá obrazovka

    private void exitFullscreen() {
        if (customView == null) return;
        fullscreen.removeView(customView);
        fullscreen.setVisibility(View.GONE);
        mainUi.setVisibility(View.VISIBLE);
        customView = null;
        setSystemBarsHidden(false);
        WebChromeClient.CustomViewCallback cb = customViewCallback;
        customViewCallback = null;
        if (cb != null) cb.onCustomViewHidden();
    }

    @SuppressWarnings("deprecation")
    private void setSystemBarsHidden(boolean hide) {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                if (hide) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    c.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            View d = w.getDecorView();
            int f = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            int cur = d.getSystemUiVisibility();
            d.setSystemUiVisibility(hide ? (cur | f) : (cur & ~f));
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = hide
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            w.setAttributes(lp);
        }
        if (hide) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @SuppressWarnings("deprecation")
    private void setupSystemBars() {
        Window w = getWindow();
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 30) {
            // Obsah až pod systémové lišty, odsazení řešíme sami (Android 15+ to vyžaduje).
            w.setDecorFitsSystemWindows(false);
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(night ? 0 : mask, mask);
            }
            mainUi.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                return WindowInsets.CONSUMED;
            });
        } else if (!night && Build.VERSION.SDK_INT >= 26) {
            View d = w.getDecorView();
            d.setSystemUiVisibility(d.getSystemUiVisibility()
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    // ------------------------------------------------------------------ dlouhé podržení

    private boolean onWebLongClick() {
        WebView.HitTestResult hit = web.getHitTestResult();
        final String extra = hit.getExtra();
        if (extra == null) return false;
        switch (hit.getType()) {
            case WebView.HitTestResult.SRC_ANCHOR_TYPE:
                showLinkDialog(extra, null);
                return true;
            case WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE:
                // Pro obrázek v odkazu je extra adresa obrázku, odkaz si musíme vyžádat.
                Message msg = new Handler(Looper.getMainLooper(), m -> {
                    String href = m.getData().getString("url");
                    showLinkDialog(href != null ? href : extra, extra);
                    return true;
                }).obtainMessage();
                web.requestFocusNodeHref(msg);
                return true;
            case WebView.HitTestResult.IMAGE_TYPE:
                showLinkDialog(null, extra);
                return true;
            default:
                return false;
        }
    }

    private void showLinkDialog(final String link, final String image) {
        final java.util.List<String> labels = new java.util.ArrayList<>();
        final java.util.List<Runnable> actions = new java.util.ArrayList<>();
        if (link != null) {
            labels.add("Otevřít odkaz");
            actions.add(() -> web.loadUrl(link));
            labels.add("Kopírovat odkaz");
            actions.add(() -> copy(link));
            labels.add("Sdílet odkaz");
            actions.add(() -> shareUrl(link));
        }
        if (image != null) {
            labels.add("Otevřít obrázek");
            actions.add(() -> web.loadUrl(image));
            labels.add("Stáhnout obrázek");
            actions.add(() -> startDownload(image, web.getSettings().getUserAgentString(), null, null));
        }
        new AlertDialog.Builder(this)
                .setTitle(link != null ? link : image)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private void copy(String text) {
        ClipboardManager cb = getSystemService(ClipboardManager.class);
        if (cb != null) {
            cb.setPrimaryClip(ClipData.newPlainText("odkaz", text));
            if (Build.VERSION.SDK_INT < 33) toast("Zkopírováno");
        }
    }

    private void shareUrl(String url) {
        if (url == null || url.startsWith(HOME_URL)) return;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, url);
        startActivity(Intent.createChooser(i, "Sdílet odkaz"));
    }

    // ------------------------------------------------------------------ stahování a soubory

    private void startDownload(String url, String userAgent, String contentDisposition, String mime) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            toast("Tento typ stahování není podporován");
            return;
        }
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingDownload = new String[]{url, userAgent, contentDisposition, mime};
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            if (mime != null) r.setMimeType(mime);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) r.addRequestHeader("Cookie", cookies);
            if (userAgent != null) r.addRequestHeader("User-Agent", userAgent);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = getSystemService(DownloadManager.class);
            dm.enqueue(r);
            toast("Stahuji: " + name);
        } catch (Exception e) {
            toast("Stahování selhalo");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == REQ_STORAGE) {
            String[] p = pendingDownload;
            pendingDownload = null;
            if (p != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                startDownload(p[0], p[1], p[2], p[3]);
            } else if (p != null) {
                toast("Bez povolení nelze stahovat");
            }
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, results);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback == null) return;
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null && clip.getItemCount() > 0) {
                    result = new Uri[clip.getItemCount()];
                    for (int i = 0; i < result.length; i++) result[i] = clip.getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ------------------------------------------------------------------ pomocné

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
