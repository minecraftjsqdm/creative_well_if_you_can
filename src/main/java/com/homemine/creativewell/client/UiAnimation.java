package com.homemine.creativewell.client;

import net.minecraft.util.Mth;

/** Small clock-based easing helpers shared by the hand-drawn parts of the picker. */
final class UiAnimation {
    static final long FAST = 100L;
    static final long NORMAL = 150L;
    static final long SLOW = 220L;

    private UiAnimation() {
    }

    /** Linear 0..1 progress of an animation that started at {@code start} and lasts {@code duration} ms. */
    static float progress(long start, long duration, long now) {
        if (start <= 0L) {
            return 1F;
        }
        if (duration <= 0L) {
            return 1F;
        }
        return Mth.clamp((float) (now - start) / (float) duration, 0F, 1F);
    }

    static float easeOutCubic(float t) {
        float inv = 1F - t;
        return 1F - inv * inv * inv;
    }

    static float easeOutQuad(float t) {
        return 1F - (1F - t) * (1F - t);
    }

    static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    /** Blends two ARGB colours, including their alpha channels. */
    static int lerpColor(int from, int to, float t) {
        t = Mth.clamp(t, 0F, 1F);
        int a = (int) Mth.lerp(t, (from >>> 24) & 0xFF, (to >>> 24) & 0xFF);
        int r = (int) Mth.lerp(t, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int g = (int) Mth.lerp(t, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = (int) Mth.lerp(t, from & 0xFF, to & 0xFF);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Multiplies the alpha channel of an ARGB colour. */
    static int withAlpha(int color, float alpha) {
        int a = (int) Mth.clamp(((color >>> 24) & 0xFF) * alpha, 0F, 255F);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** Frame-rate independent approach of a value towards its target. */
    static float smoothTowards(float current, float target, long now, long last, float millisPerUnit) {
        long delta = Math.max(0L, Math.min(100L, now - last));
        if (delta == 0L) {
            return current;
        }
        float factor = 1F - (float) Math.exp(-delta / millisPerUnit);
        float next = current + (target - current) * factor;
        if (Math.abs(target - next) < 0.0005F) {
            return target;
        }
        return next;
    }
}
