package cz.frezovani.sklony;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Živá mapa na obrazovce měření: moje poloha a změřené body barevně podle sklonu s hodnotou.
 * Stránka je přibalená (assets/live.html + Leaflet), z internetu se berou jen dlaždice podkladu.
 */
final class LiveMap {
    interface Gone {
        void onMapGone();
    }

    static final String[] LAYERS = {"Letecký snímek", "Mapa OpenStreetMap"};

    final WebView web;
    private boolean ready;
    private String pointsJs = "pts([],1)";
    private String gpsJs;
    private String gpsSent;
    private int layer;

    @SuppressLint("SetJavaScriptEnabled")
    /** look: třída stránky – "day", "night", nebo "night crt" (zelený displej). */
    LiveMap(Context ctx, FrameLayout holder, int layer, String look, String version, Gone gone) throws IOException {
        Context app = ctx.getApplicationContext();
        this.layer = layer;
        String html = LocalAssets.text(app, "live.html").replace("__LAYER__", String.valueOf(layer))
                .replace("__NIGHT__", look);
        web = new WebView(ctx); // bez Android System WebView vyhodí výjimku, obrazovka měření pak běží bez mapy
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); // Leaflet
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);
        s.setGeolocationEnabled(false); // polohu posílá aplikace sama
        // Mapové servery chtějí, aby se aplikace představila.
        s.setUserAgentString(s.getUserAgentString() + " Sklony/" + version);
        web.setFocusable(false); // klávesy (hlasitost, BT spoušť) patří zápisu bodu, ne mapě
        web.setFocusableInTouchMode(false);
        web.setBackgroundColor(Ui.color(ctx, R.attr.c_map_bg));
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return LocalAssets.intercept(app, request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                try {
                    ctx.startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (android.content.ActivityNotFoundException ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (ready) return;
                ready = true;
                run(pointsJs);
                if (gpsJs != null) {
                    gpsSent = gpsJs;
                    run(gpsJs);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                ready = false;
                gone.onMapGone(); // bez tohohle by pád mapy shodil celou aplikaci
                return true;
            }
        });
        holder.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadDataWithBaseURL(LocalAssets.BASE, html, "text/html", "utf-8", null);
    }

    /** Body úseku (bez polohy se vynechají). */
    void setPoints(List<Point> pts) {
        StringBuilder b = new StringBuilder("pts([");
        double max = 1;
        boolean first = true;
        for (Point p : pts) {
            if (!p.hasPos()) continue;
            if (!first) b.append(',');
            first = false;
            max = Math.max(max, Math.abs(p.slope));
            String popup = "Bod č. " + p.seq + " · km " + Units.chainage(p.chainage) + "\n"
                    + Units.pct(p.slope) + " % · " + Units.direction(p.slope)
                    + (p.hasTarget() ? "\nOdchylka od cíle " + Units.signedPct(p.deviation()) + " %"
                    + (p.inTolerance() ? "" : " · MIMO TOLERANCI") : "")
                    + (p.note.isEmpty() ? "" : "\n" + p.note);
            b.append('[').append(coord(p.lat)).append(',').append(coord(p.lon)).append(',')
                    .append(Units.num(p.slope, 2, false)).append(',')
                    .append(Export.js(Export.html(popup).replace("\n", "<br>"))).append(',')
                    .append(Export.js(Units.pct(p.slope) + " %")).append(',')
                    .append(p.inTolerance() ? '0' : '1').append(']');
        }
        b.append("],").append(Units.num(max, 2, false)).append(')');
        pointsJs = b.toString();
        run(pointsJs);
    }

    void position(Location loc) {
        double brg = loc.hasBearing() && loc.hasSpeed() && loc.getSpeed() >= 0.6f ? loc.getBearing() : -1;
        gps(String.format(Locale.ROOT, "me(%.7f,%.7f,%.1f,%.0f)", loc.getLatitude(), loc.getLongitude(),
                loc.hasAccuracy() ? loc.getAccuracy() : 0f, brg));
    }

    /** Zpráva místo polohy (GPS vypnuté, hledá se signál…). */
    void gpsMessage(String text) {
        gps("gpsMsg(" + Export.js(text) + ")");
    }

    private void gps(String js) {
        gpsJs = js;
        if (!ready || js.equals(gpsSent)) return;
        gpsSent = js;
        run(js);
    }

    /** Vycentrovat na mě a zase sledovat polohu. */
    void center() {
        run("center()");
    }

    void setLayer(int i) {
        if (i == layer) return;
        layer = i;
        run("layer(" + i + ")");
    }

    void onResume() {
        web.onResume();
    }

    void onPause() {
        web.onPause();
    }

    void destroy() {
        ready = false;
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
    }

    private void run(String js) {
        if (ready) web.evaluateJavascript(js, null);
    }

    private static String coord(double v) {
        return String.format(Locale.ROOT, "%.7f", v);
    }
}
