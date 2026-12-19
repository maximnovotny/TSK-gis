package cz.pudorys;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * 3D pohled na místnost nebo podlaží. Jedním prstem otáčení, dvěma posun a přiblížení,
 * dvojí ťuknutí = výchozí pohled, ťuknutí vybere místnost, podržení ji otevře.
 */
final class View3D extends View {
    interface Listener {
        void onRoom(Room r);

        void onOpen(Room r);
    }

    final Render3D r;
    Listener listener;
    private final ScaleGestureDetector scale;
    private final GestureDetector gestures;
    private final float density;
    private float lastX, lastY;
    /** 0 nic, 1 otáčení, 2 posun dvěma prsty, 3 čekat na zvednutí. */
    private int drag;
    private boolean fitted;

    View3D(Context c) {
        super(c);
        r = new Render3D(c);
        density = c.getResources().getDisplayMetrics().density;
        setContentDescription("3D model, otáčejte tažením prstu");
        scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                r.zoom(d.getScaleFactor());
                invalidate();
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                performClick();
                Model3D.Plan p = r.planAt(e.getX(), e.getY());
                if (listener != null) listener.onRoom(p == null ? null : p.room);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                reset();
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (drag == 2) return;
                Model3D.Plan p = r.planAt(e.getX(), e.getY());
                if (p != null && listener != null) listener.onOpen(p.room);
            }
        });
    }

    void setModel(Model3D m) {
        boolean first = r.model == null;
        r.model = m;
        if (first) fitted = false;
        invalidate();
    }

    /** Výchozí pohled na celý model. */
    void reset() {
        fitted = false;
        invalidate();
    }

    /** Pohled shora / zpět šikmo. */
    void top(boolean on) {
        r.el = on ? Render3D.TOP_EL : Render3D.DEFAULT_EL;
        r.center();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!fitted) {
            r.fit();
            fitted = true;
        }
        r.draw(c, getWidth(), getHeight());
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Ťuknutí rozpozná GestureDetector a volá performClick() v onSingleTapConfirmed. */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        gestures.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                drag = 1;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                drag = 2;
                lastX = midX(e);
                lastY = midY(e);
                break;
            case MotionEvent.ACTION_MOVE:
                if (drag == 2 && e.getPointerCount() >= 2) {
                    float mx = midX(e), my = midY(e);
                    r.pan(mx - lastX, my - lastY);
                    lastX = mx;
                    lastY = my;
                    invalidate();
                } else if (drag == 1) {
                    float dx = e.getX() - lastX, dy = e.getY() - lastY;
                    r.rotate(-dx / density * 0.45, dy / density * 0.35);
                    lastX = e.getX();
                    lastY = e.getY();
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                drag = 3; // zbylý prst už neotáčí (žádný skok)
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                drag = 0;
                break;
            default:
                break;
        }
        return true;
    }

    private static float midX(MotionEvent e) {
        return e.getPointerCount() < 2 ? e.getX() : (e.getX(0) + e.getX(1)) / 2;
    }

    private static float midY(MotionEvent e) {
        return e.getPointerCount() < 2 ? e.getY() : (e.getY(0) + e.getY(1)) / 2;
    }
}
