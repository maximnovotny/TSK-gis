package cz.hlukomer;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Widget na ploše: aktuální hladina, LAeq, maximum, průběh za poslední minutu a tlačítko
 * měřit / zastavit. Bez měření ukazuje poslední výsledek.
 */
public final class MeterWidget extends AppWidgetProvider {
    static final String ACTION_STOP = "cz.hlukomer.action.STOP";
    /** Pod touto šířkou [dp] se použije malé rozvržení bez grafu. */
    static final int SMALL_WIDTH = 200;
    static final int SMALL_HEIGHT = 100;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, m, id));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        m.updateAppWidget(id, build(c, m, id)); // jiná velikost: jiné rozvržení a graf
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        if (ACTION_STOP.equals(intent.getAction())) {
            MeterService.stop(c);
            return;
        }
        super.onReceive(c, intent);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(c, MeterWidget.class));
        for (int id : ids) m.updateAppWidget(id, build(c, m, id));
    }

    static RemoteViews build(Context c, AppWidgetManager m, int id) {
        Bundle o = m.getAppWidgetOptions(id);
        int wDp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int hDp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (wDp == 0) wDp = 250; // launcher velikost neposlal: výchozí 4 × 2
        if (hDp == 0) hDp = 120;
        boolean small = wDp < SMALL_WIDTH || hDp < SMALL_HEIGHT;
        RemoteViews v = new RemoteViews(c.getPackageName(), small ? R.layout.widget_small : R.layout.widget_meter);
        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 10,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), f));

        LevelMeter meter = MeterService.current;
        boolean running = MeterService.running && meter != null;
        float[] hist;
        double leq;
        if (running) {
            double lvl = meter.level();
            leq = meter.leq();
            v.setTextViewText(R.id.w_status, "● MĚŘÍ  " + Levels.duration(meter.elapsedMs()));
            v.setTextColor(R.id.w_status, 0xFFFF5A4E);
            level(v, lvl, Weighting.unit(meter.weighting), small);
            if (small) { // malý widget nemá řádek stavu: stav jde do souhrnu
                SpannableString s = new SpannableString("● " + Levels.duration(meter.elapsedMs()) + " · "
                        + (meter.silent() ? "bez signálu" : "LAeq " + Levels.fmt(leq)));
                s.setSpan(new ForegroundColorSpan(0xFFFF5A4E), 0, s.toString().indexOf(" · "), 0);
                v.setTextViewText(R.id.w_stats, s);
            } else {
                v.setTextViewText(R.id.w_stats, meter.silent() ? "Mikrofon nedává signál"
                        : "LAeq " + Levels.fmt(leq) + " · max " + Levels.fmt(meter.max())
                        + " · min " + Levels.fmt(meter.min()));
            }
            hist = meter.history(60);
            v.setImageViewResource(R.id.w_button, R.drawable.ic_stop);
            v.setContentDescription(R.id.w_button, "Zastavit měření");
            v.setOnClickPendingIntent(R.id.w_button, PendingIntent.getBroadcast(c, 11,
                    new Intent(c, MeterWidget.class).setAction(ACTION_STOP), f));
        } else {
            Prefs.Result r = new Prefs(c).result();
            if (r == null) {
                leq = Double.NaN;
                hist = new float[0];
                v.setTextViewText(R.id.w_status, "HLUKOMĚR");
                level(v, Double.NaN, "dB(A)", small);
                v.setTextViewText(R.id.w_stats, "Klepněte na ● a měřte");
            } else {
                leq = r.leq;
                hist = r.history;
                String when = new SimpleDateFormat("d. M. HH:mm", Locale.ROOT).format(new Date(r.end));
                v.setTextViewText(R.id.w_status, "POSLEDNÍ LAeq · " + Levels.duration(r.duration) + " · " + when);
                level(v, r.leq, Weighting.unit(r.weighting), small);
                v.setTextViewText(R.id.w_stats, small
                        ? "LAeq · " + Levels.duration(r.duration) + " · max " + Levels.fmt(r.max)
                        : "max " + Levels.fmt(r.max) + " · min " + Levels.fmt(r.min) + " · L90 " + Levels.fmt(r.l90));
            }
            v.setTextColor(R.id.w_status, 0xFFAEB5BE);
            v.setImageViewResource(R.id.w_button, R.drawable.ic_rec);
            v.setContentDescription(R.id.w_button, "Spustit měření");
            // Přes průhlednou obrazovku: Android pustí mikrofon jen aplikaci „v popředí“.
            v.setOnClickPendingIntent(R.id.w_button, PendingIntent.getActivity(c, 12,
                    new Intent(c, ToggleActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), f));
        }
        if (!small) {
            float d = c.getResources().getDisplayMetrics().density;
            int gw = Math.min(Math.round((wDp - 28) * d), 900), gh = Math.round(40 * d);
            v.setImageViewBitmap(R.id.w_graph, Graph.bitmap(d, gw, gh, hist, 60, leq));
            v.setViewVisibility(R.id.w_graph, View.VISIBLE);
        }
        return v;
    }

    private static void level(RemoteViews v, double db, String unit, boolean small) {
        v.setTextViewText(R.id.w_level, Levels.fmt(db));
        v.setTextColor(R.id.w_level, Double.isNaN(db) || Double.isInfinite(db) ? 0xFFFFFFFF : Levels.color(db));
        v.setTextViewText(R.id.w_unit, unit);
        int cat = Levels.category(db);
        boolean has = !Double.isNaN(db) && !Double.isInfinite(db);
        v.setTextViewText(R.id.w_cat, has ? Levels.LABELS[cat] : "");
        v.setViewVisibility(R.id.w_cat, has && !small ? View.VISIBLE : View.GONE); // v malém se nevejde
        v.setInt(R.id.w_cat, "setBackgroundResource", CHIPS[cat]);
        v.setTextColor(R.id.w_cat, cat == 4 ? 0xFFFFFFFF : 0xFF000000);
    }

    static final int[] CHIPS = {R.drawable.chip_0, R.drawable.chip_1, R.drawable.chip_2, R.drawable.chip_3,
            R.drawable.chip_4};
}
