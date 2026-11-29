package cz.tskgis.rtkfoto.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A lightweight slippy-map that draws raster tiles from free sources
 * (OpenStreetMap / Esri World Imagery) with no API key. Supports pan, pinch and
 * double-tap zoom, a "my location" dot with an accuracy circle, and point pins.
 */
public class TileMapView extends View {

    public static final double R_EARTH = 6378137.0;
    private static final int TILE = 256;

    // view state
    private double centerLat = 49.8, centerLon = 15.5; // Czech Republic
    private float zoom = 7f;
    private boolean satellite = true;
    private boolean followMe = true;

    // overlays
    private boolean hasMe = false;
    private double meLat, meLon;
    private float meAcc = Float.NaN;
    private int meColor = Color.parseColor("#007AFF");

    public static class Pin { public double lat, lon; public String label; }
    private final List<Pin> pins = new ArrayList<>();
    private final List<double[]> track = new ArrayList<>(); // [lat,lon] polyline
    private final android.graphics.Path trackPath = new android.graphics.Path();

    // tiles
    private final LruCache<String, Bitmap> memCache;
    private final Set<String> inProgress = Collections.synchronizedSet(new HashSet<>());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private File tileDir;

    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private GestureDetector gestures;
    private ScaleGestureDetector scaleDetector;

    public TileMapView(Context c, AttributeSet a) {
        super(c, a);
        long maxKb = Runtime.getRuntime().maxMemory() / 1024;
        memCache = new LruCache<String, Bitmap>((int) (maxKb / 8)) {
            @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount() / 1024; }
        };
        tileDir = new File(c.getCacheDir(), "tiles");
        if (!tileDir.exists()) tileDir.mkdirs();
        gridPaint.setColor(Color.parseColor("#E5E5EA"));
        gridPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(dp(12));
        textPaint.setFakeBoldText(true);
        setupGestures(c);
    }

    public void setSatellite(boolean sat) { this.satellite = sat; memCache.evictAll(); invalidate(); }
    public boolean isSatellite() { return satellite; }

    public void setMyLocation(double lat, double lon, float accM, int color) {
        meLat = lat; meLon = lon; meAcc = accM; meColor = color; hasMe = true;
        if (followMe) { centerLat = lat; centerLon = lon; if (zoom < 17f) zoom = 18f; followMe = false; }
        invalidate();
    }

    public void setPins(List<Pin> newPins) {
        pins.clear();
        if (newPins != null) pins.addAll(newPins);
        invalidate();
    }

    public void setTrack(List<double[]> latlon) {
        track.clear();
        if (latlon != null) track.addAll(latlon);
        invalidate();
    }

    public void centerOnMe() {
        if (hasMe) { centerLat = meLat; centerLon = meLon; if (zoom < 17f) zoom = 18f; invalidate(); }
    }

    public void zoomBy(float d) {
        zoom = clampZoom(zoom + d);
        invalidate();
    }

    // ---- drawing ----
    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        canvas.drawColor(Color.parseColor("#DDDDE3"));

        int zInt = Math.round(zoom);
        zInt = Math.max(2, Math.min(19, zInt));
        double scale = Math.pow(2, zoom - zInt);
        double tileScreen = TILE * scale;

        double worldSize = TILE * Math.pow(2, zInt);
        double cwx = lonToWorldX(centerLon, worldSize);
        double cwy = latToWorldY(centerLat, worldSize);
        // screen = (world - center)*scale + screenCenter
        double originX = w / 2.0 - cwx * scale;
        double originY = h / 2.0 - cwy * scale;

        int n = 1 << zInt;
        int tx0 = (int) Math.floor((-originX) / tileScreen) - 1;
        int ty0 = (int) Math.floor((-originY) / tileScreen) - 1;
        int tx1 = (int) Math.ceil((w - originX) / tileScreen) + 1;
        int ty1 = (int) Math.ceil((h - originY) / tileScreen) + 1;

        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                if (ty < 0 || ty >= n) continue;
                int wtx = ((tx % n) + n) % n; // wrap horizontally
                int left = (int) Math.round(originX + tx * tileScreen);
                int top = (int) Math.round(originY + ty * tileScreen);
                int right = (int) Math.round(originX + (tx + 1) * tileScreen);
                int bottom = (int) Math.round(originY + (ty + 1) * tileScreen);
                Rect dst = new Rect(left, top, right, bottom);
                Bitmap bmp = getTile(zInt, wtx, ty);
                if (bmp != null) canvas.drawBitmap(bmp, null, dst, tilePaint);
                else canvas.drawRect(dst, gridPaint);
            }
        }

        drawOverlays(canvas, worldSize, originX, originY, scale);
        drawAttribution(canvas, w, h);
    }

    private void drawOverlays(Canvas canvas, double worldSize, double originX, double originY, double scale) {
        // trajectory polyline
        if (track.size() > 1) {
            trackPath.reset();
            for (int i = 0; i < track.size(); i++) {
                float sx = (float) (originX + lonToWorldX(track.get(i)[1], worldSize) * scale);
                float sy = (float) (originY + latToWorldY(track.get(i)[0], worldSize) * scale);
                if (i == 0) trackPath.moveTo(sx, sy); else trackPath.lineTo(sx, sy);
            }
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(4));
            strokePaint.setColor(Color.parseColor("#007AFF"));
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(trackPath, strokePaint);
        }
        // pins
        for (Pin p : pins) {
            float sx = (float) (originX + lonToWorldX(p.lon, worldSize) * scale);
            float sy = (float) (originY + latToWorldY(p.lat, worldSize) * scale);
            drawPin(canvas, sx, sy, p.label);
        }
        // my location + accuracy circle
        if (hasMe) {
            float sx = (float) (originX + lonToWorldX(meLon, worldSize) * scale);
            float sy = (float) (originY + latToWorldY(meLat, worldSize) * scale);
            if (!Float.isNaN(meAcc) && meAcc > 0) {
                double mpp = metersPerPixel(meLat, worldSize) / scale;
                float r = (float) (meAcc / mpp);
                r = Math.max(r, dp(6));
                fillPaint.setStyle(Paint.Style.FILL);
                fillPaint.setColor((meColor & 0x00FFFFFF) | 0x33000000);
                canvas.drawCircle(sx, sy, r, fillPaint);
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(dp(1.5f));
                strokePaint.setColor((meColor & 0x00FFFFFF) | 0x99000000);
                canvas.drawCircle(sx, sy, r, strokePaint);
            }
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.WHITE);
            canvas.drawCircle(sx, sy, dp(9), fillPaint);
            fillPaint.setColor(meColor);
            canvas.drawCircle(sx, sy, dp(6.5f), fillPaint);
        }
    }

    private void drawPin(Canvas canvas, float x, float y, String label) {
        float r = dp(7);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(Color.parseColor("#FF3B30"));
        // teardrop: circle + triangle
        canvas.drawCircle(x, y - dp(14), r, fillPaint);
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x - dp(5), y - dp(10));
        path.lineTo(x + dp(5), y - dp(10));
        path.lineTo(x, y);
        path.close();
        canvas.drawPath(path, fillPaint);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(2));
        strokePaint.setColor(Color.WHITE);
        canvas.drawCircle(x, y - dp(14), r, strokePaint);
        if (label != null && !label.isEmpty()) {
            textPaint.setColor(Color.WHITE);
            textPaint.setShadowLayer(dp(3), 0, 0, Color.BLACK);
            float tw = textPaint.measureText(label);
            canvas.drawText(label, x - tw / 2, y - dp(24), textPaint);
            textPaint.clearShadowLayer();
        }
    }

    private void drawAttribution(Canvas canvas, int w, int h) {
        String s = satellite ? "© Esri World Imagery" : "© OpenStreetMap";
        textPaint.setColor(Color.parseColor("#88000000"));
        textPaint.setTextSize(dp(10));
        float tw = textPaint.measureText(s);
        canvas.drawText(s, w - tw - dp(6), h - dp(6), textPaint);
        textPaint.setTextSize(dp(12));
    }

    // ---- tiles ----
    private Bitmap getTile(int z, int x, int y) {
        String key = z + "/" + x + "/" + y + (satellite ? "s" : "o");
        Bitmap b = memCache.get(key);
        if (b != null) return b;
        requestTile(z, x, y, key);
        return null;
    }

    private void requestTile(final int z, final int x, final int y, final String key) {
        if (inProgress.contains(key)) return;
        inProgress.add(key);
        pool.execute(() -> {
            try {
                File f = new File(tileDir, key.replace("/", "_") + ".png");
                Bitmap bmp = null;
                if (f.exists()) {
                    bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                }
                if (bmp == null) {
                    byte[] data = download(tileUrl(z, x, y));
                    if (data != null) {
                        bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bmp != null) {
                            try (FileOutputStream fos = new FileOutputStream(f)) {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                            } catch (Exception ignore) {}
                        }
                    }
                }
                if (bmp != null) {
                    memCache.put(key, bmp);
                    postInvalidate();
                }
            } catch (Exception ignore) {
            } finally {
                inProgress.remove(key);
            }
        });
    }

    private String tileUrl(int z, int x, int y) {
        if (satellite) {
            return "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"
                    + z + "/" + y + "/" + x;
        }
        int sub = Math.abs((x + y)) % 3;
        char s = (char) ('a' + sub);
        return "https://" + s + ".tile.openstreetmap.org/" + z + "/" + x + "/" + y + ".png";
    }

    private static byte[] download(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "GeoFotoRTK/1.0 (Android; survey)");
            c.setRequestProperty("Referer", "https://geofoto.rtk/");
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---- projection (Web Mercator) ----
    private static double lonToWorldX(double lon, double worldSize) {
        return (lon + 180.0) / 360.0 * worldSize;
    }
    private static double latToWorldY(double lat, double worldSize) {
        double s = Math.sin(Math.toRadians(lat));
        s = Math.max(-0.9999, Math.min(0.9999, s));
        return (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * worldSize;
    }
    private static double worldXToLon(double x, double worldSize) {
        return x / worldSize * 360.0 - 180.0;
    }
    private static double worldYToLat(double y, double worldSize) {
        double n = Math.PI - 2.0 * Math.PI * y / worldSize;
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
    private static double metersPerPixel(double lat, double worldSize) {
        return Math.cos(Math.toRadians(lat)) * 2 * Math.PI * R_EARTH / worldSize;
    }

    // ---- gestures ----
    private void setupGestures(Context c) {
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                panByPixels(dx, dy);
                followMe = false;
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                zoom = clampZoom(zoom + 1);
                invalidate();
                return true;
            }
            @Override public boolean onDown(MotionEvent e) { return true; }
        });
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float factor = d.getScaleFactor();
                zoom = clampZoom(zoom + (float) (Math.log(factor) / Math.log(2)));
                invalidate();
                return true;
            }
        });
    }

    private void panByPixels(float dx, float dy) {
        int zInt = Math.max(2, Math.min(19, Math.round(zoom)));
        double scale = Math.pow(2, zoom - zInt);
        double worldSize = TILE * Math.pow(2, zInt);
        double cwx = lonToWorldX(centerLon, worldSize) + dx / scale;
        double cwy = latToWorldY(centerLat, worldSize) + dy / scale;
        cwy = Math.max(0, Math.min(worldSize, cwy));
        centerLon = worldXToLon(cwx, worldSize);
        centerLat = worldYToLat(cwy, worldSize);
        invalidate();
    }

    private static float clampZoom(float z) { return Math.max(3f, Math.min(19f, z)); }

    @Override public boolean onTouchEvent(MotionEvent event) {
        boolean a = scaleDetector.onTouchEvent(event);
        boolean b = gestures.onTouchEvent(event);
        return a || b || super.onTouchEvent(event);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
}
