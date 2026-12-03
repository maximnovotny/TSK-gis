package cz.tskgis.rtkfoto.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.Diag;
import cz.tskgis.rtkfoto.core.PositionSample;
import cz.tskgis.rtkfoto.core.Prefs;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.ntrip.NtripTest;

public class DiagnosticsActivity extends AppCompatActivity {

    private Rtk rtk;
    private TextView status, log;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean testing = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diagnostics);
        rtk = Rtk.get(this);
        status = findViewById(R.id.status);
        log = findViewById(R.id.log);

        findViewById(R.id.btn_usb).setOnClickListener(v -> {
            Diag.log("Ruční pokus o připojení SparkFunu…");
            rtk.connectUsb();
            Toast.makeText(this, "Hledám SparkFun na USB…", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btn_ntrip).setOnClickListener(v -> testNtrip());
        findViewById(R.id.btn_sky).setOnClickListener(v ->
                startActivity(new Intent(this, SkyActivity.class)));
        findViewById(R.id.btn_clear).setOnClickListener(v -> { Diag.reset(); refresh(); });
        findViewById(R.id.btn_share).setOnClickListener(v -> shareLog());
    }

    private void testNtrip() {
        if (testing) return;
        Prefs p = rtk.prefs();
        if (!p.isConfigured()) {
            Toast.makeText(this, "Nejdřív vyplňte RTK přihlášení v Nastavení.", Toast.LENGTH_LONG).show();
            return;
        }
        cz.tskgis.rtkfoto.core.GnssState st = rtk.state().getValue();
        if (st != null && st.ntripConnected) {
            Toast.makeText(this, "RTK už běží a korekce tečou — test teď nespouštějte, otevřel by druhé spojení a CZEPOS povoluje jen jedno.", Toast.LENGTH_LONG).show();
            return;
        }
        PositionSample s = rtk.snapshot();
        double lat = s != null ? s.lat : 50.0804; // Praha jako záloha
        double lon = s != null ? s.lon : 14.4301;
        testing = true;
        Toast.makeText(this, "Testuji NTRIP…", Toast.LENGTH_SHORT).show();
        NtripTest.run(p.host(), p.port(), p.user(), p.pass(), p.mountpoint(), lat, lon, (ok, msg) -> {
            testing = false;
            handler.post(() -> {
                refresh();
                Toast.makeText(this, (ok ? "NTRIP OK: " : "NTRIP chyba: ") + msg, Toast.LENGTH_LONG).show();
            });
        });
    }

    private void shareLog() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "GeoFoto RTK — diagnostika");
        send.putExtra(Intent.EXTRA_TEXT, statusText() + "\n----- LOG -----\n" + Diag.dump());
        startActivity(Intent.createChooser(send, "Sdílet diagnostiku"));
    }

    private String statusText() {
        Prefs p = rtk.prefs();
        StringBuilder sb = new StringBuilder();
        sb.append("SparkFun (USB): ").append(Diag.usbOpen ? "OTEVŘENO" : "neotevřeno").append('\n');
        sb.append("  zařízení: ").append(Diag.usbInfo).append('\n');
        sb.append("NMEA vět z přijímače: ").append(Diag.nmeaCount).append("   GGA: ").append(Diag.ggaCount).append('\n');
        sb.append("Družice: ").append(Diag.sats).append("   Kvalita fixu: ").append(qualityLabel(Diag.quality)).append('\n');
        sb.append("Anténa/RF: ").append(Diag.antInfo).append('\n');
        sb.append("RTK přihlášení: ").append(p.isConfigured() ? "vyplněno" : "CHYBÍ").append('\n');
        sb.append("  server: ").append(p.host()).append(':').append(p.port()).append('\n');
        sb.append("  mountpoint: ").append(p.mountpoint().isEmpty() ? "—" : p.mountpoint()).append('\n');
        sb.append("NTRIP stav: ").append(Diag.ntripState);
        if (Diag.reconnects > 0) sb.append("   (reconnectů: ").append(Diag.reconnects).append(')');
        sb.append('\n');
        sb.append("Korekce (RTCM) přijato: ").append(Diag.rtcmBytes).append(" B");
        if (Diag.lastRtcmMs > 0) {
            long age = (System.currentTimeMillis() - Diag.lastRtcmMs) / 1000;
            sb.append("   (poslední před ").append(age).append(" s)");
        }
        sb.append('\n');
        if (Diag.lastError != null && !Diag.lastError.isEmpty())
            sb.append("Poslední chyba: ").append(Diag.lastError);
        return sb.toString();
    }

    private static String qualityLabel(int q) {
        switch (q) {
            case 0: return "žádný (0) – přijímač nevidí dost družic";
            case 1: return "běžná GPS (1)";
            case 2: return "DGPS (2)";
            case 4: return "RTK PŘESNÉ (4)";
            case 5: return "RTK float (5)";
            case -1: return "zatím nic z přijímače";
            default: return String.valueOf(q);
        }
    }

    private void refresh() {
        if (status != null) status.setText(statusText());
        if (log != null) log.setText(Diag.dump());
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 600); }
    };

    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }
}
