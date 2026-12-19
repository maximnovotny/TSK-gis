package cz.frezovani.sklony;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;

/**
 * Obrazovka v režimu displeje podle nastavení: Slunce (bílá a černá), Noc (černá a tlumená
 * červená), CRT (světle zelená na tmavě zelené), nebo podle telefonu. Barvy jsou atributy motivu:
 * Slunce a Noc je berou z values a values-night, CRT na noční motiv položí styl Crt.
 */
abstract class ThemedActivity extends Activity {
    private int themeApplied = -1;

    /** Motiv, který platí: Slunce, Noc nebo CRT. „Podle telefonu“ ve tmavém režimu = naposledy zvolený tmavý. */
    static int effective(Context c) {
        Prefs p = new Prefs(c);
        int m = p.themeMode();
        if (m != Prefs.THEME_AUTO) return m;
        boolean dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        return dark ? p.darkTheme() : Prefs.THEME_SUN;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        themeApplied = effective(base);
        boolean auto = new Prefs(base).themeMode() == Prefs.THEME_AUTO;
        if (!auto || themeApplied == Prefs.THEME_CRT) {
            Configuration o = new Configuration();
            o.fontScale = 0; // na Androidu 7 by jinak přepsal velikost písma z nastavení telefonu
            // jen den/noc, typ zařízení zůstane; CRT je tmavý motiv
            o.uiMode = themeApplied == Prefs.THEME_SUN ? Configuration.UI_MODE_NIGHT_NO
                    : Configuration.UI_MODE_NIGHT_YES;
            applyOverrideConfiguration(o);
        }
    }

    @Override
    protected void onApplyThemeResource(Resources.Theme theme, int resid, boolean first) {
        super.onApplyThemeResource(theme, resid, first);
        if (themeApplied == Prefs.THEME_CRT) theme.applyStyle(R.style.Crt, true);
    }

    @Override
    protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (themeApplied == Prefs.THEME_CRT) CrtScreen.install(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Režim se změnil jinde (nastavení, tlačítko na měření): překreslit i tuhle obrazovku.
        if (effective(getApplicationContext()) != themeApplied) recreate();
    }
}
