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

package io.github.floatingpointmc.client.nextgen.ui.blur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;

public final class LiquidGlassEffect implements AutoCloseable {
    private static final FullscreenPass COPY = new FullscreenPass("liquid_glass_copy", ColorTargetState.DEFAULT, false);
    private static final FullscreenPass REFRACT = new FullscreenPass("liquid_glass_refract",
            new ColorTargetState(BlendFunction.TRANSLUCENT), true);

    private final EffectTarget capture = new EffectTarget("Float liquid glass mask");
    private final EffectTarget scene = new EffectTarget("Float liquid glass scene");

    public RenderTarget begin(RenderTarget main) {
        var target = capture.size(main.width, main.height);
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), FullscreenPass.TRANSPARENT);
        return target;
    }

    public void render(RenderTarget main, RenderTarget captured, float refractPx, float dispersion) {
        var copy = scene.size(main.width, main.height);
        COPY.draw(main, copy, null, false, 0f, 0f, 0f, 0f);
        REFRACT.draw(copy, main, captured, true, refractPx, dispersion, 1f / main.width, 1f / main.height);
    }

    @Override
    public void close() {
        capture.close();
        scene.close();
    }
}
