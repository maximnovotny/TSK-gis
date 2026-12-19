package cz.frezovani.sklony;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/**
 * Obrazovka v režimu displeje podle nastavení: Slunce (bílá a černá), Noc (černá a tlumená
 * červená), nebo podle telefonu. Barvy jsou ve values (Slunce) a values-night (Noc).
 */
abstract class ThemedActivity extends Activity {
    private int themeApplied = -1;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        themeApplied = new Prefs(base).themeMode();
        int night = themeApplied == Prefs.THEME_SUN ? Configuration.UI_MODE_NIGHT_NO
                : themeApplied == Prefs.THEME_NIGHT ? Configuration.UI_MODE_NIGHT_YES : 0;
        if (night != 0) {
            Configuration o = new Configuration();
            o.fontScale = 0; // na Androidu 7 by jinak přepsal velikost písma z nastavení telefonu
            o.uiMode = night; // jen den/noc, typ zařízení zůstane
            applyOverrideConfiguration(o);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Režim se změnil jinde (nastavení, tlačítko na měření): překreslit i tuhle obrazovku.
        if (new Prefs(this).themeMode() != themeApplied) recreate();
    }
}
