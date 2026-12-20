package cz.diktafon;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Chronometer;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Služba přístupnosti. Nečte obsah obrazovky; slouží k tomu, aby:
 * 1) Android dovolil aplikaci používat mikrofon i během hovoru (s viditelným překryvem),
 * 2) aplikace poznala začátek a konec hovoru (nabídka „Nahrát hovor“, automatické zastavení),
 * 3) během nahrávání hovoru byl na obrazovce malý ukazatel ● REC (klepnutí = stop).
 */
public class CallService extends AccessibilityService {

    @SuppressLint("StaticFieldLeak") // nastavuje se v onServiceConnected, maže v onDestroy
    static volatile CallService instance;
    static volatile boolean inCall;

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean phoneOffhook, modeCall;
    private TelephonyManager tm;
    private Object telCallback;
    private PhoneStateListener phoneListener;
    private AudioManager am;
    private AudioManager.OnModeChangedListener modeListener;
    private View pill;
    private WindowManager.LayoutParams pillLp;

    /** Je služba zapnutá v nastavení přístupnosti? */
    static boolean enabled(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (s == null) return false;
        ComponentName me = new ComponentName(c, CallService.class);
        for (String part : s.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (me.equals(cn)) return true;
        }
        return false;
    }

    /** Zobrazí nebo skryje ukazatel nahrávání hovoru. */
    static void overlay(boolean show) {
        CallService s = instance;
        if (s != null) s.main.post(() -> s.setPill(show));
    }

    /** Po udělení oprávnění k telefonu znovu zaregistruje sledování hovorů. */
    static void refresh() {
        CallService s = instance;
        if (s != null) s.main.post(() -> {
            s.unregister();
            s.register();
        });
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        register();
        CallImport.schedule(this);
        if (DictaService.recording && "call".equals(DictaService.mode)) setPill(true);
        DictaWidget.updateAll(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Obsah obrazovky aplikace nečte.
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        unregister();
        setPill(false);
        instance = null;
        inCall = false;
        DictaWidget.updateAll(this);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ sledování hovorů

    private boolean phonePerm() {
        return checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("deprecation")
    private void register() {
        tm = getSystemService(TelephonyManager.class);
        am = getSystemService(AudioManager.class);
        if (Build.VERSION.SDK_INT >= 31) {
            // Režim zvuku pozná i hovory přes internet (WhatsApp, Messenger…) a nepotřebuje oprávnění.
            modeListener = mode -> onMode(mode);
            am.addOnModeChangedListener(getMainExecutor(), modeListener);
            onMode(am.getMode());
            if (tm != null && phonePerm()) {
                TelephonyCallback cb = new CallCb();
                try {
                    tm.registerTelephonyCallback(getMainExecutor(), cb);
                    telCallback = cb;
                } catch (SecurityException ignored) {
                }
            }
        } else if (tm != null) {
            phoneListener = new PhoneStateListener() {
                @Override
                public void onCallStateChanged(int state, String phoneNumber) {
                    onPhone(state);
                }
            };
            try {
                tm.listen(phoneListener, PhoneStateListener.LISTEN_CALL_STATE);
            } catch (SecurityException ignored) {
                phoneListener = null;
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void unregister() {
        if (Build.VERSION.SDK_INT >= 31) {
            if (am != null && modeListener != null) am.removeOnModeChangedListener(modeListener);
            if (tm != null && telCallback != null) tm.unregisterTelephonyCallback((TelephonyCallback) telCallback);
        } else if (tm != null && phoneListener != null) {
            tm.listen(phoneListener, PhoneStateListener.LISTEN_NONE);
        }
        modeListener = null;
        telCallback = null;
        phoneListener = null;
    }

    @TargetApi(31)
    private final class CallCb extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        @Override
        public void onCallStateChanged(int state) {
            onPhone(state);
        }
    }

    private void onPhone(int state) {
        phoneOffhook = state == TelephonyManager.CALL_STATE_OFFHOOK;
        update();
    }

    private void onMode(int mode) {
        modeCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
        update();
    }

    private void update() {
        boolean was = inCall, now = phoneOffhook || modeCall;
        if (now == was) return;
        inCall = now;
        if (now) {
            if (!DictaService.recording && Store.flag(this, "callPrompt")) DictaService.callPrompt(this, true);
        } else {
            // Krátké přerušení (přepnutí sluchátka, druhý hovor) ignoruje: konec ověří za 2 s.
            main.postDelayed(() -> {
                if (inCall) return;
                DictaService.callPrompt(this, false);
                // Telefon právě uložil nahrávku hovoru: podívá se po ní hned (úloha by ji našla i sama).
                if (CallImport.enabled(this)) {
                    for (long delay : new long[]{4000, 15000}) {
                        main.postDelayed(() -> new Thread(() -> CallImport.scan(getApplicationContext(), false), "hovory-hledani").start(), delay);
                    }
                }
                if (DictaService.recording && "call".equals(DictaService.mode) && Store.flag(this, "callAutoStop")) {
                    DictaService.command(this, DictaService.intent(this, DictaService.A_STOP));
                }
            }, 2000);
        }
        DictaWidget.updateAll(this);
    }

    // ------------------------------------------------------------------ ukazatel ● REC

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setPill(boolean show) {
        WindowManager wm = getSystemService(WindowManager.class);
        if (!show) {
            if (pill != null) {
                try {
                    wm.removeView(pill);
                } catch (RuntimeException ignored) {
                }
                pill = null;
            }
            return;
        }
        if (pill != null) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(12), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEE171B22);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0x66FF5964);
        box.setBackground(bg);
        box.setContentDescription(getString(R.string.pill_desc));

        View dot = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0xFFFF5964);
        dot.setBackground(d);
        box.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        TextView rec = new TextView(this);
        rec.setText(R.string.pill_rec);
        rec.setTextColor(Color.WHITE);
        rec.setTextSize(13);
        rec.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(8);
        box.addView(rec, lp);

        Chronometer ch = new Chronometer(this);
        ch.setTextColor(0xFFE8ECF2);
        ch.setTextSize(13);
        ch.setBase(SystemClock.elapsedRealtime() - DictaService.elapsedMs());
        ch.start();
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-2, -2);
        lp2.leftMargin = dp(8);
        box.addView(ch, lp2);

        pillLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        pillLp.gravity = Gravity.TOP | Gravity.END;
        pillLp.x = dp(12);
        pillLp.y = dp(96);

        // Tažením se ukazatel přesune, klepnutím se nahrávání zastaví.
        final float[] start = new float[4];
        final boolean[] moved = {false};
        box.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawX();
                    start[1] = e.getRawY();
                    start[2] = pillLp.x;
                    start[3] = pillLp.y;
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
                    if (Math.abs(dx) + Math.abs(dy) > dp(8)) moved[0] = true;
                    if (moved[0]) {
                        pillLp.x = Math.max(0, Math.round(start[2] - dx));
                        pillLp.y = Math.max(0, Math.round(start[3] + dy));
                        try {
                            wm.updateViewLayout(v, pillLp);
                        } catch (RuntimeException ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) v.performClick();
                    return true;
                default:
                    return false;
            }
        });
        box.setOnClickListener(v -> DictaService.command(this, DictaService.intent(this, DictaService.A_STOP)));
        try {
            wm.addView(box, pillLp);
            pill = box;
        } catch (RuntimeException ignored) {
            pill = null;
        }
    }
}
