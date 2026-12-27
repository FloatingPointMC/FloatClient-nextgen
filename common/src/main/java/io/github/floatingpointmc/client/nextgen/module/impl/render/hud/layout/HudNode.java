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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout;

import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface HudNode {
    String id();

    String displayName();

    @Nullable HudLayout parent();

    void setParent(@Nullable HudLayout parent);

    LayoutParams layoutParams();

    boolean isEnabled();

    void setEnabled(boolean enabled);

    boolean isVisibleNow(HudContext ctx);

    Rect bounds();

    void measure(HudContext ctx, float maxWidth, float maxHeight);

    float measuredWidth();

    float measuredHeight();

    void layout(HudContext ctx, float x, float y, float width, float height);

    void collectMasks(HudContext ctx, List<OperationRenderState> masks);

    void render(HudContext ctx);

    default boolean mouseClicked(HudContext ctx, double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean isContainer() {
        return false;
    }
}
