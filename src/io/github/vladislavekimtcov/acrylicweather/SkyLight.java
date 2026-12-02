package io.github.vladislavekimtcov.acrylicweather;

import java.util.Arrays;

/**
 * Coarse screen-space sky brightness map and adaptive contrast curves for translucent cards and
 * bare text. Pure Java (no Android imports) so host tests can verify every threshold directly.
 */
final class SkyLight {
    static final int GRID_W = 24, GRID_H = 14;
    static final int TEXT_LIGHT = 0, TEXT_SHADOW = 1, TEXT_DARK = 2;

    static final class Stats {
        final float min, p25, mean, max, effective;

        Stats(float min, float p25, float mean, float max) {
            this.min = min;
            this.p25 = p25;
            this.mean = mean;
            this.max = max;
            this.effective = 0.45f * mean + 0.55f * max;
        }
    }

    private final float[] cells = new float[GRID_W * GRID_H];
    private final float[] scratch = new float[GRID_W * GRID_H];
    private boolean ready;

    boolean isReady() {
        return ready;
    }

    void setGrid(float[] grid) {
        if (grid == null || grid.length < cells.length) return;
        System.arraycopy(grid, 0, cells, 0, cells.length);
        ready = true;
    }

    /** Populates the grid from a two-colour vertical gradient (used while the veil is showing). */
    void setGradient(int topColor, int bottomColor) {
        for (int r = 0; r < GRID_H; r++) {
            float l = luma(lerpColor(topColor, bottomColor, (r + 0.5f) / GRID_H));
            int row = r * GRID_W;
            for (int c = 0; c < GRID_W; c++) cells[row + c] = l;
        }
        ready = true;
    }

    /** Samples cells overlapping normalized screen rectangle [nx0..nx1, ny0..ny1]. */
    Stats measure(float nx0, float ny0, float nx1, float ny1) {
        if (!ready) return new Stats(0f, 0f, 0f, 0f);
        int c0 = clampInt((int) Math.floor(nx0 * GRID_W), 0, GRID_W - 1);
        int c1 = clampInt((int) Math.ceil(nx1 * GRID_W) - 1, c0, GRID_W - 1);
        int r0 = clampInt((int) Math.floor(ny0 * GRID_H), 0, GRID_H - 1);
        int r1 = clampInt((int) Math.ceil(ny1 * GRID_H) - 1, r0, GRID_H - 1);
        int n = 0;
        float sum = 0f, min = 1f, max = 0f;
        for (int r = r0; r <= r1; r++) {
            int base = r * GRID_W;
            for (int c = c0; c <= c1; c++) {
                float v = cells[base + c];
                scratch[n++] = v;
                sum += v;
                if (v < min) min = v;
                if (v > max) max = v;
            }
        }
        if (n == 0) return new Stats(0f, 0f, 0f, 0f);
        Arrays.sort(scratch, 0, n);
        return new Stats(min, scratch[n / 4], sum / n, max);
    }

    /**
     * Translucent card fill adapted to the sky luminance behind it: preserves the classic light
     * frosted focus highlight on dark/medium skies, and smoothly shifts to smoked dark acrylic over
     * bright skies (e.g. dusk sun glow, snow, clear-day sun) so white text stays crisp.
     */
    static int glassFill(float luma, boolean focused, boolean current) {
        float l = clamp01(luma);
        if (focused) {
            if (l <= 0.38f) return 0x52FFFFFF;
            if (l <= 0.55f) return lerpColor(0x52FFFFFF, 0x2EFFFFFF, (l - 0.38f) / 0.17f);
            float t = smoothstep((l - 0.55f) / 0.22f);
            return lerpColor(0x2EFFFFFF, 0xAD0A1220, t);
        }
        if (current) {
            if (l <= 0.38f) return 0x38FFFFFF;
            if (l <= 0.50f) return lerpColor(0x38FFFFFF, 0x24FFFFFF, (l - 0.38f) / 0.12f);
            float t = smoothstep((l - 0.50f) / 0.24f);
            return lerpColor(0x24FFFFFF, 0x8A101C30, t);
        }
        if (l <= 0.40f) return 0x33000000;
        return lerpColor(0x33000000, 0x8E060A14, clamp01((l - 0.40f) / 0.52f));
    }

    /** Resting tile border: slightly crisper when darkened over bright sky. */
    static int glassBorder(float luma, boolean current) {
        float l = clamp01(luma);
        if (current) return l <= 0.50f ? 0x59FFFFFF : lerpColor(0x59FFFFFF, 0x78FFFFFF, clamp01((l - 0.50f) / 0.25f));
        return l <= 0.45f ? 0x1FFFFFFF : lerpColor(0x1FFFFFFF, 0x38FFFFFF, clamp01((l - 0.45f) / 0.35f));
    }

    /** Subtle dark outer hairline around a focused tile's white border when the sky itself is bright. */
    static int focusedOuterHairline(float luma) {
        float t = clamp01((luma - 0.60f) / 0.25f);
        int a = Math.round(t * 0.38f * 255f);
        return a << 24;
    }

    /** Contrast strategy for bare text drawn directly on the sky (outside Glass cards). */
    static int bareTextMode(Stats s) {
        if (s.min >= 0.48f && s.p25 > 0.58f && s.mean > 0.66f) return TEXT_DARK;
        if (s.max > 0.70f) return TEXT_SHADOW;
        return TEXT_LIGHT;
    }

    static float bareTextShadowAlpha(Stats s) {
        return clamp01((s.max - 0.68f) / 0.22f) * 0.85f;
    }

    static int darkInkFor(int baseColor) {
        int a = baseColor >>> 24;
        if (a >= 0xF0) return 0xEB101620;
        if (a >= 0xB0) return 0xC0101620;
        return 0x8F101620;
    }

    static float luma(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
    }

    static int lerpColor(int a, int b, float t) {
        t = clamp01(t);
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24)
                | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private static float smoothstep(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
