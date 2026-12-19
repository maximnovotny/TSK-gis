package cz.frezovani.sklony;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Protokol úseku s mapou přímo v telefonu (stejný jako HTML export). */
public final class MapActivity extends ThemedActivity {
    private WebView web;

    @Override
    @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Db db = Db.get(this);
        Project p = db.project(getIntent().getLongExtra(MeasureActivity.EXTRA_PROJECT, -1));
        if (p == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_map);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.top), findViewById(R.id.web_holder), false);
        ((TextView) findViewById(R.id.title)).setText(p.name);
        findViewById(R.id.back).setOnClickListener(v -> finish());

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); // mapa Leaflet a popisky grafu
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                // Leaflet z aplikace místo unpkg.com: mapa se otevře i bez přístupu k internetu.
                return LocalAssets.intercept(getApplicationContext(), request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Odkazy (autorská práva mapy) do prohlížeče, ne sem.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (android.content.ActivityNotFoundException ignored) {
                }
                return true;
            }
        });
        ((FrameLayout) findViewById(R.id.web_holder)).addView(web);
        String html = Export.html(p, db.points(p.id), ExportActions.version(this));
        web.loadDataWithBaseURL(LocalAssets.BASE, html, "text/html", "utf-8", null);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
