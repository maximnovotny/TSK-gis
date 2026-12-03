package cz.tskgis.rtkfoto.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.Locale;
import java.util.Map;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.gnss.SatInfo;
import cz.tskgis.rtkfoto.gnss.SkyState;
import cz.tskgis.rtkfoto.map.SkyView;

public class SkyActivity extends AppCompatActivity {

    private Rtk rtk;
    private SkyView sky;
    private TextView verdict, stats, legend;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sky);
        rtk = Rtk.get(this);
        sky = findViewById(R.id.sky);
        verdict = findViewById(R.id.verdict);
        stats = findViewById(R.id.stats);
        legend = findViewById(R.id.legend);
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 1000); }
    };

    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }

    private void refresh() {
        SkyState s = rtk.sky();
        sky.setData(s.sats);
        buildVerdict(s);
        legend.setText(buildLegend(s));
        stats.setText(buildStats(s));
    }

    private void buildVerdict(SkyState s) {
        int inView = s.inView(), used = s.usedCount, maxSnr = s.maxSnr();
        String msg; int colorRes;
        if (!rtk.isUsbConnected()) {
            msg = "SparkFun není připojený přes USB — připojte přijímač a anténu.";
            colorRes = R.color.acc_none;
        } else if (s.antStatus == 4) {
            msg = "⚠ Anténa NENÍ PŘIPOJENÁ (open).\nZkontrolujte konektor antény a kabel — přijímač nevidí žádnou anténu.";
            colorRes = R.color.acc_single;
        } else if (s.antStatus == 3) {
            msg = "⚠ ZKRAT na anténě/kabelu (short).\nOdpojte anténu a zkontrolujte kabel i konektor.";
            colorRes = R.color.acc_single;
        } else if (s.antPower == 0) {
            msg = "⚠ Napájení antény je VYPNUTÉ.\nAktivní anténa nedostává proud — zkontrolujte typ antény / port.";
            colorRes = R.color.acc_single;
        } else if (inView == 0) {
            if (s.antStatus == 2) {
                msg = "Anténa je OK, ale 0 družic.\nNejspíš nemá výhled na oblohu (uvnitř / pod překážkou). Jděte ven pod otevřené nebe.";
                colorRes = R.color.acc_float;
            } else {
                msg = "Zatím 0 družic.\nPočkejte (studený start může trvat minutu) nebo jděte pod otevřené nebe. Zkontrolujte připojení antény.";
                colorRes = R.color.acc_none;
            }
        } else if (maxSnr < 20) {
            msg = "Slabý signál (nejsilnější SNR " + maxSnr + ").\nAnténa vidí jen málo — lepší výhled na oblohu, dál od budov a stromů.";
            if (s.jamState >= 2) msg += "\nPozor: přijímač hlásí rušení.";
            colorRes = R.color.acc_float;
        } else if (s.jamState >= 2) {
            msg = "Signál je, ale přijímač hlásí RUŠENÍ (jamming), AGC " + s.agc + ".\nZdroj rušení poblíž? Zkuste jiné místo.";
            colorRes = R.color.acc_float;
        } else {
            msg = "✓ Vše v pořádku: " + inView + " družic v dohledu, " + used + " použito, nejsilnější SNR " + maxSnr + " dB-Hz.";
            colorRes = R.color.acc_fixed;
        }
        verdict.setText(msg);
        verdict.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, colorRes)));
    }

    private CharSequence buildLegend(SkyState s) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        Map<String, int[]> per = s.perConstellation();
        if (per.isEmpty()) return "—";
        boolean first = true;
        for (Map.Entry<String, int[]> e : per.entrySet()) {
            if (!first) sb.append("   ");
            first = false;
            int start = sb.length();
            sb.append("● ");
            sb.setSpan(new ForegroundColorSpan(SatInfo.colorFor(e.getKey())), start, start + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append(e.getKey()).append(" ").append(String.valueOf(e.getValue()[0]));
        }
        return sb;
    }

    private String buildStats(SkyState s) {
        StringBuilder sb = new StringBuilder();
        sb.append("Anténa: ").append(s.antStatusText())
          .append("    napájení: ").append(s.antPowerText()).append('\n');
        sb.append("Rušení: ").append(s.jamText());
        if (s.agc >= 0) sb.append("   AGC: ").append(s.agc);
        if (s.noise >= 0) sb.append("   šum: ").append(s.noise);
        sb.append('\n');
        sb.append("Družic v dohledu: ").append(s.inView())
          .append("    použito: ").append(s.usedCount).append('\n');
        sb.append("Se signálem ≥20: ").append(s.withSignal(20))
          .append("    nejsilnější: ").append(s.maxSnr()).append(" dB-Hz\n");
        sb.append("Fix (GSA): ").append(gsaFixText(s.gsaFix))
          .append("    PDOP: ").append(String.format(Locale.US, "%.1f", s.pdop)).append('\n');
        if (s.monRfMs == 0) sb.append("(stav antény zatím nedorazil z přijímače)");
        else sb.append("Stav antény: aktuální");
        return sb.toString();
    }

    private static String gsaFixText(int f) {
        switch (f) { case 3: return "3D"; case 2: return "2D"; default: return "žádný"; }
    }
}
