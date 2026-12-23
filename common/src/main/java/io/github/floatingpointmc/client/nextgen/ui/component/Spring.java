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

package io.github.floatingpointmc.client.nextgen.ui.component;

/** Analytic critically damped spring. Retarget without discarding the current velocity. */
public final class Spring {
    private float value, velocity;
    private long last = System.nanoTime();

    public Spring(float initial) {
        value = initial;
    }

    public float approach(float target) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) * 1e-9f);
        last = now;
        float omega = 26f;
        float delta = value - target;
        float slope = velocity + omega * delta;
        float decay = (float) Math.exp(-omega * dt);
        value = target + (delta + slope * dt) * decay;
        velocity = (velocity - omega * slope * dt) * decay;
        return value;
    }
}
