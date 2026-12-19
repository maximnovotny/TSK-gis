package cz.pudorys;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mapa: všechny projekty (značky a půdorysy), nebo jeden projekt k umístění na budovu
 * (posun mapou pod půdorysem, natočení). Podklad letecký / OSM, navrch katastr ČÚZK.
 */
public final class MapActivity extends BaseActivity {
    static final String EXTRA_PROJECT = "project";

    private Store store;
    private Prefs prefs;
    private Project focus;
    private WebView web;
    private boolean ready, placing;
    private TextView bPlace, info;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        prefs = new Prefs(this);
        String pid = getIntent().getStringExtra(EXTRA_PROJECT);
        focus = pid == null ? null : store.load(pid);

        LinearLayout root = Ui.column(this);
        Ui.Bar bar = new Ui.Bar(this, focus == null ? "Mapa projektů" : focus.name, true);
        bar.sub(focus == null ? "Ťukněte na projekt" : focus.address.isEmpty() ? "Umístění na mapě" : focus.address);
        bar.action(R.drawable.ic_search, "Hledat adresu", v -> search(null));
        bar.action(R.drawable.ic_my_location, "Moje poloha", v -> myLocation());
        View lay = bar.action(R.drawable.ic_layers, "Vrstvy", null);
        lay.setOnClickListener(this::layers);
        root.addView(bar.view);

        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFFD9DDE1);
        try {
            web = new WebView(this);
        } catch (RuntimeException e) {
            web = null; // bez Android System WebView
        }
        if (web != null) {
            setupWeb();
            box.addView(web, new FrameLayout.LayoutParams(-1, -1));
        } else {
            TextView t = Ui.text(this, "Mapa potřebuje Android System WebView.", 16, getColor(R.color.ink2), false);
            t.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), 0);
            box.addView(t);
        }
        root.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));

        View bottom;
        if (focus != null) {
            LinearLayout col = Ui.column(this);
            col.setBackgroundColor(getColor(R.color.top));
            info = Ui.text(this, "", 14, 0xFFD5DAE0, false);
            info.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), 0);
            col.addView(info);
            LinearLayout deck = Ui.deckRow(this);
            TextView l = Ui.deck(this, "↺ 5°", false);
            l.setOnClickListener(v -> rotate(-5));
            l.setOnLongClickListener(v -> {
                rotate(-1);
                return true;
            });
            bPlace = Ui.deck(this, "Přesunout", true);
            bPlace.setOnClickListener(v -> togglePlacing());
            TextView r = Ui.deck(this, "↻ 5°", false);
            r.setOnClickListener(v -> rotate(5));
            r.setOnLongClickListener(v -> {
                rotate(1);
                return true;
            });
            deck.addView(l, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 0.8f));
            deck.addView(bPlace, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1.4f));
            deck.addView(r, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 0.8f));
            for (int i = 0; i < 3; i++) {
                ((LinearLayout.LayoutParams) deck.getChildAt(i).getLayoutParams()).setMargins(Ui.dp(this, 4), 0,
                        Ui.dp(this, 4), 0);
            }
            col.addView(deck);
            root.addView(col);
            bottom = col;
        } else {
            bottom = new View(this);
            root.addView(bottom, new LinearLayout.LayoutParams(-1, 0));
        }
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, bottom);
        if (focus != null) {
            placing = !focus.located();
            updateInfo();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); // Leaflet
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);
        s.setGeolocationEnabled(false);
        String v;
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            v = "1";
        }
        s.setUserAgentString(s.getUserAgentString() + " Pudorys/" + v);
        web.addJavascriptInterface(new Bridge(), "App");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return LocalAssets.intercept(getApplicationContext(), request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true; // odkazy v atribuci neotevírat ve mapě
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (ready) return;
                ready = true;
                sendData();
                if (placing) js("placing(true)");
                if (focus != null && !focus.located()) startPosition();
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                finish();
                return true;
            }
        });
        try {
            String html = LocalAssets.text(this, "map.html").replace("__LAYER__", String.valueOf(prefs.mapLayer()))
                    .replace("__KN__", String.valueOf(prefs.cadastre()));
            web.loadDataWithBaseURL(LocalAssets.BASE, html, "text/html", "utf-8", null);
        } catch (java.io.IOException e) {
            Ui.toast(this, "Mapu nelze načíst");
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("App");
            web.destroy();
        }
        super.onDestroy();
    }

    private void js(String code) {
        if (web != null && ready) web.evaluateJavascript(code, null);
    }

    /** Projekty a jejich půdorysy (první podlaží s místnostmi), souřadnice kolem středu půdorysu. */
    private void sendData() {
        try {
            JSONObject o = new JSONObject();
            JSONArray ps = new JSONArray();
            List<Project> all = focus != null ? java.util.Collections.singletonList(focus) : store.list();
            for (Project p : all) ps.put(projectJson(p));
            o.put("projects", ps);
            o.put("focus", focus == null ? JSONObject.NULL : focus.id);
            js("data(" + o + ")");
        } catch (JSONException e) {
            Ui.toast(this, "Chyba dat mapy");
        }
    }

    static JSONObject projectJson(Project p) throws JSONException {
        JSONObject j = new JSONObject();
        j.put("id", p.id);
        j.put("name", p.name);
        if (p.located()) {
            j.put("lat", p.lat);
            j.put("lon", p.lon);
        } else {
            j.put("lat", JSONObject.NULL);
        }
        j.put("bearing", p.bearing);
        JSONArray rooms = new JSONArray();
        Project.Floor f = null;
        for (Project.Floor fl : p.floors) {
            if (!fl.rooms.isEmpty()) {
                f = fl;
                break;
            }
        }
        if (f != null) {
            Map<String, Solver.Solution> sols = Floors.solve(f);
            double[] b = Floors.bounds(f.rooms, sols);
            double cx = b == null ? 0 : (b[0] + b[2]) / 2, cy = b == null ? 0 : (b[1] + b[3]) / 2;
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                double[][] w = Floors.world(r, sols.get(r.id));
                JSONArray pts = new JSONArray();
                for (int i = 0; i < w[0].length; i++) {
                    pts.put(new JSONArray().put(round(w[0][i] - cx + p.mapDx)).put(round(w[1][i] - cy + p.mapDy)));
                }
                Solver.Solution s = sols.get(r.id);
                rooms.put(new JSONObject().put("name", r.name).put("area", Fmt.m2(s.area)).put("pts", pts));
            }
        }
        j.put("rooms", rooms);
        return j;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    // ------------------------------------------------------------------ umístění projektu

    private void updateInfo() {
        if (info == null) return;
        if (placing) {
            info.setText("Posuňte a přibližte mapu, aby půdorys seděl na budově. Natočte ho šipkami (podržením po 1°).");
            bPlace.setText("Uložit polohu");
        } else {
            info.setText(focus.located() ? "Natočení " + Fmt.num(focus.bearing, 0) + "° od severu. PŘESUNOUT = umístit jinam."
                    : "Projekt ještě není na mapě.");
            bPlace.setText("Přesunout");
        }
    }

    private void togglePlacing() {
        if (!placing) {
            placing = true;
            if (focus.located()) js("go(" + focus.lat + "," + focus.lon + ")");
            js("placing(true)");
            updateInfo();
            return;
        }
        if (web == null || !ready) return;
        web.evaluateJavascript("getCenter()", v -> {
            try {
                JSONArray a = new JSONArray(v);
                focus.lat = a.getDouble(0);
                focus.lon = a.getDouble(1);
                store.save(focus);
                placing = false;
                js("placing(false)");
                sendData();
                updateInfo();
                Ui.toast(this, "Poloha uložena");
            } catch (JSONException e) {
                Ui.toast(this, "Polohu nelze uložit");
            }
        });
    }

    private void rotate(double deg) {
        if (focus == null) return;
        focus.bearing = ((focus.bearing + deg) % 360 + 360) % 360;
        js("rotate(" + deg + ")");
        if (!placing && focus.located()) store.save(focus);
        updateInfo();
    }

    /** Nový projekt na mapě: začít na adrese, jinak na poloze telefonu. */
    private void startPosition() {
        if (!focus.address.isEmpty()) search(focus.address);
        else myLocation();
    }

    // ------------------------------------------------------------------ hledání a poloha

    private void search(String query) {
        if (query == null) {
            LinearLayout f = Ui.form(this);
            EditText e = Ui.field(f, "Adresa nebo místo", focus != null ? focus.address : "");
            android.app.AlertDialog d = Ui.dialog(this).setTitle("Hledat na mapě").setView(f)
                    .setPositiveButton("Hledat", (x, w) -> search(e.getText().toString().trim()))
                    .setNegativeButton("Zrušit", null).create();
            Ui.showWithKeyboard(d, e);
            return;
        }
        if (query.isEmpty()) return;
        if (!Geocoder.isPresent()) {
            Ui.toast(this, "Hledání adres v telefonu není k dispozici");
            return;
        }
        Geocoder g = new Geocoder(this, new Locale("cs", "CZ"));
        new Thread(() -> {
            List<Address> res;
            try {
                @SuppressWarnings("deprecation")
                List<Address> r = g.getFromLocationName(query, 5);
                res = r;
            } catch (Exception e) {
                res = null;
            }
            List<Address> out = res;
            main.post(() -> {
                if (isFinishing()) return;
                if (out == null || out.isEmpty()) {
                    Ui.toast(this, "Adresa nenalezena (je telefon na internetu?)");
                    return;
                }
                if (out.size() == 1) {
                    js("go(" + out.get(0).getLatitude() + "," + out.get(0).getLongitude() + ",19)");
                    return;
                }
                String[] items = new String[out.size()];
                for (int i = 0; i < items.length; i++) items[i] = line(out.get(i));
                Ui.dialog(this).setTitle("Vyberte místo").setItems(items, (d, w) ->
                        js("go(" + out.get(w).getLatitude() + "," + out.get(w).getLongitude() + ",19)")).show();
            });
        }, "geocode").start();
    }

    private static String line(Address a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= a.getMaxAddressLineIndex(); i++) {
            if (b.length() > 0) b.append(", ");
            b.append(a.getAddressLine(i));
        }
        return b.length() > 0 ? b.toString() : a.getLatitude() + ", " + a.getLongitude();
    }

    private void myLocation() {
        withPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                this::locate, () -> Ui.toast(this, "Bez oprávnění k poloze najděte místo hledáním adresy"));
    }

    @SuppressLint("MissingPermission") // ověřeno ve withPermissions
    @SuppressWarnings("deprecation")
    private void locate() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return;
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
            }
        }
        if (best != null) show(best);
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        if (provider == null) {
            if (best == null) Ui.toast(this, "Zapněte polohu v telefonu");
            return;
        }
        Ui.toast(this, "Zjišťuji polohu…");
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, getMainExecutor(), l -> {
                    if (l != null) show(l);
                });
            } else {
                lm.requestSingleUpdate(provider, new LocationListener() {
                    @Override
                    public void onLocationChanged(Location l) {
                        show(l);
                    }

                    @Override
                    public void onStatusChanged(String p, int s, Bundle e) {
                    }

                    @Override
                    public void onProviderEnabled(String p) {
                    }

                    @Override
                    public void onProviderDisabled(String p) {
                    }
                }, Looper.getMainLooper());
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
        }
    }

    private void show(Location l) {
        if (isFinishing()) return;
        js("me(" + l.getLatitude() + "," + l.getLongitude() + "," + Math.max(3, l.getAccuracy()) + ")");
    }

    private void layers(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 0, 0, "Letecká mapa").setCheckable(true).setChecked(prefs.mapLayer() == 0);
        m.getMenu().add(0, 1, 0, "Základní mapa (OSM)").setCheckable(true).setChecked(prefs.mapLayer() == 1);
        m.getMenu().add(0, 2, 0, "Katastr nemovitostí (ČÚZK)").setCheckable(true).setChecked(prefs.cadastre());
        m.setOnMenuItemClickListener(it -> {
            if (it.getItemId() == 2) {
                prefs.setCadastre(!prefs.cadastre());
                js("cadastre(" + prefs.cadastre() + ")");
            } else {
                prefs.setMapLayer(it.getItemId());
                js("layer(" + it.getItemId() + ")");
            }
            return true;
        });
        m.show();
    }

    /** Volání ze stránky mapy. */
    private final class Bridge {
        @JavascriptInterface
        public void open(String id) {
            main.post(() -> {
                if (focus != null || id == null || store.load(id) == null) return;
                startActivity(new Intent(MapActivity.this, ProjectActivity.class)
                        .putExtra(ProjectActivity.EXTRA_PROJECT, id));
            });
        }
    }
}
