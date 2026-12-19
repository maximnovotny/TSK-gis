package cz.hlukomer;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Průhledná obrazovka za tlačítkem ● ve widgetu. Android pustí mikrofon službě jen tehdy,
 * když ji spustí aplikace, kterou uživatel právě vidí: tato obrazovka se proto na okamžik
 * „ukáže“, spustí měření a hned zmizí. Bez oprávnění k mikrofonu otevře aplikaci.
 */
public final class ToggleActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (MeterService.running) {
            MeterService.stop(this);
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            MeterService.start(this);
        } else {
            startActivity(new Intent(this, MainActivity.class).putExtra(MainActivity.EXTRA_START, true));
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
