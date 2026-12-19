package cz.frezovani.sklony;

import android.content.Context;
import android.content.SharedPreferences;

/** Nastavení aplikace. */
final class Prefs {
    static final int SRC_PHONE = 0;
    static final int SRC_BLE = 1;
    static final int SRC_SPP = 2;
    static final int SRC_DEMO = 3;

    static final int THEME_AUTO = 0;
    static final int THEME_SUN = 1;
    static final int THEME_NIGHT = 2;
    /** Světle zelená na tmavě zelené, jako starý CRT displej. */
    static final int THEME_CRT = 3;

    static final int PHONE_AXIS_LONG = 0;
    static final int PHONE_AXIS_SHORT = 1;

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("nastaveni", Context.MODE_PRIVATE);
    }

    SharedPreferences raw() {
        return sp;
    }

    int source() { return sp.getInt("source", SRC_PHONE); }
    String deviceAddress() { return sp.getString("device_addr", ""); }
    String deviceName() { return sp.getString("device_name", ""); }
    int protocol() { return sp.getInt("protocol", SlopeDecoder.AUTO); }
    int witAxis() { return sp.getInt("wit_axis", SlopeDecoder.AXIS_ROLL); }
    boolean plainDegrees() { return sp.getBoolean("plain_deg", false); }
    int phoneAxis() { return sp.getInt("phone_axis", PHONE_AXIS_LONG); }
    boolean invert() { return sp.getBoolean("invert", false); }

    /** Průměrovací okno a doba ustálení (ms). */
    long windowMs() { return Math.round(getDouble("window_s", 1.5) * 1000); }
    /** Největší rozdíl hodnot v okně, kdy lať ještě „leží“ (%). */
    double stableSpread() { return getDouble("stable_spread", 0.10); }
    /** Nejmenší vzdálenost mezi body pro automatický záznam (m). */
    double autoSpacing() { return getDouble("auto_spacing", 10); }
    boolean autoRecord() { return sp.getBoolean("auto", false); }
    boolean beep() { return sp.getBoolean("beep", true); }
    boolean volumeKeys() { return sp.getBoolean("volume_keys", true); }
    boolean csvComma() { return sp.getBoolean("csv_comma", true); }
    /** Vybrané formáty exportu (bitová maska). */
    int exportMask() { return sp.getInt("export_mask", 0b000011); }

    /** Režim displeje: Slunce (výchozí, venku nejčitelnější), Noc, nebo podle telefonu. */
    int themeMode() { return sp.getInt("theme", THEME_SUN); }

    /** Naposledy zvolený tmavý motiv (Noc, nebo CRT): pro přepínač na měření a pro „Podle telefonu“. */
    int darkTheme() { return sp.getInt("dark_theme", THEME_NIGHT); }

    void setTheme(int mode) {
        SharedPreferences.Editor e = sp.edit().putInt("theme", mode);
        if (mode == THEME_NIGHT || mode == THEME_CRT) e.putInt("dark_theme", mode);
        e.apply();
    }
    /** Pípnout, když se lať ustálí a jde uložit. */
    boolean beepStable() { return sp.getBoolean("beep_stable", true); }
    /** Říct hlasem uložený sklon. */
    boolean voice() { return sp.getBoolean("voice", false); }

    /** Mapa s polohou a body na obrazovce měření. */
    boolean mapOn() { return sp.getBoolean("map", true); }
    /** Podklad mapy: 0 letecký snímek, 1 OpenStreetMap. */
    int mapLayer() { return sp.getInt("map_layer", 0); }
    /** Po kolika sekundách bez dotyku zůstane jen mapa, sklon a Uložit (0 = nikdy). */
    int autoHideS() { return sp.getInt("auto_hide_s", 10); }

    /** Klíč zdroje pro korekci: každý senzor má vlastní chybu uchycení. */
    String sourceKey() {
        int s = source();
        return s == SRC_BLE || s == SRC_SPP ? s + "_" + deviceAddress() : String.valueOf(s);
    }

    /** Korekce z kalibrace ve stupních (odečítá se od surového úhlu). */
    double offsetDeg() {
        return getDouble("offset_" + sourceKey(), 0);
    }

    void setOffsetDeg(double v) {
        putDouble("offset_" + sourceKey(), v);
    }

    double getDouble(String key, double def) {
        try {
            return Double.longBitsToDouble(sp.getLong(key, Double.doubleToRawLongBits(def)));
        } catch (ClassCastException e) {
            return def;
        }
    }

    void putDouble(String key, double v) {
        sp.edit().putLong(key, Double.doubleToRawLongBits(v)).apply();
    }

    void putInt(String key, int v) {
        sp.edit().putInt(key, v).apply();
    }

    void putBool(String key, boolean v) {
        sp.edit().putBoolean(key, v).apply();
    }

    void setDevice(String address, String name) {
        sp.edit().putString("device_addr", address).putString("device_name", name).apply();
    }

    /** Všechno, co vyžaduje nové spojení se senzorem, když se změní. */
    String connectionKey() {
        return source() + "|" + deviceAddress() + "|" + protocol() + "|" + witAxis() + "|"
                + plainDegrees() + "|" + phoneAxis();
    }
}
