package com.skyblockmod.nexus;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.Random;

/** Fixed-size screen-space motes. No world entities, textures or per-frame allocations. */
final class AmbientParticles {
    static final int MAX_PARTICLES = 64;
    private final double[] x = new double[MAX_PARTICLES];
    private final double[] y = new double[MAX_PARTICLES];
    private final double[] speed = new double[MAX_PARTICLES];
    private final double[] drift = new double[MAX_PARTICLES];
    private final double[] phase = new double[MAX_PARTICLES];
    private final double[] size = new double[MAX_PARTICLES];
    private double clock;
    private Nexus.Theme cachedTheme;
    private int color;

    AmbientParticles() {
        Random random = new Random(0x4E45585553L);
        for (int i = 0; i < MAX_PARTICLES; i++) {
            x[i] = random.nextDouble();
            y[i] = random.nextDouble();
            speed[i] = .45 + random.nextDouble() * .8;
            drift[i] = (random.nextDouble() - .5) * .55;
            phase[i] = random.nextDouble();
            size[i] = .65 + random.nextDouble() * .65;
        }
    }

    /** At most one fill per visible particle; clipping is done without a scissor or extra pass. */
    void render(GuiGraphicsExtractor g, int l, int top, int r, int b,
                Nexus.Theme t, int background, double elapsed) {
        int w = r - l, h = b - top;
        if (!t.particlesEnabled || t.particleCount <= 0 || t.particleOpacity <= 0 || w < 4 || h < 4) return;
        int count = Math.min(MAX_PARTICLES, t.particleCount);
        double dt = Math.max(0, Math.min(.05, elapsed));
        clock = wrap(clock + dt * .13);
        if (cachedTheme != t) {
            color = Nexus.color(t.particleColor);
            cachedTheme = t;
        }
        // Smaller preview panels get the same relative motion at a reduced speed.
        double step = dt * t.particleSpeed / Math.max(180.0, h);
        for (int i = 0; i < count; i++) {
            x[i] = wrap(x[i] + step * drift[i]);
            y[i] = wrap(y[i] - step * speed[i]);
            double edgeFade = Math.min(1, Math.min(Math.min(x[i], 1-x[i]), Math.min(y[i], 1-y[i])) * 12);
            double pulse = .45 + .55 * (1 - Math.abs(2 * wrap(clock + phase[i]) - 1));
            double strength = t.particleOpacity * edgeFade * pulse;
            if (strength < .015) continue;
            int px = l + (int)(x[i] * w), py = top + (int)(y[i] * h);
            int side = Math.max(1, (int)Math.round(t.particleSize * size[i]));
            // Use opaque pre-mixed colors for consistent subdued contrast with the theme.
            g.fill(px, py, Math.min(r, px+side), Math.min(b, py+side), NexusScreen.mix(background, color, strength));
        }
    }

    private static double wrap(double x) { return x - Math.floor(x); }
}
