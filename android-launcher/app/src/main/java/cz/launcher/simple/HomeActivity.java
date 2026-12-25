package cz.launcher.simple;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** The whole launcher: the time, a camera button and a photos button. */
public class HomeActivity extends Activity {

    // Stock Honor apps first, then whatever else the phone may have.
    private static final String[] CAMERA_APPS = {
            "com.hihonor.camera",
            "com.huawei.camera",
    };
    private static final String[] PHOTO_APPS = {
            "com.hihonor.photos",
            "com.huawei.photos",
            "com.android.gallery3d",
            "com.google.android.apps.photos",
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.home);
        fitToScreen();

        findViewById(R.id.camera).setOnClickListener(v -> open(CAMERA_APPS,
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), R.string.no_camera));
        findViewById(R.id.photos).setOnClickListener(v -> open(PHOTO_APPS,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY),
                R.string.no_photos));

        // The only way back to the normal home screen, so keep it out of accidental reach.
        findViewById(R.id.clock).setOnLongClickListener(v -> {
            start(new Intent(Settings.ACTION_HOME_SETTINGS));
            return true;
        });

        if (savedInstanceState == null && getIntent().hasCategory(Intent.CATEGORY_LAUNCHER)) {
            askToBecomeHome();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            // The status bar has its own clock; a swipe from the top still brings it down.
            WindowInsetsController bars = getWindow().getInsetsController();
            bars.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsets.Type.statusBars());
        }
    }

    @Override
    public void onBackPressed() {
        // There is nothing behind a home screen.
        if (!isHome()) {
            super.onBackPressed();
        }
    }

    /** Sizes the digits from the window, so display-size settings can't push them off screen. */
    private void fitToScreen() {
        Rect window = getWindowManager().getCurrentWindowMetrics().getBounds();
        float digits = Math.min(window.width() * 0.62f, window.height() * 0.27f);
        for (int id : new int[] {R.id.hours, R.id.minutes}) {
            ((TextView) findViewById(id)).setTextSize(TypedValue.COMPLEX_UNIT_PX, digits);
        }
        // Pull the rows together so they read as one clock.
        View minutes = findViewById(R.id.minutes);
        ((LinearLayout.LayoutParams) minutes.getLayoutParams()).topMargin = (int) (digits * -0.2f);

        View root = findViewById(R.id.root);
        int margin = root.getPaddingLeft();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout());
            v.setPadding(margin + safe.left, margin + safe.top,
                    margin + safe.right, margin + safe.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    private boolean isHome() {
        return getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME);
    }

    private void askToBecomeHome() {
        RoleManager roles = getSystemService(RoleManager.class);
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !isHome()) {
            // Must be started for a result: the dialog checks which app is asking.
            startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 0);
        }
    }

    private void open(String[] packages, Intent fallback, int notFound) {
        for (String name : packages) {
            Intent app = getPackageManager().getLaunchIntentForPackage(name);
            if (app != null && start(app)) {
                return;
            }
        }
        if (!start(fallback)) {
            Toast.makeText(this, notFound, Toast.LENGTH_LONG).show();
        }
    }

    private boolean start(Intent intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
