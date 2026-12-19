package cz.hlukomer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Application;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowAppWidgetManager;
import org.robolectric.shadows.ShadowAudioRecord;
import org.robolectric.shadows.ShadowKeyguardManager;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/** Měření se simulovaným mikrofonem, widget, tlačítko ve widgetu, kalibrace a sdílení. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AppTest {
    private Application app;
    private ServiceController<MeterService> service;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        MeterService.current = null;
        MeterService.running = false;
        MeterService.error = null;
    }

    @After
    public void tearDown() {
        if (service != null && MeterService.running) service.destroy();
        ShadowAudioRecord.clearSource();
    }

    /** Sinus 1 kHz o dané RMS (16 bit); asi 10× rychleji než skutečný čas. */
    static ShadowAudioRecord.AudioRecordSource sine(double rms) {
        return new ShadowAudioRecord.AudioRecordSource() {
            long n;

            @Override
            public int readInShortArray(short[] a, int off, int size, boolean blocking) {
                for (int i = 0; i < size; i++) {
                    a[off + i] = (short) Math.round(rms * Math.sqrt(2) * Math.sin(2 * Math.PI * 1000 * (n++) / 48000.0));
                }
                pause();
                return size;
            }
        };
    }

    static ShadowAudioRecord.AudioRecordSource silence() {
        return new ShadowAudioRecord.AudioRecordSource() {
            @Override
            public int readInShortArray(short[] a, int off, int size, boolean blocking) {
                for (int i = 0; i < size; i++) a[off + i] = 0;
                pause();
                return size;
            }
        };
    }

    private static void pause() {
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void waitFor(BooleanSupplier ok, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (!ok.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(20);
            shadowOf(Looper.getMainLooper()).idle();
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("nedočkal jsem se", ok.getAsBoolean());
    }

    /** Spustí službu ze záměru, který aplikace odeslala, a počká na n sekund měření. */
    private void runService(int seconds) throws InterruptedException {
        Intent si = shadowOf(app).getNextStartedService();
        assertNotNull("služba se měla spustit", si);
        assertEquals(MeterService.class.getName(), si.getComponent().getClassName());
        service = Robolectric.buildService(MeterService.class, si).create().startCommand(0, 1);
        waitFor(() -> MeterService.current != null && MeterService.current.seconds() >= seconds, 20000);
    }

    private static String text(View root, int id) {
        return ((TextView) root.findViewById(id)).getText().toString();
    }

    private static TextView byText(View v, String text) {
        if (v instanceof TextView && text.equals(((TextView) v).getText().toString())) return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = byText(g.getChildAt(i), text);
                if (t != null) return t;
            }
        }
        return null;
    }

    @Test
    public void widgetStartsMeasuresAndStops() throws Exception {
        ShadowAudioRecord.setSource(sine(2500)); // 90 dB(A) podle výchozí citlivosti
        AppWidgetManager wm = AppWidgetManager.getInstance(app);
        ShadowAppWidgetManager sw = shadowOf(wm);
        int id = sw.createWidget(MeterWidget.class, R.layout.widget_meter);
        View w = sw.getViewFor(id);
        assertEquals("Klepněte na ● a měřte", text(w, R.id.w_stats));
        assertEquals("–", text(w, R.id.w_level));

        // ● ve widgetu → průhledná obrazovka → služba
        Robolectric.buildActivity(ToggleActivity.class).setup();
        runService(3);
        assertTrue(MeterService.running);
        assertEquals(90.0, MeterService.current.leq(), 0.2);
        MeterWidget.updateAll(app);
        w = sw.getViewFor(id);
        assertTrue(text(w, R.id.w_status), text(w, R.id.w_status).startsWith("● MĚŘÍ"));
        assertTrue(text(w, R.id.w_level), text(w, R.id.w_level).matches("(89,9|90,0|90,1)"));
        assertEquals("dB(A)", text(w, R.id.w_unit));
        assertEquals("ŠKODLIVÝ", text(w, R.id.w_cat));
        assertTrue(text(w, R.id.w_stats).startsWith("LAeq 90,"));
        assertEquals("Zastavit měření", w.findViewById(R.id.w_button).getContentDescription());

        // Malý widget: bez grafu, stejné údaje
        Bundle small = new Bundle();
        small.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 150);
        small.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 70);
        wm.updateAppWidgetOptions(id, small);
        MeterWidget.updateAll(app);
        w = sw.getViewFor(id);
        assertTrue(w.findViewById(R.id.w_graph) == null);
        assertTrue(text(w, R.id.w_level).startsWith("9") || text(w, R.id.w_level).startsWith("8"));
        // stav (● čas) je v souhrnu, štítek kategorie se do malého nevejde
        assertTrue(text(w, R.id.w_stats), text(w, R.id.w_stats).startsWith("● 0:")
                && text(w, R.id.w_stats).contains("LAeq 9"));
        assertEquals(View.GONE, w.findViewById(R.id.w_cat).getVisibility());
        assertEquals(View.GONE, w.findViewById(R.id.w_status).getVisibility());

        // ■ ve widgetu zastaví
        new MeterWidget().onReceive(app, new Intent(app, MeterWidget.class).setAction(MeterWidget.ACTION_STOP));
        Intent stopped = shadowOf(app).getNextStoppedService();
        assertEquals(MeterService.class.getName(), stopped.getComponent().getClassName());
        service.destroy();
        assertFalse(MeterService.running);
        Prefs.Result r = new Prefs(app).result();
        assertNotNull(r);
        assertEquals(90.0, r.leq, 0.2);
        assertTrue(r.history.length >= 3);
        Bundle big = new Bundle();
        big.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300);
        big.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160);
        wm.updateAppWidgetOptions(id, big);
        MeterWidget.updateAll(app);
        w = sw.getViewFor(id);
        assertTrue(text(w, R.id.w_status), text(w, R.id.w_status).startsWith("POSLEDNÍ LAeq"));
        assertEquals("90,0", text(w, R.id.w_level));
        assertEquals("Spustit měření", w.findViewById(R.id.w_button).getContentDescription());
    }

    @Test
    public void widgetButtonWithoutMicrophonePermissionOpensApp() {
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO);
        ToggleActivity t = Robolectric.buildActivity(ToggleActivity.class).setup().get();
        Intent next = shadowOf(t).getNextStartedActivity();
        assertEquals(MainActivity.class.getName(), next.getComponent().getClassName());
        assertTrue(next.getBooleanExtra(MainActivity.EXTRA_START, false));
        assertTrue(shadowOf(app).getNextStartedService() == null);
        assertTrue(t.isFinishing());
    }

    @Test
    public void appMeasuresCalibratesAndShares() throws Exception {
        ShadowAudioRecord.setSource(sine(2500 / Math.pow(10, 10 / 20.0))); // 80 dB
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        assertEquals("● Měřit", text(a.getWindow().getDecorView(), R.id.toggle));
        assertEquals("–", text(a.getWindow().getDecorView(), R.id.level));
        a.findViewById(R.id.toggle).performClick();
        runService(3);
        View root = a.getWindow().getDecorView();
        assertEquals("■ Zastavit", text(root, R.id.toggle));
        assertEquals("80,0", text(root, R.id.t_leq));
        assertEquals("SILNÝ HLUK", text(root, R.id.cat));
        assertTrue(text(root, R.id.status).startsWith("Měří · 0:0"));
        assertFalse("vážení se za běhu nemění", a.findViewById(R.id.opt_weight).isEnabled());

        // Kalibrace +1,0 a +1,0: platí hned i pro naměřené hodnoty
        a.findViewById(R.id.opt_cal).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        TextView plus = byText(d.getWindow().getDecorView(), "+1");
        assertNotNull(plus);
        plus.performClick();
        plus.performClick();
        assertEquals(2.0, new Prefs(app).calibration(), 1e-6);
        assertEquals(82.0, MeterService.current.leq(), 0.2);
        assertEquals("Kalibrace\n+2,0 dB", text(root, R.id.opt_cal));
        d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick(); // výchozí
        assertEquals(0.0, new Prefs(app).calibration(), 1e-6);
        d.dismiss();

        // Sdílet: CSV se souhrnem a hodnotami po sekundách
        Robolectric.setupContentProvider(ShareProvider.class, ShareProvider.AUTHORITY);
        a.findViewById(R.id.share).performClick();
        Intent chooser = shadowOf(a).getNextStartedActivity();
        Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals("text/csv", send.getType());
        assertTrue(send.getStringExtra(Intent.EXTRA_TEXT).contains("LAeq = 80,0 dB"));
        Uri uri = send.getParcelableExtra(Intent.EXTRA_STREAM);
        String csv;
        try (InputStream in = app.getContentResolver().openInputStream(uri)) {
            csv = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(csv, csv.contains("LAeq [dB];80,0\r\n"));
        assertTrue(csv.contains("Čas;LAeq,1s [dB];LAFmax,1s [dB]\r\n"));
        assertTrue(csv.split("\r\n").length >= 17);

        a.findViewById(R.id.toggle).performClick();
        assertNotNull(shadowOf(app).getNextStoppedService());
        service.destroy();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("● Měřit", text(root, R.id.toggle));
        assertTrue(text(root, R.id.caption).startsWith("Výsledek"));
        assertEquals("80,0", text(root, R.id.level));
        assertTrue(a.findViewById(R.id.opt_weight).isEnabled());
        a.findViewById(R.id.opt_weight).performClick();
        assertEquals(Weighting.Z, new Prefs(app).weighting());
        c.pause().stop().destroy();
    }

    @Test
    @Config(sdk = 36) // Android 16: Live Update (čip v liště)
    public void measurementShowsOnLockScreen() throws Exception {
        ShadowAudioRecord.setSource(sine(2500 / Math.pow(10, 10 / 20.0))); // 80 dB
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        assertFalse("bez měření zámek aplikaci zakryje", shadowOf(a).getShowWhenLocked());
        a.findViewById(R.id.toggle).performClick();
        runService(3);
        assertTrue("během měření je vidět i na zamčené obrazovce", shadowOf(a).getShowWhenLocked());

        // Oznámení: veřejné (hodnoty i na zámku), žádost o Live Update, kanál bez zvuku
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        waitFor(() -> { // oznámení se obnovuje po 2 s
            Notification x = shadowOf(nm).getNotification(1);
            return x != null && String.valueOf(x.extras.getCharSequence(Notification.EXTRA_TEXT)).startsWith("LAeq");
        }, 6000);
        Notification n = shadowOf(nm).getNotification(1);
        assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility);
        assertTrue(n.extras.getBoolean(MeterService.EXTRA_PROMOTED));
        assertTrue((n.flags & Notification.FLAG_ONGOING_EVENT) != 0);
        String title = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString();
        assertTrue(title, title.matches("(79,9|80,0|80,1) dB\\(A\\) · SILNÝ HLUK"));
        String body = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString();
        assertTrue(body, body.startsWith("LAeq 80,0 · max 80,"));
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER));
        assertTrue(n.getShortCriticalText(), n.getShortCriticalText().matches("80 dB"));
        assertEquals(MeterService.startedAt, n.when);
        NotificationChannel ch = nm.getNotificationChannel(MeterService.CHANNEL);
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ch.getImportance());
        assertEquals(null, ch.getSound());
        assertEquals(Notification.VISIBILITY_PUBLIC, ch.getLockscreenVisibility());

        // Sdílet na zamčeném telefonu: nejdřív odemknout, pak teprve výběr aplikace
        ShadowKeyguardManager km = shadowOf(app.getSystemService(KeyguardManager.class));
        km.setKeyguardLocked(true);
        Robolectric.setupContentProvider(ShareProvider.class, ShareProvider.AUTHORITY);
        a.findViewById(R.id.share).performClick();
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        km.setKeyguardLocked(false); // uživatel odemkl
        Intent chooser = shadowOf(a).getNextStartedActivity();
        assertNotNull(chooser);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());

        // ■: výsledek zůstane na zámku vidět, po zhasnutí displeje už aplikaci zámek zakryje
        a.findViewById(R.id.toggle).performClick();
        service.destroy();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(shadowOf(a).getShowWhenLocked());
        c.pause().stop();
        assertFalse(shadowOf(a).getShowWhenLocked());
        c.destroy();
    }

    @Test
    public void blockedMicrophoneIsReported() throws Exception {
        ShadowAudioRecord.setSource(silence());
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        a.findViewById(R.id.toggle).performClick();
        runService(2);
        View warn = a.findViewById(R.id.warn);
        assertEquals(View.VISIBLE, warn.getVisibility());
        assertTrue(((TextView) warn).getText().toString().startsWith("Mikrofon nedává žádný signál"));
        service.destroy();
        c.pause().stop().destroy();
    }
}
