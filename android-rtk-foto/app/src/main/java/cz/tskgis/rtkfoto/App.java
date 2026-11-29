package cz.tskgis.rtkfoto;

import android.app.Application;

import cz.tskgis.rtkfoto.core.Rtk;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Initialise the engine singleton (starts phone-GPS backup, prepares USB).
        Rtk.get(this);
    }
}
