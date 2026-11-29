package cz.tskgis.rtkfoto.core;

import android.content.Context;
import android.content.SharedPreferences;

/** Small wrapper over SharedPreferences. RTK login is entered once and remembered. */
public class Prefs {
    private static final String FILE = "geofoto_rtk";
    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // NTRIP / caster
    public String host()      { return sp.getString("host", "czeposr.cuzk.cz"); }
    public int port()         { return sp.getInt("port", 2101); }
    public String user()      { return sp.getString("user", ""); }
    public String pass()      { return sp.getString("pass", ""); }
    public String mountpoint(){ return sp.getString("mountpoint", ""); }

    public void setCaster(String host, int port, String user, String pass, String mp) {
        sp.edit().putString("host", host).putInt("port", port)
                .putString("user", user).putString("pass", pass)
                .putString("mountpoint", mp).apply();
    }
    public void setMountpoint(String mp) { sp.edit().putString("mountpoint", mp).apply(); }

    public boolean isConfigured() {
        return !user().isEmpty() && !pass().isEmpty() && !mountpoint().isEmpty();
    }

    // Antenna height above the measured point (metres)
    public float antennaHeight() { return sp.getFloat("antenna", 0f); }
    public void setAntennaHeight(float m) { sp.edit().putFloat("antenna", m).apply(); }

    // Map layer: true = satellite, false = OSM street
    public boolean satellite() { return sp.getBoolean("sat", true); }
    public void setSatellite(boolean b) { sp.edit().putBoolean("sat", b).apply(); }

    // Active project
    public String activeProject() { return sp.getString("project", ""); }
    public void setActiveProject(String p) { sp.edit().putString("project", p).apply(); }
}
