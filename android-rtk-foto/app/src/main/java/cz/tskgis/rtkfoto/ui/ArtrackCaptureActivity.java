package cz.tskgis.rtkfoto.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.util.Size;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraControl;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.capture.OrientationTracker;
import cz.tskgis.rtkfoto.capture.TrajectoryRecorder;
import cz.tskgis.rtkfoto.core.AccuracyFormat;
import cz.tskgis.rtkfoto.core.GnssState;
import cz.tskgis.rtkfoto.core.PositionSample;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.data.ProjectStore;
import cz.tskgis.rtkfoto.photo.PhotoTagger;

/** ARTrack-style photogrammetry capture: record → burst photos → RTK trajectory. */
public class ArtrackCaptureActivity extends AppCompatActivity {

    private static final int REQ_PERMS = 201;

    private Rtk rtk;
    private PreviewView previewView;
    private TextView infoProject, infoAcc, infoRes, recordStatus, setupHint;
    private ImageView infoAccIcon;
    private ImageButton btnRecord;
    private SwitchCompat swVideo, swAf;
    private final TextView[] segItems = new TextView[5];
    private final int[] segValues = {250, 500, 1000, 2000, 0};

    private ProcessCameraProvider cameraProvider;
    private CameraControl cameraControl;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording activeRecording;
    private Size captureSize = new Size(1920, 1080);

    private final ExecutorService ioExec = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private OrientationTracker orientation;
    private TrajectoryRecorder recorder;
    private volatile boolean recording = false;
    private final AtomicBoolean capturing = new AtomicBoolean(false);
    private volatile int seq = 0;
    private File recordingDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_artrack);
        rtk = Rtk.get(this);
        orientation = new OrientationTracker(this);

        previewView = findViewById(R.id.preview);
        infoProject = findViewById(R.id.info_project);
        infoAcc = findViewById(R.id.info_acc);
        infoAccIcon = findViewById(R.id.info_acc_icon);
        infoRes = findViewById(R.id.info_res);
        recordStatus = findViewById(R.id.record_status);
        setupHint = findViewById(R.id.setup_hint);
        btnRecord = findViewById(R.id.btn_record);
        swVideo = findViewById(R.id.sw_video);
        swAf = findViewById(R.id.sw_af);
        segItems[0] = findViewById(R.id.iv_025);
        segItems[1] = findViewById(R.id.iv_05);
        segItems[2] = findViewById(R.id.iv_1);
        segItems[3] = findViewById(R.id.iv_2);
        segItems[4] = findViewById(R.id.iv_off);

        applyInsets();
        wireUi();

        if (hasCameraPerm()) {
            startCamera();
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERMS);
        }

        handleUsbIntent(getIntent());
        if (!rtk.isUsbConnected() && rtk.hasReceiverAttached()) rtk.connectUsb();
        rtk.state().observe(this, this::renderState);
    }

    private void applyInsets() {
        View top = findViewById(R.id.top_bar);
        View bottom = findViewById(R.id.bottom_bar);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            top.setPadding(top.getPaddingLeft(), bars.top + dp(12), top.getPaddingRight(), top.getPaddingBottom());
            bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(), bottom.getPaddingRight(),
                    bars.bottom + dp(18));
            return insets;
        });
    }

    private void wireUi() {
        findViewById(R.id.btn_map).setOnClickListener(v -> startActivity(new Intent(this, MapActivity.class)));
        findViewById(R.id.btn_settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.info_folder).setOnClickListener(v -> startActivity(new Intent(this, RecordingsActivity.class)));
        findViewById(R.id.info_chip).setOnClickListener(v -> startActivity(new Intent(this, DiagnosticsActivity.class)));
        setupHint.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        for (int i = 0; i < segItems.length; i++) {
            final int idx = i;
            segItems[i].setOnClickListener(v -> { rtk.prefs().setCaptureIntervalMs(segValues[idx]); refreshSegments(); });
        }
        refreshSegments();

        swVideo.setChecked(rtk.prefs().recordVideo());
        swAf.setChecked(rtk.prefs().autofocus());
        swVideo.setOnCheckedChangeListener((b, checked) -> {
            rtk.prefs().setRecordVideo(checked);
            if (!recording) startCamera();
        });
        swAf.setOnCheckedChangeListener((b, checked) -> {
            rtk.prefs().setAutofocus(checked);
            applyAutofocus();
        });

        btnRecord.setOnClickListener(v -> { if (recording) stopRecording(); else startRecording(); });
    }

    private void refreshSegments() {
        int sel = rtk.prefs().captureIntervalMs();
        for (int i = 0; i < segItems.length; i++) {
            segItems[i].setBackgroundResource(segValues[i] == sel ? R.drawable.bg_seg_selected : android.R.color.transparent);
        }
    }

    // ---------- camera ----------
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindUseCases();
            } catch (Exception e) {
                Toast.makeText(this, "Kameru se nepodařilo spustit.", Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindUseCases() {
        if (cameraProvider == null) return;
        cameraProvider.unbindAll();

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ResolutionSelector rs = new ResolutionSelector.Builder()
                .setResolutionStrategy(new ResolutionStrategy(new Size(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build();
        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setResolutionSelector(rs)
                .build();

        boolean wantVideo = rtk.prefs().recordVideo();
        Camera camera;
        try {
            if (wantVideo) {
                Recorder rec = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.FHD)).build();
                videoCapture = VideoCapture.withOutput(rec);
                camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, imageCapture, videoCapture);
            } else {
                videoCapture = null;
                camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, imageCapture);
            }
        } catch (Exception e) {
            videoCapture = null;
            if (wantVideo) {
                swVideo.setChecked(false);
                rtk.prefs().setRecordVideo(false);
                Toast.makeText(this, "Video s fotkami tento telefon nezvládá — jen fotky.", Toast.LENGTH_LONG).show();
            }
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture);
        }
        cameraControl = camera.getCameraControl();
        if (imageCapture.getResolutionInfo() != null) captureSize = imageCapture.getResolutionInfo().getResolution();
        applyAutofocus();
        updateInfoChips(null);
    }

    private void applyAutofocus() {
        if (cameraControl != null && !rtk.prefs().autofocus()) cameraControl.cancelFocusAndMetering();
    }

    // ---------- recording ----------
    private void startRecording() {
        if (imageCapture == null) { Toast.makeText(this, "Kamera ještě není připravená.", Toast.LENGTH_SHORT).show(); return; }
        String project = ProjectStore.defaultName();
        rtk.store().create(project);
        rtk.prefs().setActiveProject(project);
        recordingDir = rtk.store().dir(project);
        if (!recordingDir.exists()) recordingDir.mkdirs();
        seq = 0;
        recorder = new TrajectoryRecorder(recordingDir);
        recorder.start();
        rtk.addPositionListener(recorder);
        orientation.start();
        recording = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        btnRecord.setImageResource(R.drawable.ic_rec_stop);
        infoProject.setText(project);
        recordStatus.setText(getString(R.string.recording_hint, 0));
        if (videoCapture != null) startVideo();
        int interval = rtk.prefs().captureIntervalMs();
        if (interval > 0) handler.post(captureTick);
    }

    private final Runnable captureTick = new Runnable() {
        @Override public void run() {
            if (!recording) return;
            takeOne();
            int interval = rtk.prefs().captureIntervalMs();
            if (interval <= 0) interval = 500;
            handler.postDelayed(this, interval);
        }
    };

    private void takeOne() {
        if (imageCapture == null || !capturing.compareAndSet(false, true)) return;
        final int n = ++seq;
        final String name = String.format(Locale.US, "IMG_%05d.jpg", n);
        final File out = new File(recordingDir, name);
        ImageCapture.OutputFileOptions opts = new ImageCapture.OutputFileOptions.Builder(out).build();
        imageCapture.takePicture(opts, ioExec, new ImageCapture.OnImageSavedCallback() {
            @Override public void onImageSaved(@NonNull ImageCapture.OutputFileResults results) {
                PositionSample pos = rtk.snapshot();
                float yaw = orientation.valid ? orientation.yaw : 0;
                if (pos != null) {
                    PhotoTagger.tagFrame(out, pos, yaw, pos.timeMs);
                    if (recorder != null) recorder.addFrame(name, pos, orientation);
                }
                capturing.set(false);
                int count = recorder != null ? recorder.frameCount() : n;
                handler.post(() -> recordStatus.setText(getString(R.string.recording_hint, count)));
            }
            @Override public void onError(@NonNull ImageCaptureException exc) {
                capturing.set(false);
                handler.post(() -> recordStatus.setText("Chyba focení: " + exc.getMessage()));
            }
        });
    }

    private void startVideo() {
        try {
            File v = new File(recordingDir, "video.mp4");
            FileOutputOptions opts = new FileOutputOptions.Builder(v).build();
            activeRecording = videoCapture.getOutput()
                    .prepareRecording(this, opts)
                    .start(ContextCompat.getMainExecutor(this), event -> {
                        if (event instanceof VideoRecordEvent.Finalize
                                && ((VideoRecordEvent.Finalize) event).hasError()) {
                            Toast.makeText(this, "Video se nepodařilo uložit.", Toast.LENGTH_SHORT).show();
                        }
                    });
        } catch (Exception e) { activeRecording = null; }
    }

    private void stopRecording() {
        recording = false;
        handler.removeCallbacks(captureTick);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (activeRecording != null) { try { activeRecording.stop(); } catch (Exception ignore) {} activeRecording = null; }
        orientation.stop();
        if (recorder != null) rtk.removePositionListener(recorder);
        int frames = recorder != null ? recorder.frameCount() : 0;
        if (recorder != null) recorder.stop();
        btnRecord.setImageResource(R.drawable.ic_rec_dot);
        recordStatus.setText(getString(R.string.aim_and_record));
        String where = recordingDir != null ? recordingDir.getName() : "";
        Toast.makeText(this, "Záznam uložen: " + frames + " snímků (" + where + ")", Toast.LENGTH_LONG).show();
    }

    // ---------- state / chips ----------
    private void renderState(GnssState st) {
        AccuracyFormat.Display d = AccuracyFormat.of(st);
        int color = ContextCompat.getColor(this, d.colorRes);
        infoAcc.setTextColor(color);
        infoAccIcon.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        infoAcc.setText("±" + AccuracyFormat.distance(st.hAccM) + (st.usbConnected ? " RTK" : ""));
        setupHint.setVisibility(rtk.prefs().isConfigured() ? View.GONE : View.VISIBLE);
        updateInfoChips(st);
    }

    private void updateInfoChips(GnssState st) {
        int longer = Math.max(captureSize.getWidth(), captureSize.getHeight());
        int shorter = Math.min(captureSize.getWidth(), captureSize.getHeight());
        infoRes.setText(longer + "×" + shorter + "  ·  " + freeSpace());
        if (!recording) {
            String project = rtk.prefs().activeProject();
            infoProject.setText(project == null || project.isEmpty() ? "záznam" : project);
        }
    }

    private String freeSpace() {
        try {
            File base = getExternalFilesDir(null);
            if (base == null) base = Environment.getExternalStorageDirectory();
            StatFs s = new StatFs(base.getAbsolutePath());
            double gb = s.getAvailableBytes() / (1024.0 * 1024 * 1024);
            return gb >= 10 ? String.format(Locale.US, "%.0f GB", gb) : String.format(Locale.US, "%.1f GB", gb);
        } catch (Exception e) { return ""; }
    }

    // ---------- usb / permissions ----------
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleUsbIntent(intent);
    }

    private void handleUsbIntent(Intent intent) {
        if (intent != null && UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            UsbDevice d = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (d != null) rtk.connectUsb(d);
        }
    }

    private boolean hasCameraPerm() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            boolean cam = false, loc = false;
            for (int i = 0; i < permissions.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) continue;
                if (permissions[i].equals(Manifest.permission.CAMERA)) cam = true;
                if (permissions[i].equals(Manifest.permission.ACCESS_FINE_LOCATION)) loc = true;
            }
            if (loc) rtk.onLocationPermissionGranted();
            if (cam) startCamera();
            else Toast.makeText(this, "Bez fotoaparátu nelze fotit. Povolte přístup v Nastavení.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recording) stopRecording();
        ioExec.shutdown();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
