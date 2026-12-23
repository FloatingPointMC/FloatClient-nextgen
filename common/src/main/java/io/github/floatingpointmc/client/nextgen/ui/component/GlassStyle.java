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

/** Geometry shared by panels, controls, and the matching blur masks. */
public final class GlassStyle {
    public static final int PANEL = 16;
    public static final int CARD = 12;
    public static final int CONTROL = 8;
    public static final int SMALL = 5;

    private GlassStyle() {}

    public static float nested(float outer, float inset) {
        return Math.max(0, outer - inset);
    }

    public static float radius(float requested, float width, float height) {
        return Math.clamp(requested, 0f, Math.min(width, height) * .5f);
    }
}
