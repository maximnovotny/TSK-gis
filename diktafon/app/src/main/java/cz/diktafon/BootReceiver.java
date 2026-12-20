package cz.diktafon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Po restartu telefonu nebo aktualizaci aplikace znovu zapne hlídání nahrávek hovorů. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            CallImport.schedule(c);
        }
    }
}
