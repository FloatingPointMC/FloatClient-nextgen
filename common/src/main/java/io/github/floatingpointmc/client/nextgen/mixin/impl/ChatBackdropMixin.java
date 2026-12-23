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

package io.github.floatingpointmc.client.nextgen.mixin.impl;

import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Both graphics adapters are created once per chat draw. The click-only adapter stays untouched.
@Mixin(targets = {
        "net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess",
        "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"
})
public abstract class ChatBackdropMixin {
    @Unique private static final int floatclient$padding = 3;
    @Shadow(remap = false) @Final private GuiGraphicsExtractor graphics;
    @Unique private boolean floatclient$first = true;
    @Unique private int floatclient$top;
    @Unique private int floatclient$bottom;
    @Unique private int floatclient$right;
    @Unique private int floatclient$alpha;

    @Inject(method = "fill", at = @At("HEAD"), cancellable = true)
    private void floatclient$collect(int x, int y, int right, int bottom, int color, CallbackInfo ci) {
        // Only full-width backgrounds start left of the text and cross its origin.
        // The trust strip ends at -2 and the scroll bar starts to the right.
        if (x >= 0 || right <= 0) return;
        ci.cancel();
        int alpha = color >>> 24;
        if (!HUD.CHAT_BACKGROUND.getValue() || alpha == 0) return;
        if (x != -4) {
            // Queue and restricted-chat prompts sit outside the message stack.
            graphics.fill(x, y, right, bottom, MathUtil.reAlpha(Colors.PANEL, alpha));
            return;
        }

        // Vanilla visits backgrounds from top to bottom, then emits text. Batch
        // adjacent rows at equal opacity, keeping the original fade of older lines.
        if (floatclient$alpha != alpha || floatclient$bottom != y || floatclient$right != right) {
            floatclient$flush(false);
            // Only pad the outside of the stack, never the seams between fading rows.
            floatclient$top = floatclient$first ? y - floatclient$padding : y;
            floatclient$right = right;
            floatclient$alpha = alpha;
        }
        floatclient$bottom = bottom;
    }

    @Inject(method = "handleMessage", at = @At("HEAD"))
    private void floatclient$beforeText(int y, float opacity, FormattedCharSequence text,
                                        CallbackInfoReturnable<Boolean> cir) {
        floatclient$flush(true);
    }

    @Unique
    private void floatclient$flush(boolean last) {
        if (floatclient$alpha == 0) return;
        int tint = MathUtil.reAlpha(Colors.PANEL, floatclient$alpha);
        int bottom = floatclient$bottom + (last ? floatclient$padding : 0);
        var group = RenderUtil.roundedRows(graphics, -3, floatclient$top, floatclient$right - 2,
                bottom, floatclient$first ? 4 : 0, last ? 4 : 0, tint);
        if (group != null) group.submit(graphics);
        floatclient$first = false;
        floatclient$alpha = 0;
    }
}
