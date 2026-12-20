package cz.diktafon;

import android.Manifest;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.ArrayMap;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Map;

/** Widget na plochu: velké tlačítko nahrávání, stav, stopky a poslední přepis. */
public class DictaWidget extends AppWidgetProvider {

    static final String A_ASK_MIC = "cz.diktafon.ASK_MIC";
    static final String EX_OPEN = "open";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, views(c, m, id));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle newOptions) {
        m.updateAppWidget(id, views(c, m, id));
    }

    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            if (m == null) return;
            int[] ids = m.getAppWidgetIds(new ComponentName(c, DictaWidget.class));
            for (int id : ids) m.updateAppWidget(id, views(c, m, id));
        } catch (RuntimeException ignored) {
            // launcher nedostupný
        }
    }

    private static RemoteViews views(Context c, AppWidgetManager m, int id) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new ArrayMap<>();
            map.put(new SizeF(110f, 40f), build(c, false));
            map.put(new SizeF(150f, 110f), build(c, true));
            return new RemoteViews(map);
        }
        Bundle o = m.getAppWidgetOptions(id);
        int h = o != null ? o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) : 0;
        return build(c, h >= 110);
    }

    static String duration(long ms) {
        long s = ms / 1000;
        if (s >= 3600) return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private static RemoteViews build(Context c, boolean tall) {
        RemoteViews v = new RemoteViews(c.getPackageName(), tall ? R.layout.widget : R.layout.widget_small);
        boolean rec = DictaService.recording, paused = DictaService.paused;
        boolean mic = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        JSONObject last = Store.latest(c);

        // hlavní tlačítko
        PendingIntent main = mic
                ? DictaService.servicePi(c, 1, DictaService.intent(c, DictaService.A_TOGGLE))
                : PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class).setAction(A_ASK_MIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.btn, main);
        v.setImageViewResource(R.id.btn, rec ? R.drawable.ic_stop : R.drawable.ic_mic);
        v.setContentDescription(R.id.btn, c.getString(rec ? R.string.stop : R.string.record));

        // celé tělo otevírá aplikaci
        v.setOnClickPendingIntent(R.id.body, DictaService.openAppPi(c));

        String status, sub = null;
        if (rec) {
            boolean call = "call".equals(DictaService.mode);
            status = c.getString(paused ? R.string.st_paused : DictaService.micMuted ? R.string.st_muted : call ? R.string.st_rec_call : R.string.st_rec);
            v.setViewVisibility(R.id.chrono, View.VISIBLE);
            v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() - DictaService.elapsedMs(), null, !paused && !DictaService.micMuted);
            v.setViewVisibility(R.id.sub, View.GONE);
            v.setViewVisibility(R.id.pause, View.VISIBLE);
            v.setImageViewResource(R.id.pause, paused ? R.drawable.ic_play : R.drawable.ic_pause);
            v.setContentDescription(R.id.pause, c.getString(paused ? R.string.resume : R.string.pause));
            v.setOnClickPendingIntent(R.id.pause, DictaService.servicePi(c, 3,
                    DictaService.intent(c, paused ? DictaService.A_RESUME : DictaService.A_PAUSE)));
        } else {
            v.setViewVisibility(R.id.chrono, View.GONE);
            v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.pause, View.GONE);
            if (DictaService.busyId != null) {
                status = c.getString(R.string.w_transcribing, Math.round(DictaService.progress * 100));
            } else if (DictaService.imports.get() > 0) {
                status = c.getString(R.string.st_converting);
            } else if (DictaService.inCall(c)) {
                status = c.getString(R.string.w_call);
            } else {
                status = c.getString(R.string.app_name);
            }
            if (!mic) sub = c.getString(R.string.w_need_mic);
            else if (last != null) sub = last.optString("title") + " · " + duration(last.optLong("durMs"));
            else sub = c.getString(R.string.w_empty_sub);
            v.setViewVisibility(R.id.sub, View.VISIBLE);
            v.setTextViewText(R.id.sub, sub);
        }
        v.setTextViewText(R.id.status, status);

        if (tall) {
            v.setTextViewText(R.id.snippet, snippet(c, last));
            v.setOnClickPendingIntent(R.id.snippet, DictaService.openAppPi(c));
        }
        return v;
    }

    private static String snippet(Context c, JSONObject it) {
        if (it == null) return c.getString(R.string.w_empty);
        String text = it.optString("text");
        if (!text.isEmpty()) return text;
        switch (it.optString("status")) {
            case "recording":
                return c.getString(R.string.w_snip_rec);
            case "queued":
            case "running":
                return c.getString(R.string.w_snip_running);
            case "converting":
                return c.getString(R.string.st_converting);
            case "error":
                return c.getString(R.string.w_snip_error, it.optString("err"));
            default:
                return c.getString(R.string.w_snip_none);
        }
    }
}
