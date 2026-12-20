package cz.diktafon;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

/**
 * Neviditelná mezistanice pro dlaždici v rychlém nastavení: aplikace je na okamžik „na obrazovce“,
 * takže jí Android dovolí zapnout mikrofon ve službě v popředí, a hned se zavře.
 */
public class QuickActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            DictaService.command(this, DictaService.intent(this, DictaService.A_START));
        } else {
            startActivity(new Intent(this, MainActivity.class).setAction(DictaWidget.A_ASK_MIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
    }
}
