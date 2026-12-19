package cz.pudorys;

import android.content.Context;
import android.content.SharedPreferences;

/** Nastavení aplikace: vybraný dálkoměr a chování měření. */
final class Prefs {
    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences("pudorys", Context.MODE_PRIVATE);
    }

    int distoType() {
        return p.getInt("disto_type", Disto.NONE);
    }

    String distoAddress() {
        return p.getString("disto_addr", "");
    }

    String distoName() {
        return p.getString("disto_name", "");
    }

    void setDisto(int type, String address, String name) {
        p.edit().putInt("disto_type", type).putString("disto_addr", address == null ? "" : address)
                .putString("disto_name", name == null ? "" : name).apply();
    }

    /** Varianta potvrzení příjmu pro DISTO s klasickým Bluetooth (DistoProtocol.ACKS). */
    int ackMode() {
        return p.getInt("ack", 0);
    }

    void setAckMode(int m) {
        p.edit().putInt("ack", m).apply();
    }

    /** Podoba povelu „změř“ pro klasický Bluetooth (DistoProtocol.TRIGGERS), −1 = měřit jen na DISTU. */
    int triggerMode() {
        return p.getInt("trigger", 0);
    }

    void setTriggerMode(int m) {
        p.edit().putInt("trigger", m).apply();
    }

    /** Po změření stěny přejít na další neměřenou. */
    boolean autoNext() {
        return p.getBoolean("auto_next", true);
    }

    void setAutoNext(boolean v) {
        p.edit().putBoolean("auto_next", v).apply();
    }

    /** Pípnutí a zavibrování při příchodu míry. */
    boolean beep() {
        return p.getBoolean("beep", true);
    }

    void setBeep(boolean v) {
        p.edit().putBoolean("beep", v).apply();
    }

    /** Mapa: 0 = letecká, 1 = OpenStreetMap; katastr navrch. */
    int mapLayer() {
        return p.getInt("map_layer", 0);
    }

    void setMapLayer(int v) {
        p.edit().putInt("map_layer", v).apply();
    }

    boolean cadastre() {
        return p.getBoolean("cadastre", false);
    }

    void setCadastre(boolean v) {
        p.edit().putBoolean("cadastre", v).apply();
    }
}
