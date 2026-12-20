package cz.diktafon;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Dlaždice v rychlém nastavení: klepnutí spustí nahrávání (při hovoru nahrává hovor), další klepnutí ho zastaví. */
public class RecTile extends TileService {

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean listening;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            update();
            if (listening && (DictaService.recording || DictaService.busyId != null)) main.postDelayed(this, 1000);
        }
    };

    /** Požádá systém o překreslení dlaždice (po změně stavu nahrávání). */
    static void refresh(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, RecTile.class));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onTileAdded() {
        Store.prefs(this).edit().putBoolean("tileAdded", true).apply();
        update();
    }

    @Override
    public void onTileRemoved() {
        Store.prefs(this).edit().putBoolean("tileAdded", false).apply();
    }

    @Override
    public void onStartListening() {
        listening = true;
        Store.prefs(this).edit().putBoolean("tileAdded", true).apply();
        main.removeCallbacks(tick);
        tick.run();
    }

    @Override
    public void onStopListening() {
        listening = false;
        main.removeCallbacks(tick);
    }

    @Override
    public void onClick() {
        if (DictaService.recording) {
            DictaService.command(this, DictaService.intent(this, DictaService.A_STOP));
            main.postDelayed(this::update, 400);
            return;
        }
        if (isSecure() && isLocked()) unlockAndRun(this::launch);
        else launch();
    }

    @SuppressWarnings("deprecation")
    @SuppressLint("StartActivityAndCollapseDeprecated") // starší cesta se volá jen pod API 34
    private void launch() {
        Intent i = new Intent(this, QuickActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean rec = DictaService.recording;
        String sub;
        if (rec) {
            t.setState(Tile.STATE_ACTIVE);
            t.setIcon(Icon.createWithResource(this, R.drawable.ic_stat_mic));
            t.setLabel(getString(DictaService.paused ? R.string.st_paused : DictaService.micMuted ? R.string.st_muted
                    : "call".equals(DictaService.mode) ? R.string.tile_rec_call : R.string.st_rec));
            sub = DictaWidget.duration(DictaService.elapsedMs());
            t.setContentDescription(getString(R.string.tile_desc_stop));
        } else {
            t.setState(Tile.STATE_INACTIVE);
            t.setIcon(Icon.createWithResource(this, R.drawable.ic_stat_mic));
            t.setLabel(getString(R.string.app_name));
            if (DictaService.busyId != null) sub = getString(R.string.w_transcribing, Math.round(DictaService.progress * 100));
            else sub = getString(DictaService.inCall(this) ? R.string.call_prompt_action : R.string.record);
            t.setContentDescription(getString(R.string.tile_desc_start));
        }
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(sub);
        t.updateTile();
    }
}
