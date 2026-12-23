/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.util.container;

import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public final class Easing<T extends Number> {
    private final long startTime;
    private final Function<Long, T> function;
    private final long duration;
    private final T target;

    private Easing(long startTime, long duration, T target, Function<Long, T> function) {
        this.startTime = startTime;
        this.function = function;
        this.duration = duration;
        this.target = target;
    }

    public static @NotNull Easing<Integer> linear(int start, int target, long duration) {
        long currentTime = System.currentTimeMillis();
        int step = target - start;
        return new Easing<>(currentTime, duration, target, elapsedTime -> Math.round(((float) elapsedTime / duration) * step + start));
    }

    public static @NotNull Easing<Float> linear(float start, float target, long duration) {
        long currentTime = System.currentTimeMillis();
        float step = target - start;
        return new Easing<>(currentTime, duration, target, elapsedTime -> ((float) elapsedTime / duration) * step + start);
    }

    public static @NotNull Easing<Float> cubicBezier(float start, float target, int duration, float x1, float y1, float x2, float y2) {
        long currentTime = System.currentTimeMillis();

        return new Easing<>(currentTime, duration, target, elapsedTime -> {
            float x = (float) elapsedTime / duration;
            if (x >= 1.0f) return target;
            if (x <= 0.0f) return start;
            float progress = bezierProgress(x, x1, y1, x2, y2);
            return start + progress * (target - start);
        });
    }

    public static @NotNull Easing<Integer> easeOutQuad(int start, int target, int duration) {
        long currentTime = System.currentTimeMillis();
        return new Easing<>(currentTime, duration, target, elapsedTime -> Math.round((1 - (1 - (float) elapsedTime / duration) * (1 - (float) elapsedTime / duration)) * (target - start) + start));
    }

    public static @NotNull Easing<Integer> cubicBezier(int start, int target, int duration, float x1, float y1, float x2, float y2) {
        long currentTime = System.currentTimeMillis();

        return new Easing<>(currentTime, duration, target, elapsedTime -> {
            float x = (float) elapsedTime / duration;
            if (x >= 1.0f) return target;
            if (x <= 0.0f) return start;
            float progress = bezierProgress(x, x1, y1, x2, y2);
            return Math.round(start + progress * (target - start));
        });
    }

    public static @NotNull Easing<Integer> done(int value) {
        long currentTime = System.currentTimeMillis();
        return new Easing<>(currentTime, 0, value, elapsedTime -> value);
    }

    public static @NotNull Easing<Float> done(float value) {
        long currentTime = System.currentTimeMillis();
        return new Easing<>(currentTime, 0, value, elapsedTime -> value);
    }

    public T calculate() {
        long elapsed = System.currentTimeMillis() - startTime;
        if (duration <= 0 || elapsed >= duration) {
            return target;
        }
        return function.apply(elapsed);
    }

    public boolean isDone() {
        return duration <= 0 || System.currentTimeMillis() - startTime >= duration;
    }

    public static float bezierProgress(float x, float x1, float y1, float x2, float y2) {
        if (x <= 0.0f) return 0.0f;
        if (x >= 1.0f) return 1.0f;
        return Math.clamp(calcBezier(getBezierTForX(x, x1, x2), y1, y2), 0.0f, 1.0f);
    }

    private static float calcBezier(float t, float p1, float p2) {
        return 3.0f * (1.0f - t) * (1.0f - t) * t * p1
                + 3.0f * (1.0f - t) * t * t * p2
                + t * t * t;
    }

    private static float getSlope(float t, float p1, float p2) {
        return 3.0f * (1.0f - t) * (1.0f - t) * p1
                + 6.0f * (1.0f - t) * t * (p2 - p1)
                + 3.0f * t * t * (1.0f - p2);
    }

    private static float getBezierTForX(float percentageX, float x1, float x2) {
        float lo = 0.0f, hi = 1.0f;
        float t = percentageX;
        for (int i = 0; i < 12; i++) {
            float err = calcBezier(t, x1, x2) - percentageX;
            if (Math.abs(err) < 1e-6f) break;
            if (err < 0.0f) lo = t;
            else hi = t;
            float slope = getSlope(t, x1, x2);
            float next = slope > 1e-6f ? t - err / slope : Float.NaN;
            if (Float.isFinite(next) && next > lo && next < hi) {
                t = next;
            } else {
                t = 0.5f * (lo + hi);
            }
        }
        return Math.clamp(t, 0.0f, 1.0f);
    }
}