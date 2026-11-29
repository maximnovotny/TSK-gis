package cz.tskgis.rtkfoto.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.util.Size;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.camera.core.CameraControl;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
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
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private TextView infoProject, infoAcc, infoRes, infoFolder, recordStatus, setupHint;
    private ImageView infoAccIcon;
    private ImageButton btnRecord;
    private SwitchCompat swVideo, swAf;
    private final TextView[] segItems = new TextView[5];
    private final int[] segValues = {250, 500, 1000, 2000, 0};

    private ProcessCameraProvider cameraProvider;
    private CameraControl cameraControl;
    private ImageAnalysis imageAnalysis;
    private VideoCapture<Recorder> videoCapture;
    private Recording activeRecording;
    private Size analysisSize = new Size(1920, 1080);

    private final ExecutorService analysisExec = Executors.newSingleThreadExecutor();
    private final ExecutorService saveExec = Executors.newSingleThreadExecutor();

    private OrientationTracker orientation;
    private TrajectoryRecorder recorder;
    private volatile boolean recording = false;
    private volatile long nextCaptureAt = 0;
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
        infoFolder = findViewById(R.id.info_folder);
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

        if (hasPerms()) {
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
        findViewById(R.id.btn_map).setOnClickListener(v ->
                startActivity(new Intent(this, MapActivity.class)));
        findViewById(R.id.btn_settings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.info_folder).setOnClickListener(v ->
                startActivity(new Intent(this, RecordingsActivity.class)));

        for (int i = 0; i < segItems.length; i++) {
            final int idx = i;
            segItems[i].setOnClickListener(v -> { rtk.prefs().setCaptureIntervalMs(segValues[idx]); refreshSegments(); });
        }
        refreshSegments();

        swVideo.setChecked(rtk.prefs().recordVideo());
        swAf.setChecked(rtk.prefs().autofocus());
        swVideo.setOnCheckedChangeListener((b, checked) -> {
            rtk.prefs().setRecordVideo(checked);
            if (!recording) startCamera(); // rebind to add/remove video use-case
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
            boolean on = segValues[i] == sel;
            segItems[i].setBackgroundResource(on ? R.drawable.bg_seg_selected : android.R.color.transparent);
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
        imageAnalysis = new ImageAnalysis.Builder()
                .setResolutionSelector(rs)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        imageAnalysis.setAnalyzer(analysisExec, this::analyze);

        boolean wantVideo = rtk.prefs().recordVideo();
        androidx.camera.core.Camera camera;
        try {
            if (wantVideo) {
                Recorder rec = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.FHD)).build();
                videoCapture = VideoCapture.withOutput(rec);
                camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, imageAnalysis, videoCapture);
            } else {
                videoCapture = null;
                camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, imageAnalysis);
            }
        } catch (Exception e) {
            // Fall back to photos only (device can't bind video + analysis).
            videoCapture = null;
            if (wantVideo) {
                swVideo.setChecked(false);
                rtk.prefs().setRecordVideo(false);
                Toast.makeText(this, "Video s fotkami tento telefon nezvládá — jen fotky.", Toast.LENGTH_LONG).show();
            }
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                    preview, imageAnalysis);
        }
        cameraControl = camera.getCameraControl();
        if (imageAnalysis.getResolutionInfo() != null)
            analysisSize = imageAnalysis.getResolutionInfo().getResolution();
        applyAutofocus();
        updateInfoChips(null);
    }

    private void applyAutofocus() {
        if (cameraControl == null) return;
        if (!rtk.prefs().autofocus()) {
            // Autofocus off → stop continuous AF scanning (holds current focus on most devices).
            cameraControl.cancelFocusAndMetering();
        }
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyze(@NonNull ImageProxy image) {
        try {
            if (recording) {
                long now = System.currentTimeMillis();
                int interval = rtk.prefs().captureIntervalMs();
                if (interval > 0 && now >= nextCaptureAt) {
                    nextCaptureAt = now + interval;
                    captureFrame(image, now);
                }
            }
        } catch (Throwable ignore) {
        } finally {
            image.close();
        }
    }

    private void captureFrame(ImageProxy image, long now) {
        Bitmap bmp;
        try {
            bmp = image.toBitmap();
        } catch (Throwable t) { return; }
        int rot = image.getImageInfo().getRotationDegrees();
        final Bitmap rotated = rotate(bmp, rot);
        final PositionSample pos = rtk.snapshot();
        final float yaw = orientation.valid ? orientation.yaw : 0;
        final int n = ++seq;
        final String name = String.format(Locale.US, "IMG_%05d.jpg", n);
        saveExec.execute(() -> {
            try {
                File out = new File(recordingDir, name);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    rotated.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                }
                if (pos != null) {
                    PhotoTagger.tagFrame(out, pos, yaw, pos.timeMs);
                    recorder.addFrame(name, pos, orientation);
                }
            } catch (Exception ignore) {
            } finally {
                if (rotated != null && !rotated.isRecycled()) rotated.recycle();
            }
            runOnUiThread(() -> recordStatus.setText(getString(R.string.recording_hint, recorder.frameCount())));
        });
    }

    private static Bitmap rotate(Bitmap src, int deg) {
        if (deg == 0 || src == null) return src;
        Matrix m = new Matrix();
        m.postRotate(deg);
        Bitmap r = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        if (r != src) src.recycle();
        return r;
    }

    // ---------- recording ----------
    private void startRecording() {
        PositionSample p = rtk.snapshot();
        String project = ProjectStore.defaultName();
        rtk.store().create(project);
        rtk.prefs().setActiveProject(project);
        recordingDir = rtk.store().dir(project);
        seq = 0;
        recorder = new TrajectoryRecorder(recordingDir);
        recorder.start();
        rtk.addPositionListener(recorder);
        orientation.start();
        nextCaptureAt = System.currentTimeMillis();
        recording = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        btnRecord.setImageResource(R.drawable.ic_rec_stop);
        infoProject.setText(project);
        if (videoCapture != null) startVideo();
        recordStatus.setText(getString(R.string.recording_hint, 0));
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
        } catch (Exception e) {
            activeRecording = null;
        }
    }

    private void stopRecording() {
        recording = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (activeRecording != null) { try { activeRecording.stop(); } catch (Exception ignore) {} activeRecording = null; }
        orientation.stop();
        rtk.removePositionListener(recorder);
        int frames = recorder != null ? recorder.frameCount() : 0;
        if (recorder != null) recorder.stop();
        btnRecord.setImageResource(R.drawable.ic_rec_dot);
        recordStatus.setText(getString(R.string.aim_and_record));
        Toast.makeText(this, "Záznam uložen: " + frames + " snímků", Toast.LENGTH_LONG).show();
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
        int longer = Math.max(analysisSize.getWidth(), analysisSize.getHeight());
        int shorter = Math.min(analysisSize.getWidth(), analysisSize.getHeight());
        infoRes.setText(longer + "×" + shorter + "  ·  " + freeSpace());
        String project = rtk.prefs().activeProject();
        if (!recording) infoProject.setText(project == null || project.isEmpty() ? "záznam" : project);
    }

    private String freeSpace() {
        try {
            File base = getExternalFilesDir(null);
            if (base == null) base = Environment.getExternalStorageDirectory();
            StatFs s = new StatFs(base.getAbsolutePath());
            long free = s.getAvailableBytes();
            double gb = free / (1024.0 * 1024 * 1024);
            if (gb >= 10) return String.format(Locale.US, "%.0f GB", gb);
            return String.format(Locale.US, "%.1f GB", gb);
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

    private boolean hasPerms() {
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
        analysisExec.shutdown();
        saveExec.shutdown();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
