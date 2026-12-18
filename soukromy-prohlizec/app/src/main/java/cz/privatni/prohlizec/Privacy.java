package cz.privatni.prohlizec;

import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewDatabase;

import java.io.File;

/** Mazání všeho, co by si WebView mohl pamatovat mezi relacemi. */
final class Privacy {

    private static boolean diskWiped;

    private Privacy() {
    }

    /**
     * Smaže data WebView přímo z disku: cookies, localStorage, IndexedDB, service workery,
     * HTTP cache. Musí proběhnout dřív, než se v procesu vytvoří první WebView,
     * proto jen jednou za běh procesu. Pojistka pro případ, že aplikaci zabil systém
     * nebo uživatel a úklid při ukončení se nestihl.
     */
    static synchronized void wipeDiskOnce(Context ctx) {
        if (diskWiped) return;
        diskWiped = true;
        File dataDir = new File(ctx.getApplicationInfo().dataDir);
        File[] files = dataDir.listFiles();
        if (files != null) {
            for (File f : files) {
                String n = f.getName();
                if (n.startsWith("app_webview") || n.startsWith("app_textures")
                        || n.equals("app_geolocation") || n.equals("app_appcache")
                        || n.equals("app_databases")) {
                    deleteRecursive(f);
                }
            }
        }
        File[] cache = ctx.getCacheDir().listFiles();
        if (cache != null) {
            for (File f : cache) deleteRecursive(f);
        }
    }

    /** Vymaže data za běhu přes API WebView (historie, cache, cookies, úložiště). */
    static void wipeRuntime(Context ctx, WebView web) {
        if (web != null) {
            web.stopLoading();
            web.clearHistory();
            web.clearCache(true);
            web.clearFormData();
            web.clearMatches();
            web.clearSslPreferences();
        }
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(null);
        cm.removeSessionCookies(null);
        cm.flush();
        WebStorage.getInstance().deleteAllData();
        GeolocationPermissions.getInstance().clearAll();
        WebViewDatabase db = WebViewDatabase.getInstance(ctx);
        db.clearHttpAuthUsernamePassword();
        //noinspection deprecation
        db.clearFormData();
        WebView.clearClientCertPreferences(null);
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory() && !isSymlink(f)) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Odkaz mimo složku aplikace se jen odpojí, jeho cíl se nemaže. */
    private static boolean isSymlink(File f) {
        try {
            File parent = f.getParentFile();
            File canonParent = parent == null ? null : parent.getCanonicalFile();
            File local = canonParent == null ? f : new File(canonParent, f.getName());
            return !local.getCanonicalFile().equals(local.getAbsoluteFile());
        } catch (java.io.IOException e) {
            return true;
        }
    }
}
