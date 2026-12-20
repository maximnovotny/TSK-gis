package cz.diktafon;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.StatusBarManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.Icon;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.speech.SpeechRecognizer;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Jediná obrazovka: WebView s rozhraním z assets/ a most window.Android k nahrávání a přepisu. */
public class MainActivity extends Activity {

    private static final int BG = 0xFF0E1116;
    private static final int REQ_MIC = 1, REQ_NOTIF = 2, REQ_PHONE = 3, REQ_MEDIA = 4, REQ_PICK = 10;
    static final String A_OPEN = "cz.diktafon.OPEN";
    private static final String A_TILE_PREFS = "android.service.quicksettings.action.QS_TILE_PREFERENCES";

    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView web;
    private OnBackInvokedCallback backCallback;
    private MediaPlayer player;
    private String playId;
    private String startAfterMic;
    private boolean pageReady;
    private final List<String> pendingJs = new ArrayList<>();

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DictaService.channels(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        web = new WebView(this);
        web.setBackgroundColor(BG);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);

        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !request.getUrl().toString().startsWith("file:///android_asset/");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                for (String code : pendingJs) view.evaluateJavascript(code, null);
                pendingJs.clear();
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        setupSystemBars(root);
        setupBack();
        web.loadUrl("file:///android_asset/index.html");
        handleIntent(getIntent());
        CallImport.schedule(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (DictaWidget.A_ASK_MIC.equals(a)) {
            startAfterMic = DictaService.inCall(this) ? "call" : "dict";
            askMic();
        } else if (Intent.ACTION_SEND.equals(a)) {
            Uri u = streamOf(i);
            if (u != null) importUri(u);
        } else if (A_OPEN.equals(a)) {
            String id = i.getStringExtra(DictaService.EX_ID);
            if (id != null) jsWhenReady("window.openItem && openItem(" + JSONObject.quote(id) + ")");
        } else if (A_TILE_PREFS.equals(a)) {
            jsWhenReady("window.openSettingsView && openSettingsView()");
        }
        i.setAction(null);
    }

    @SuppressWarnings("deprecation")
    private static Uri streamOf(Intent i) {
        if (Build.VERSION.SDK_INT >= 33) return i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        return i.getParcelableExtra(Intent.EXTRA_STREAM);
    }

    @SuppressWarnings("deprecation")
    private void setupSystemBars(View root) {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            w.setNavigationBarContrastEnforced(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            w.setStatusBarColor(BG);
            w.setNavigationBarColor(BG);
        }
    }

    private void setupBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    private void handleBack() {
        web.evaluateJavascript("(function(){try{return !!(window.onAndroidBack && window.onAndroidBack());}catch(e){return false;}})()",
                value -> {
                    if (!"true".equals(value)) moveTaskToBack(true);
                });
    }

    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        js("window.onAndroidResume && onAndroidResume()");
        DictaWidget.updateAll(this);
        if (CallImport.enabled(this)) new Thread(() -> CallImport.scan(getApplicationContext(), true), "hovory-hledani").start();
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        stopPlayer();
        web.destroy();
        super.onDestroy();
    }

    /** Spustí JS, až bude stránka načtená (záměr z oznámení nebo dlaždice přijde dřív). */
    private void jsWhenReady(String code) {
        if (pageReady) js(code);
        else pendingJs.add(code);
    }

    private void js(String code) {
        main.post(() -> {
            if (web != null) web.evaluateJavascript(code, null);
        });
    }

    // ------------------------------------------------------------------ oprávnění

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void askMic() {
        List<String> p = new ArrayList<>();
        if (!granted(Manifest.permission.RECORD_AUDIO)) p.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) p.add(Manifest.permission.POST_NOTIFICATIONS);
        if (p.isEmpty()) {
            startPending();
            return;
        }
        requestPermissions(p.toArray(new String[0]), REQ_MIC);
    }

    private void startPending() {
        String m = startAfterMic;
        startAfterMic = null;
        if (m != null && granted(Manifest.permission.RECORD_AUDIO)) startRec(m);
    }

    private void startRec(String mode) {
        Intent i = DictaService.intent(this, DictaService.A_START);
        if (mode != null && !mode.isEmpty() && !"auto".equals(mode)) i.putExtra(DictaService.EX_MODE, mode);
        DictaService.command(this, i);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            if (granted(Manifest.permission.RECORD_AUDIO)) startPending();
            else {
                startAfterMic = null;
                if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                    Toast.makeText(this, R.string.mic_denied, Toast.LENGTH_LONG).show();
                }
            }
        }
        if (requestCode == REQ_PHONE) CallService.refresh();
        if (requestCode == REQ_MEDIA) {
            CallImport.enable(this, CallImport.hasPerm(this));
            if (!CallImport.hasPerm(this) && !shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_AUDIO)) {
                Toast.makeText(this, R.string.media_denied, Toast.LENGTH_LONG).show();
            }
        }
        DictaWidget.updateAll(this);
        js("window.onPerms && onPerms()");
    }

    // ------------------------------------------------------------------ import

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null && data.getData() != null) importUri(data.getData());
    }

    private String nameOf(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null) return n;
            }
        } catch (RuntimeException ignored) {
        }
        String last = u.getLastPathSegment();
        return last != null ? last : "nahravka";
    }

    /** Zkopíruje soubor do mezipaměti (přístup k URI by vypršel) a předá ho službě k převodu. */
    private void importUri(Uri u) {
        js("window.onImport && onImport('copy')");
        new Thread(() -> {
            String name = nameOf(u);
            File tmp = new File(getCacheDir(), "import-" + System.currentTimeMillis());
            boolean ok = false;
            try (InputStream in = getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(tmp)) {
                if (in != null) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    ok = true;
                }
            } catch (IOException | RuntimeException ignored) {
            }
            final boolean success = ok;
            String title = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "");
            main.post(() -> {
                if (!success) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    js("window.onImport && onImport('fail')");
                    return;
                }
                DictaService.command(this, DictaService.intent(this, DictaService.A_IMPORT)
                        .putExtra(DictaService.EX_PATH, tmp.getAbsolutePath())
                        .putExtra(DictaService.EX_NAME, title));
                js("window.onImport && onImport('ok')");
            });
        }, "import-kopie").start();
    }

    // ------------------------------------------------------------------ přehrávání

    private void stopPlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
            }
            player = null;
            playId = null;
        }
    }

    private void play(String id) {
        if (id.equals(playId) && player != null) {
            player.start();
            return;
        }
        stopPlayer();
        JSONObject it = Store.get(this, id);
        if (it == null) return;
        try {
            MediaPlayer p = new MediaPlayer();
            if (Store.hasFile(it)) p.setDataSource(Store.audio(this, it).getAbsolutePath());
            else p.setDataSource(this, Uri.parse(it.optString("src")));
            p.prepare();
            p.setOnCompletionListener(mp -> js("window.onPlayEnd && onPlayEnd()"));
            p.start();
            player = p;
            playId = id;
        } catch (IOException | RuntimeException e) {
            stopPlayer();
            Toast.makeText(this, R.string.play_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private JSONObject playerState() {
        JSONObject o = new JSONObject();
        MediaPlayer p = player;
        if (p != null) {
            try {
                Store.put(o, "id", playId);
                Store.put(o, "pos", p.getCurrentPosition());
                Store.put(o, "dur", p.getDuration());
                Store.put(o, "playing", p.isPlaying());
            } catch (RuntimeException ignored) {
            }
        }
        return o;
    }

    // ------------------------------------------------------------------ sdílení

    private void shareAudio(String id) {
        JSONObject it = Store.get(this, id);
        if (it == null) return;
        boolean own = Store.hasFile(it);
        Uri u = own ? ShareProvider.uri(it.optString("file")) : Uri.parse(it.optString("src"));
        String type = own ? "audio/wav" : getContentResolver().getType(u);
        Intent i = new Intent(Intent.ACTION_SEND).setType(type != null ? type : "audio/*")
                .putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_SUBJECT, it.optString("title"))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(it.optString("title"), u));
        try {
            startActivity(Intent.createChooser(i, getString(R.string.share_audio)));
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.share_failed, Toast.LENGTH_LONG).show();
        }
    }

    private void shareText(String id) {
        JSONObject it = Store.get(this, id);
        if (it == null) return;
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, it.optString("title"))
                .putExtra(Intent.EXTRA_TEXT, it.optString("text"));
        startActivity(Intent.createChooser(i, getString(R.string.share_text)));
    }

    private void openSettings(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    // ------------------------------------------------------------------ most pro JavaScript

    private class Bridge {
        @JavascriptInterface
        public String state() {
            JSONObject o = new JSONObject();
            Store.put(o, "recording", DictaService.recording);
            Store.put(o, "paused", DictaService.paused);
            Store.put(o, "mode", DictaService.mode);
            Store.put(o, "recId", DictaService.recId);
            Store.put(o, "elapsed", DictaService.elapsedMs());
            Store.put(o, "level", DictaService.level);
            Store.put(o, "muted", DictaService.micMuted);
            Store.put(o, "busyId", DictaService.busyId);
            Store.put(o, "progress", DictaService.progress);
            Store.put(o, "imports", DictaService.imports.get());
            Store.put(o, "inCall", DictaService.inCall(MainActivity.this));
            Store.put(o, "rev", Store.rev);
            Store.put(o, "player", playerState());
            return o.toString();
        }

        @JavascriptInterface
        public String list() {
            return Store.json(MainActivity.this);
        }

        @JavascriptInterface
        public void start(String mode) {
            main.post(() -> {
                if (!granted(Manifest.permission.RECORD_AUDIO) || (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)
                        && !Store.prefs(MainActivity.this).getBoolean("notifAsked", false))) {
                    Store.prefs(MainActivity.this).edit().putBoolean("notifAsked", true).apply();
                    startAfterMic = mode;
                    askMic();
                    return;
                }
                startRec(mode);
            });
        }

        @JavascriptInterface
        public void stop() {
            DictaService.command(MainActivity.this, DictaService.intent(MainActivity.this, DictaService.A_STOP));
        }

        @JavascriptInterface
        public void pause() {
            DictaService.command(MainActivity.this, DictaService.intent(MainActivity.this, DictaService.A_PAUSE));
        }

        @JavascriptInterface
        public void resume() {
            DictaService.command(MainActivity.this, DictaService.intent(MainActivity.this, DictaService.A_RESUME));
        }

        @JavascriptInterface
        public void transcribe(String id) {
            DictaService.command(MainActivity.this, DictaService.intent(MainActivity.this, DictaService.A_TRANSCRIBE).putExtra(DictaService.EX_ID, id));
        }

        @JavascriptInterface
        public void cancelTranscribe() {
            DictaService.command(MainActivity.this, DictaService.intent(MainActivity.this, DictaService.A_CANCEL));
        }

        @JavascriptInterface
        public void rename(String id, String title) {
            String t = title == null ? "" : title.trim();
            if (t.isEmpty()) return;
            Store.update(MainActivity.this, id, it -> Store.put(it, "title", t.length() > 120 ? t.substring(0, 120) : t));
            DictaWidget.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public void setText(String id, String text) {
            Store.update(MainActivity.this, id, it -> Store.put(it, "text", text == null ? "" : text));
            DictaWidget.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public void remove(String id) {
            main.post(() -> {
                if (id.equals(DictaService.recId) || id.equals(DictaService.busyId)) return;
                if (id.equals(playId)) stopPlayer();
                Store.remove(MainActivity.this, id);
                DictaWidget.updateAll(MainActivity.this);
            });
        }

        @JavascriptInterface
        public void shareAudio(String id) {
            main.post(() -> MainActivity.this.shareAudio(id));
        }

        @JavascriptInterface
        public void shareText(String id) {
            main.post(() -> MainActivity.this.shareText(id));
        }

        @JavascriptInterface
        public void copyText(String text) {
            main.post(() -> {
                ClipboardManager cm = getSystemService(ClipboardManager.class);
                cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text));
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(MainActivity.this, R.string.copied, Toast.LENGTH_SHORT).show();
            });
        }

        @JavascriptInterface
        public void play(String id) {
            main.post(() -> MainActivity.this.play(id));
        }

        @JavascriptInterface
        public void pausePlay() {
            main.post(() -> {
                if (player != null && player.isPlaying()) player.pause();
            });
        }

        @JavascriptInterface
        public void stopPlay() {
            main.post(MainActivity.this::stopPlayer);
        }

        @JavascriptInterface
        public void seek(int ms) {
            main.post(() -> {
                if (player != null) player.seekTo(ms);
            });
        }

        @JavascriptInterface
        public String settings() {
            return Store.settings(MainActivity.this).toString();
        }

        @JavascriptInterface
        public void setSetting(String key, String value) {
            Store.setSetting(MainActivity.this, key, value);
        }

        @JavascriptInterface
        public String perms() {
            JSONObject o = new JSONObject();
            Store.put(o, "mic", granted(Manifest.permission.RECORD_AUDIO));
            Store.put(o, "notif", Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS));
            Store.put(o, "phone", granted(Manifest.permission.READ_PHONE_STATE));
            Store.put(o, "a11yAvail", BuildConfig.CALL_A11Y);
            Store.put(o, "a11y", BuildConfig.CALL_A11Y && CallService.enabled(MainActivity.this));
            Store.put(o, "a11yRunning", CallService.instance != null);
            Store.put(o, "sdk", Build.VERSION.SDK_INT);
            Store.put(o, "recognizer", SpeechRecognizer.isRecognitionAvailable(MainActivity.this));
            Store.put(o, "onDevice", Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(MainActivity.this));
            Store.put(o, "service", Transcriber.servicePackage(MainActivity.this));
            StringBuilder others = new StringBuilder();
            for (android.content.ComponentName cn : Transcriber.otherServices(MainActivity.this)) {
                if (others.length() > 0) others.append(", ");
                others.append(cn.getPackageName());
            }
            Store.put(o, "others", others.toString());
            Store.put(o, "device", Build.MANUFACTURER + " " + Build.MODEL);
            return o.toString();
        }

        @JavascriptInterface
        public void askMic() {
            main.post(MainActivity.this::askMic);
        }

        @JavascriptInterface
        public void askNotif() {
            main.post(() -> {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            });
        }

        @JavascriptInterface
        public void askPhone() {
            main.post(() -> requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, REQ_PHONE));
        }

        @JavascriptInterface
        public void openA11y() {
            main.post(() -> {
                Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                if (Build.VERSION.SDK_INT >= 33) {
                    i = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                            .putExtra(Intent.EXTRA_COMPONENT_NAME, new android.content.ComponentName(MainActivity.this, CallService.class).flattenToString());
                    if (i.resolveActivity(getPackageManager()) == null) i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                }
                openSettings(i);
            });
        }

        @JavascriptInterface
        public void openAppInfo() {
            main.post(() -> openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))));
        }

        @JavascriptInterface
        public void checkModel() {
            main.post(() -> Transcriber.checkModel(MainActivity.this, Store.lang(MainActivity.this),
                    json -> js("window.onModel && onModel(" + json + ")")));
        }

        @JavascriptInterface
        public boolean downloadModel() {
            main.post(() -> Transcriber.downloadModel(MainActivity.this, Store.lang(MainActivity.this)));
            return Build.VERSION.SDK_INT >= 33;
        }

        @JavascriptInterface
        public void importFile() {
            main.post(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/ogg", "video/*"});
                try {
                    startActivityForResult(i, REQ_PICK);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, R.string.no_picker, Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public String callImport() {
            JSONObject o = CallImport.info(MainActivity.this);
            Store.put(o, "tile", Store.prefs(MainActivity.this).getBoolean("tileAdded", false));
            return o.toString();
        }

        @JavascriptInterface
        public void setCallImport(boolean on) {
            main.post(() -> {
                if (on && CallImport.supported() && !CallImport.hasPerm(MainActivity.this)) {
                    Store.prefs(MainActivity.this).edit().putBoolean(CallImport.KEY, true).apply();
                    requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO}, REQ_MEDIA);
                    return;
                }
                CallImport.enable(MainActivity.this, on);
                js("window.onPerms && onPerms()");
            });
        }

        @JavascriptInterface
        public void transcribeLastCall() {
            new Thread(() -> {
                String r = CallImport.latest(getApplicationContext());
                js("window.onLastCall && onLastCall(" + JSONObject.quote(r) + ")");
            }, "hovory-posledni").start();
        }

        @SuppressLint("BatteryLife") // jen na výslovné klepnutí v nastavení, kvůli přepisu hovorů na pozadí
        @JavascriptInterface
        public void openBattery() {
            main.post(() -> openSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", getPackageName(), null))));
        }

        @JavascriptInterface
        public boolean addTile() {
            if (Build.VERSION.SDK_INT < 33) return false;
            main.post(() -> {
                StatusBarManager sbm = getSystemService(StatusBarManager.class);
                sbm.requestAddTileService(new android.content.ComponentName(MainActivity.this, RecTile.class), getString(R.string.tile_label),
                        Icon.createWithResource(MainActivity.this, R.drawable.ic_stat_mic), getMainExecutor(),
                        r -> js("window.onTileAdded && onTileAdded(" + r + ")"));
            });
            return true;
        }

        @JavascriptInterface
        public String version() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (PackageManager.NameNotFoundException e) {
                return "";
            }
        }
    }
}
