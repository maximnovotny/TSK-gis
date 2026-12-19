package cz.pudorys;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Společné drobnosti obrazovek: rozměry, lišty, tlačítka, formuláře, pípnutí. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    static void longToast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, R.style.DialogTheme);
    }

    /**
     * Obsah až pod systémové lišty (od Androidu 15 povinné): grafitová horní lišta dostane
     * odsazení o stavový řádek, spodní pult o navigační lištu a klávesnici.
     */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a, View root, View top, View bottom) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT < 30) return;
        w.setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT < 35) {
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        WindowInsetsController c = w.getInsetsController();
        if (c != null) {
            c.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
        final int tt = top == null ? 0 : top.getPaddingTop();
        final int bb = bottom == null ? 0 : bottom.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(bars.left, 0, bars.right, 0);
            if (top != null) top.setPadding(top.getPaddingLeft(), tt + bars.top, top.getPaddingRight(),
                    top.getPaddingBottom());
            if (bottom != null) bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(),
                    bottom.getPaddingRight(), bb + Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });
    }

    // ------------------------------------------------------------------ stavební kameny

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBaselineAligned(false);
        return l;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        return t;
    }

    static TextView caps(Context c, String s) {
        TextView t = new TextView(c, null, 0, R.style.Caps);
        t.setText(s);
        return t;
    }

    /** Horní grafitová lišta: zpět, nadpis s podnadpisem a místo pro akce vpravo. */
    static final class Bar {
        final LinearLayout view;
        final TextView title, subtitle;
        final LinearLayout actions;

        Bar(Activity a, String titleText, boolean back) {
            view = row(a);
            view.setBackgroundColor(a.getColor(R.color.top));
            int p = dp(a, 6);
            view.setPadding(back ? p : dp(a, 16), p, p, p);
            view.setMinimumHeight(dp(a, 60));
            if (back) {
                ImageButton b = icon(a, R.drawable.ic_back, "Zpět", Color.WHITE);
                b.setOnClickListener(v -> a.finish());
                view.addView(b);
            }
            LinearLayout texts = column(a);
            texts.setPadding(back ? dp(a, 4) : 0, 0, dp(a, 4), 0);
            title = text(a, titleText, 20, Color.WHITE, true);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle = text(a, "", 13, 0xFFAAB3BE, false);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle.setVisibility(View.GONE);
            texts.addView(title);
            texts.addView(subtitle);
            view.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            actions = row(a);
            view.addView(actions);
        }

        void sub(String s) {
            subtitle.setText(s);
            subtitle.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
        }

        ImageButton action(int icon, String desc, View.OnClickListener l) {
            ImageButton b = icon(view.getContext(), icon, desc, Color.WHITE);
            b.setOnClickListener(l);
            actions.addView(b);
            return b;
        }
    }

    static ImageButton icon(Context c, int icon, String desc, int tint) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(icon);
        b.setColorFilter(tint);
        b.setBackgroundResource(R.drawable.icon_btn);
        b.setContentDescription(desc);
        int s = dp(c, 48);
        b.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        b.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        return b;
    }

    /** Velké tlačítko spodního pultu. */
    static TextView deck(Context c, String s, boolean primary) {
        TextView t = new TextView(c, null, 0, primary ? R.style.DeckBtn_Primary : R.style.DeckBtn);
        t.setText(s);
        t.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, 64), 1);
        lp.setMargins(dp(c, 4), 0, dp(c, 4), 0);
        t.setLayoutParams(lp);
        return t;
    }

    /** Spodní pult: tmavý pruh s velkými tlačítky. */
    static LinearLayout deckRow(Context c) {
        LinearLayout d = row(c);
        d.setBackgroundColor(c.getColor(R.color.top));
        int p = dp(c, 8);
        d.setPadding(dp(c, 4), p, dp(c, 4), p);
        return d;
    }

    static TextView chip(Context c, String s) {
        TextView t = new TextView(c, null, 0, R.style.Chip);
        t.setText(s);
        t.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(c, 40));
        lp.setMargins(0, 0, dp(c, 8), 0);
        t.setLayoutParams(lp);
        return t;
    }

    /** Barevná tečka (stav DISTA, kvalita měření). */
    static GradientDrawable dot(int color, int size) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setSize(size, size);
        return g;
    }

    static GradientDrawable rounded(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    // ------------------------------------------------------------------ formuláře v dialozích

    static LinearLayout form(Context c) {
        LinearLayout l = column(c);
        int p = dp(c, 22);
        l.setPadding(p, dp(c, 8), p, 0);
        return l;
    }

    static TextView label(LinearLayout parent, String s) {
        Context c = parent.getContext();
        TextView t = text(c, s, 13, c.getColor(R.color.ink2), false);
        t.setPadding(0, dp(c, 12), 0, 0);
        parent.addView(t);
        return t;
    }

    static EditText field(LinearLayout parent, String label, String value) {
        if (label != null) label(parent, label);
        EditText e = new EditText(parent.getContext());
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setText(value);
        e.setSelectAllOnFocus(true);
        parent.addView(e);
        return e;
    }

    /** Délka v metrech: desetinná čárka i tečka, případně jednotka (cm, mm). */
    static EditText lengthField(LinearLayout parent, String label, double value) {
        EditText e = field(parent, label, Double.isNaN(value) ? "" : Fmt.num(value, 3));
        e.setKeyListener(DigitsKeyListener.getInstance("0123456789,. cmCM"));
        e.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setTextSize(24);
        e.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        e.setHint("0,000 m");
        return e;
    }

    /** Dialog s klávesnicí rovnou otevřenou. */
    static void showWithKeyboard(AlertDialog d, View focus) {
        d.setOnShowListener(x -> {
            focus.requestFocus();
            Window w = d.getWindow();
            if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        });
        d.show();
    }

    static void matchWidth(View v) {
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ------------------------------------------------------------------ odezva

    private static ToneGenerator tone;

    /** Krátké pípnutí a cvaknutí vibrací, když přijde míra (dá se vypnout). */
    @SuppressWarnings("deprecation")
    static void feedback(Context c, boolean ok) {
        if (!new Prefs(c).beep()) return;
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
            tone.startTone(ok ? ToneGenerator.TONE_PROP_BEEP : ToneGenerator.TONE_PROP_NACK, ok ? 90 : 200);
        } catch (RuntimeException ignored) {
            // Zvuk není podstatný.
        }
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ok ? 35 : 120,
                    VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(ok ? 35 : 120);
        } catch (RuntimeException ignored) {
        }
    }
}
