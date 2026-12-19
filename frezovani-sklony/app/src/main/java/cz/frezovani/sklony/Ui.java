package cz.frezovani.sklony;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Společné drobnosti pro obrazovky. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Tmavý displej: Noc nebo CRT (oba jedou v nočním režimu Androidu). */
    static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Motiv CRT: světle zelená na tmavě zelené. */
    static boolean crt(Context c) {
        TypedValue v = new TypedValue();
        return c.getTheme().resolveAttribute(R.attr.crt, v, true) && v.data != 0;
    }

    /** Barva z motivu (atribut c_…): Slunce a Noc ji berou z values / values-night, CRT ji přepíše. */
    static int color(Context c, int attr) {
        TypedValue v = new TypedValue();
        if (!c.getTheme().resolveAttribute(attr, v, true)) {
            throw new IllegalStateException("Barva chybí v motivu: " + c.getResources().getResourceEntryName(attr));
        }
        if (v.type >= TypedValue.TYPE_FIRST_COLOR_INT && v.type <= TypedValue.TYPE_LAST_COLOR_INT) return v.data;
        return c.getColor(v.resourceId);
    }

    /**
     * Obsah až pod systémové lišty a odsazení řešené ručně (od Androidu 15 povinné).
     * Grafitový pruh top dostane odsazení o stavový řádek, bottom o navigační lištu a klávesnici
     * (pult s tlačítky se zvedne nad klávesnici). panelBottom: dole je grafitový pult (světlé ikony).
     */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a, View root, View top, View bottom, boolean panelBottom) {
        Window w = a.getWindow();
        boolean night = night(a);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                // Nahoře je vždy grafit: světlé ikony. Dole podle toho, co pod lištou je.
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                int light = night || panelBottom ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light, mask);
            }
            final int tl = top.getPaddingLeft(), tt = top.getPaddingTop(), tr = top.getPaddingRight(),
                    tb = top.getPaddingBottom();
            final int bl = bottom.getPaddingLeft(), bt = bottom.getPaddingTop(), br = bottom.getPaddingRight(),
                    bb = bottom.getPaddingBottom();
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left, 0, bars.right, 0);
                top.setPadding(tl, tt + bars.top, tr, tb);
                bottom.setPadding(bl, bt, br, bb + Math.max(bars.bottom, ime.bottom));
                return WindowInsets.CONSUMED;
            });
        }
    }

    /**
     * Barva sklonu jako na mapě: šedá kolem nuly, modrá klesá vlevo, červená klesá vpravo,
     * plná barva u největšího sklonu úseku (m). V noci jen tlumený podklad.
     */
    static int slopeColor(Context c, double s, double m) {
        int mid = color(c, R.attr.c_gauge_mid);
        if (night(c) || Double.isNaN(s)) return mid;
        double t = Math.max(-1, Math.min(1, s / Math.max(1, m)));
        return mix(mid, color(c, t < 0 ? R.attr.c_gauge_neg : R.attr.c_gauge_pos), Math.abs(t));
    }

    /** Čitelný text na barvě z slopeColor. */
    static int onSlopeColor(Context c, int bg) {
        if (night(c)) return color(c, R.attr.c_text);
        double l = (0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)) / 255;
        return l > 0.6 ? Color.BLACK : Color.WHITE;
    }

    static int mix(int a, int b, double t) {
        return Color.rgb((int) Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    static void longToast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ formuláře v dialozích

    static LinearLayout form(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 20);
        l.setPadding(p, dp(c, 8), p, 0);
        return l;
    }

    static TextView label(LinearLayout parent, String text) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(13);
        t.setPadding(0, dp(c, 12), 0, 0);
        parent.addView(t);
        return t;
    }

    static EditText field(LinearLayout parent, String label, String value, int inputType) {
        label(parent, label);
        EditText e = new EditText(parent.getContext());
        e.setSingleLine(inputType != InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if (inputType == InputType.TYPE_TEXT_FLAG_MULTI_LINE) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(2);
        } else {
            e.setInputType(inputType);
        }
        e.setText(value);
        parent.addView(e);
        return e;
    }

    /** Číselné pole se znaménkem a desetinnou čárkou. */
    static EditText numberField(LinearLayout parent, String label, String value) {
        EditText e = field(parent, label, value, InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        // Některé klávesnice v číselném režimu nemají čárku: povolit ji.
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,.-"));
        e.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c);
    }

    /** Text s malou ikonou na začátku (✓ / !) v barvě textu: barva není jediný signál. */
    static CharSequence withIcon(Context c, int icon, int color, float sizeDp, String text) {
        android.graphics.drawable.Drawable d = c.getDrawable(icon).mutate();
        d.setTint(color);
        int px = dp(c, sizeDp);
        d.setBounds(0, 0, px, px);
        android.text.SpannableString t = new android.text.SpannableString("\uFFFC" + text);
        t.setSpan(new IconSpan(d, dp(c, 4)), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return t;
    }
}
