package cz.pudorys;

import android.Manifest;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.Config;
import com.google.ar.core.DepthPoint;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Point;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.Trackable;
import com.google.ar.core.TrackingFailureReason;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Zaměření tvaru místnosti kamerou (ARCore): zaměřovač uprostřed obrazovky se drží na podlaze,
 * PŘIDAT ROH zapíše roh, čáry ukazují délky stěn. HOTOVO vytvoří místnost, jejíž míry
 * (±3 cm) pak lze zpřesnit DISTEM.
 */
public final class ArActivity extends BaseActivity implements GLSurfaceView.Renderer {
    static final String EXTRA_PROJECT = "project", EXTRA_FLOOR = "floor", EXTRA_NAME = "name";

    /** Podporuje telefon ARCore? (Bez výjimky i tam, kde knihovna nejde načíst.) */
    static boolean available(Context c) {
        try {
            if (!c.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)) return false;
            ArCoreApk.Availability a = ArCoreApk.getInstance().checkAvailability(c);
            return a.isSupported() || a.isTransient();
        } catch (Throwable t) {
            return false;
        }
    }

    private GLSurfaceView surface;
    private Overlay overlay;
    private TextView status, bAdd;
    private Session session;
    private boolean installRequested;
    private final ArBackground bg = new ArBackground();
    private int viewW, viewH;
    private boolean geometryDirty = true;

    /** Rohy ve světě AR (x, y, z). */
    private final List<float[]> corners = new CopyOnWriteArrayList<>();
    /** Snímek pro kreslení: matice pohled×projekce, zaměřený bod, stav. */
    private volatile float[] viewProj;
    private volatile float[] hit;
    private volatile String message = "Spouštím kameru…";
    private volatile boolean tracking;
    private float floorY = Float.NaN;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new GLSurfaceView(this);
        surface.setPreserveEGLContextOnPause(true);
        surface.setEGLContextClientVersion(2);
        surface.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        surface.setRenderer(this);
        surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        surface.setWillNotDraw(false);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        overlay = new Overlay(this);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = Ui.column(this);
        top.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), 0);
        status = Ui.text(this, message, 15, Color.WHITE, false);
        status.setBackground(Ui.rounded(0xD915191E, Ui.dp(this, 14)));
        status.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        top.addView(status);
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout deck = Ui.deckRow(this);
        deck.setBackgroundColor(0xD915191E);
        TextView back = Ui.deck(this, "Zpět", false);
        back.setOnClickListener(v -> {
            if (corners.isEmpty()) finish();
            else corners.remove(corners.size() - 1);
        });
        bAdd = Ui.deck(this, "Přidat roh", true);
        bAdd.setOnClickListener(v -> addCorner());
        TextView done = Ui.deck(this, "Hotovo", false);
        done.setOnClickListener(v -> done());
        deck.addView(back, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 0.8f));
        deck.addView(bAdd, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1.4f));
        deck.addView(done, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 0.8f));
        for (int i = 0; i < 3; i++) {
            ((LinearLayout.LayoutParams) deck.getChildAt(i).getLayoutParams()).setMargins(Ui.dp(this, 4), 0,
                    Ui.dp(this, 4), 0);
        }
        root.addView(deck, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        Ui.edgeToEdge(this, root, top, deck);
    }

    @Override
    protected void onResume() {
        super.onResume();
        withPermissions(new String[]{Manifest.permission.CAMERA}, this::startAr, () -> {
            Ui.longToast(this, "Bez kamery nelze měřit v AR");
            finish();
        });
    }

    private void startAr() {
        if (session == null) {
            try {
                ArCoreApk.InstallStatus st = ArCoreApk.getInstance().requestInstall(this, !installRequested);
                if (st == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true;
                    return;
                }
                session = new Session(this);
                Config cfg = new Config(session);
                cfg.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL);
                cfg.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                cfg.setFocusMode(Config.FocusMode.AUTO);
                if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) cfg.setDepthMode(Config.DepthMode.AUTOMATIC);
                session.configure(cfg);
            } catch (UnavailableUserDeclinedInstallationException e) {
                fail("Pro měření kamerou je potřeba Služby Google Play pro AR.");
                return;
            } catch (UnavailableDeviceNotCompatibleException e) {
                fail("Tento telefon AR (ARCore) nepodporuje. Tvar nakreslete ručně.");
                return;
            } catch (Exception e) {
                fail("AR nelze spustit: " + e.getMessage());
                return;
            }
        }
        try {
            session.resume();
        } catch (CameraNotAvailableException e) {
            fail("Kamera není k dispozici");
            return;
        }
        surface.onResume();
        geometryDirty = true;
    }

    private void fail(String msg) {
        Ui.longToast(this, msg);
        session = null;
        finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (session != null) {
            surface.onPause();
            session.pause();
        }
    }

    @Override
    protected void onDestroy() {
        if (session != null) {
            session.close();
            session = null;
        }
        super.onDestroy();
    }

    // ================================================================== vlákno GL

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0, 0, 0, 1);
        bg.create();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        viewW = w;
        viewH = h;
        geometryDirty = true;
    }

    @SuppressWarnings("deprecation")
    private int rotation() {
        if (Build.VERSION.SDK_INT >= 30 && getDisplay() != null) return getDisplay().getRotation();
        return getWindowManager().getDefaultDisplay().getRotation();
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        Session s = session;
        if (s == null || viewW == 0) return;
        try {
            if (geometryDirty) {
                s.setDisplayGeometry(rotation(), viewW, viewH);
                geometryDirty = false;
            }
            s.setCameraTextureName(bg.texture);
            Frame frame = s.update();
            bg.draw(frame);
            Camera cam = frame.getCamera();
            if (cam.getTrackingState() != TrackingState.TRACKING) {
                tracking = false;
                hit = null;
                message = trackingMessage(cam.getTrackingFailureReason());
                overlay.postInvalidate();
                return;
            }
            tracking = true;
            float[] proj = new float[16], view = new float[16], vp = new float[16];
            cam.getProjectionMatrix(proj, 0, 0.05f, 100f);
            cam.getViewMatrix(view, 0);
            Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
            viewProj = vp;
            if (corners.isEmpty()) floorY = lowestFloor(s);
            hit = aim(frame);
            message = guide();
            overlay.postInvalidate();
        } catch (Throwable t) {
            message = "AR: " + t.getClass().getSimpleName();
            overlay.postInvalidate();
        }
    }

    private static String trackingMessage(TrackingFailureReason r) {
        switch (r) {
            case INSUFFICIENT_LIGHT: return "Málo světla – rozsviťte";
            case EXCESSIVE_MOTION: return "Pohybujte telefonem pomaleji";
            case INSUFFICIENT_FEATURES: return "Míříte na hladký povrch – zamiřte na podlahu s texturou";
            case CAMERA_UNAVAILABLE: return "Kamera není k dispozici";
            default: return "Pomalu pohybujte telefonem, ať kamera pozná místnost";
        }
    }

    /** Nejnižší vodorovná plocha směrem nahoru = podlaha. */
    private static float lowestFloor(Session s) {
        float y = Float.NaN;
        for (Plane p : s.getAllTrackables(Plane.class)) {
            if (p.getTrackingState() != TrackingState.TRACKING || p.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING
                    || p.getSubsumedBy() != null) continue;
            float py = p.getCenterPose().ty();
            if (Float.isNaN(y) || py < y) y = py;
        }
        return y;
    }

    /** Bod pod zaměřovačem (uprostřed obrazovky), promítnutý na úroveň podlahy. */
    private float[] aim(Frame frame) {
        List<HitResult> hits = frame.hitTest(viewW / 2f, viewH / 2f);
        for (HitResult h : hits) {
            Trackable t = h.getTrackable();
            Pose p = h.getHitPose();
            boolean ok;
            if (t instanceof Plane) {
                Plane pl = (Plane) t;
                ok = pl.isPoseInPolygon(p) && pl.getType() != Plane.Type.HORIZONTAL_DOWNWARD_FACING;
            } else if (t instanceof DepthPoint) {
                ok = true;
            } else if (t instanceof Point) {
                ok = ((Point) t).getOrientationMode() == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL;
            } else {
                ok = false;
            }
            if (!ok) continue;
            float y = Float.isNaN(floorY) ? p.ty() : floorY;
            return new float[]{p.tx(), y, p.tz()};
        }
        return null;
    }

    private String guide() {
        int n = corners.size();
        if (hit == null) {
            return Float.isNaN(floorY) ? "Mířte na podlahu a pomalu pohybujte telefonem, než se najde"
                    : "Zaměřovač je mimo poznanou plochu – mířte na podlahu nebo patu stěny";
        }
        if (n == 0) return "Zamiřte na první roh místnosti u podlahy a ťukněte PŘIDAT ROH";
        if (n >= 3 && closeToFirst()) return "Zaměřovač je u prvního rohu – PŘIDAT ROH tvar uzavře";
        return "Roh " + (n + 1) + ": zamiřte na další roh (pata stěny) · stěna " + Fmt.m(ArShape.dist(corners.get(n - 1), hit));
    }

    private boolean closeToFirst() {
        float[] h = hit;
        return h != null && !corners.isEmpty() && ArShape.dist(corners.get(0), h) < 0.15;
    }

    // ================================================================== akce

    private void addCorner() {
        float[] h = hit;
        if (h == null || !tracking) {
            Ui.toast(this, "Zaměřovač ještě nemá bod na podlaze");
            return;
        }
        if (corners.size() >= 3 && closeToFirst()) {
            done();
            return;
        }
        if (corners.isEmpty()) floorY = h[1];
        else h = new float[]{h[0], floorY, h[2]};
        if (!corners.isEmpty() && ArShape.dist(corners.get(corners.size() - 1), h) < 0.1) {
            Ui.toast(this, "Roh je příliš blízko předchozímu");
            return;
        }
        corners.add(h);
        Ui.feedback(this, true);
    }

    private void done() {
        if (corners.size() < 3) {
            Ui.toast(this, "Zaměřte aspoň 3 rohy");
            return;
        }
        Store store = new Store(this);
        Project p = store.load(getIntent().getStringExtra(EXTRA_PROJECT));
        Project.Floor f = p == null ? null : p.floor(getIntent().getStringExtra(EXTRA_FLOOR));
        if (f == null) {
            finish();
            return;
        }
        String name = getIntent().getStringExtra(EXTRA_NAME);
        Room r = ArShape.toRoom(new ArrayList<>(corners), name == null ? "Místnost" : name);
        f.rooms.add(r);
        Floors.placeNew(f, r);
        store.save(p);
        Ui.longToast(this, "Tvar z kamery uložen. Míry (fialově) zpřesněte DISTEM.");
        startActivity(RoomActivity.open(this, p, r, false));
        finish();
    }

    // ================================================================== kreslení nad obrazem

    /** Promítne bod světa na obrazovku; null = za kamerou. */
    private float[] project(float[] vp, float[] w, int width, int height) {
        float[] in = {w[0], w[1], w[2], 1}, out = new float[4];
        Matrix.multiplyMV(out, 0, vp, 0, in, 0);
        if (out[3] <= 0.01f) return null;
        return new float[]{(out[0] / out[3] + 1) / 2 * width, (1 - out[1] / out[3]) / 2 * height};
    }

    private final class Overlay extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
                ring = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final PlanPainter labels;
        private final float u;
        private final List<float[]> pts = new ArrayList<>();
        private final Path area = new Path();

        Overlay(Context c) {
            super(c);
            u = getResources().getDisplayMetrics().density;
            labels = new PlanPainter(c, u);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(3.5f * u);
            line.setColor(c.getColor(R.color.accent));
            line.setStrokeCap(Paint.Cap.ROUND);
            dot.setColor(c.getColor(R.color.accent));
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(3 * u);
            fill.setColor(0x33FF5A1F);
        }

        @Override
        protected void onDraw(Canvas cv) {
            String msg = message;
            if (!msg.contentEquals(status.getText())) status.setText(msg);
            float[] vp = viewProj;
            int w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float[] aim = hit;
            if (vp != null && tracking) {
                pts.clear();
                for (float[] c : corners) pts.add(project(vp, c, w, h));
                // Plocha a stěny.
                if (pts.size() >= 3 && !pts.contains(null)) {
                    area.rewind();
                    area.moveTo(pts.get(0)[0], pts.get(0)[1]);
                    for (int i = 1; i < pts.size(); i++) area.lineTo(pts.get(i)[0], pts.get(i)[1]);
                    area.close();
                    cv.drawPath(area, fill);
                }
                for (int i = 0; i + 1 < pts.size(); i++) segment(cv, pts.get(i), pts.get(i + 1),
                        ArShape.dist(corners.get(i), corners.get(i + 1)), false);
                if (aim != null && !corners.isEmpty()) {
                    float[] a = project(vp, aim, w, h);
                    float[] last = pts.get(pts.size() - 1);
                    if (a != null) segment(cv, last, a, ArShape.dist(corners.get(corners.size() - 1), aim), true);
                }
                for (int i = 0; i < pts.size(); i++) {
                    float[] q = pts.get(i);
                    if (q == null) continue;
                    cv.drawCircle(q[0], q[1], 8 * u, dot);
                    labels.label(cv, Room.letter(i), q[0], q[1] - 20 * u, 0, 12, Color.WHITE, 0xCC15191E);
                }
            }
            // Zaměřovač uprostřed.
            ring.setColor(aim != null ? 0xFFFFFFFF : 0xFFE0362C);
            cv.drawCircle(cx, cy, 16 * u, ring);
            ring.setStrokeWidth(2 * u);
            cv.drawLine(cx - 26 * u, cy, cx - 8 * u, cy, ring);
            cv.drawLine(cx + 8 * u, cy, cx + 26 * u, cy, ring);
            cv.drawLine(cx, cy - 26 * u, cx, cy - 8 * u, ring);
            cv.drawLine(cx, cy + 8 * u, cx, cy + 26 * u, ring);
            ring.setStrokeWidth(3 * u);
            if (aim != null) cv.drawCircle(cx, cy, 3 * u, dot);
            bAdd.setText(corners.size() >= 3 && closeToFirst() ? "Uzavřít" : "Přidat roh");
        }

        private void segment(Canvas cv, float[] a, float[] b, double len, boolean live) {
            if (a == null || b == null) return;
            line.setAlpha(live ? 170 : 255);
            line.setPathEffect(live ? new android.graphics.DashPathEffect(new float[]{12 * u, 8 * u}, 0) : null);
            cv.drawLine(a[0], a[1], b[0], b[1], line);
            double ang = Math.toDegrees(Math.atan2(b[1] - a[1], b[0] - a[0]));
            labels.label(cv, Fmt.m(len), (a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - 14 * u, ang, 15, Color.WHITE,
                    live ? 0xCCFF5A1F : 0xE615191E);
        }
    }
}
