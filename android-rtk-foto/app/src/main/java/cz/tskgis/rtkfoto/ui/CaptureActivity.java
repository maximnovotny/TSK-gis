package cz.tskgis.rtkfoto.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.AccuracyFormat;
import cz.tskgis.rtkfoto.core.GnssState;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.data.MeasuredPoint;
import cz.tskgis.rtkfoto.photo.PhotoTagger;

public class CaptureActivity extends AppCompatActivity {

    private ImageCapture imageCapture;
    private Rtk rtk;
    private View accPill;
    private TextView accText;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_capture);
        rtk = Rtk.get(this);
        accPill = findViewById(R.id.acc_pill);
        accText = findViewById(R.id.acc_text);

        findViewById(R.id.btn_close).setOnClickListener(v -> finish());
        findViewById(R.id.btn_capture).setOnClickListener(v -> capture());

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Povolte přístup k fotoaparátu.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        startCamera();

        rtk.state().observe(this, this::renderAccuracy);
    }

    private void renderAccuracy(GnssState st) {
        AccuracyFormat.Display d = AccuracyFormat.of(st);
        int color = ContextCompat.getColor(this, d.colorRes);
        accPill.setBackgroundTintList(ColorStateList.valueOf(color));
        String num = AccuracyFormat.distance(st.hAccM);
        accText.setText(d.title + "  ±" + num);
    }

    private void startCamera() {
        PreviewView previewView = findViewById(R.id.preview);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .build();
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture);
            } catch (Exception e) {
                Toast.makeText(this, "Fotoaparát se nepodařilo spustit.", Toast.LENGTH_LONG).show();
                finish();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void capture() {
        if (imageCapture == null || busy) return;
        busy = true;
        String project = rtk.activeProjectEnsured();
        File dir = rtk.store().dir(project);
        if (!dir.exists()) dir.mkdirs();
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        final String fileName = "IMG_" + stamp + ".jpg";
        final File out = new File(dir, fileName);

        ImageCapture.OutputFileOptions opts = new ImageCapture.OutputFileOptions.Builder(out).build();
        imageCapture.takePicture(opts, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override public void onImageSaved(@NonNull ImageCapture.OutputFileResults results) {
                        int n = rtk.store().loadPoints(project).size() + 1;
                        MeasuredPoint p = rtk.capturePoint("Bod " + n, fileName);
                        if (p != null) {
                            PhotoTagger.tag(out, p);
                            String acc = AccuracyFormat.distance(p.hAccM);
                            Toast.makeText(CaptureActivity.this,
                                    "Uloženo: " + p.name + "  (±" + acc + ")", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(CaptureActivity.this,
                                    "Foto uloženo, ale chybí poloha.", Toast.LENGTH_SHORT).show();
                        }
                        finish();
                    }
                    @Override public void onError(@NonNull ImageCaptureException exc) {
                        busy = false;
                        Toast.makeText(CaptureActivity.this,
                                "Chyba focení: " + exc.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }
}
