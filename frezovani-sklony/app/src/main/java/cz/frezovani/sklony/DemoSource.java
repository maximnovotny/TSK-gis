package cz.frezovani.sklony;

import java.util.Random;

/**
 * Simulace lati na zkoušku bez hardwaru: lať se zvedne, přenese (neklidné hodnoty)
 * a položí (ustálená hodnota kolem 2,5 %). Každé položení jiný sklon.
 */
final class DemoSource extends SlopeSource {
    private final Random rnd = new Random();
    private final Runnable tick = this::tick;
    private long phaseStart;
    private boolean lying;
    private double target = 2.5;
    private double hold = 6000;

    DemoSource(Listener l) {
        super(l);
    }

    @Override
    String tag() {
        return "DEMO";
    }

    @Override
    void start() {
        running = true;
        phaseStart = System.currentTimeMillis();
        lying = true;
        postState(ST_RUNNING, "Demo – simulace lati");
        postDetail("Demo: hodnoty nejsou skutečné");
        main.post(tick);
    }

    @Override
    void stop() {
        running = false;
        main.removeCallbacks(tick);
    }

    private void tick() {
        if (!running) return;
        long now = System.currentTimeMillis();
        long t = now - phaseStart;
        if (lying && t > hold) {
            lying = false;
            phaseStart = now;
        } else if (!lying && t > 2500) {
            lying = true;
            phaseStart = now;
            hold = 4000 + rnd.nextInt(5000);
            // Pomalé změny sklonu podél úseku, občas zlom.
            target += rnd.nextGaussian() * 0.25;
            if (rnd.nextInt(8) == 0) target += rnd.nextBoolean() ? 1 : -1;
            target = Math.max(-4, Math.min(6, target));
        }
        double pct = lying ? target + rnd.nextGaussian() * 0.015
                : target + Math.sin(t / 180.0) * 4 + rnd.nextGaussian() * 0.8;
        listener.onAngle(Units.pctToDeg(pct));
        main.postDelayed(tick, 50);
    }
}
