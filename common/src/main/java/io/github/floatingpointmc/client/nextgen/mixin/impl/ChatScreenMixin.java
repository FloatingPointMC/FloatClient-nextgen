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

import io.github.floatingpointmc.client.nextgen.event.impl.player.ChatEvent;
import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.irc.IRCChatInput;
import io.github.floatingpointmc.client.nextgen.irc.IRCInputPolicy;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Shadow protected EditBox input;
    @Shadow private CommandSuggestions commandSuggestions;
    @Unique private double floatclient$scrollAccum;

    @Inject(method = "init", at = @At("TAIL"))
    private void floatclient$padInput(CallbackInfo ci) {
        input.setX(input.getX() + 5);
        input.setWidth(input.getWidth() - 14);
        floatclient$scrollAccum = 0.0;
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0))
    private void floatclient$inputBackground(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color) {
        if (HUD.CHAT_BACKGROUND.getValue()) {
            RenderUtil.glass(graphics, x, y - 2, right, bottom + 1, 7, MathUtil.reAlpha(Colors.PANEL, color >>> 24));
        }
    }

    @Inject(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/EditBox;setValue(Ljava/lang/String;)V"))
    private void enableIrcInput(CallbackInfo callback) {
        ((IRCChatInput) input).floatClient$enableIrcInput();
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void floatclient$scrollChat(double mouseX, double mouseY, double scrollX, double scrollY,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (scrollY != 0.0 && commandSuggestions.mouseScrolled(Math.clamp(scrollY, -1.0, 1.0))) {
            cir.setReturnValue(true);
            return;
        }
        double raw = scrollY != 0.0 ? scrollY : scrollX;
        if (raw == 0.0) {
            cir.setReturnValue(false);
            return;
        }
        double clamped = Math.clamp(raw, -1.0, 1.0);
        Minecraft mc = Minecraft.getInstance();
        double step = clamped * (mc.hasShiftDown() ? 1.0 : 7.0);
        if (floatclient$scrollAccum != 0.0 && Math.signum(step) != Math.signum(floatclient$scrollAccum)) {
            floatclient$scrollAccum = 0.0;
        }
        floatclient$scrollAccum += step;
        int lines = (int) floatclient$scrollAccum;
        if (lines != 0) {
            floatclient$scrollAccum -= lines;
            mc.gui.hud.getChat().scrollChat(lines);
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void floatclient$mediaHudClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.isLeftMouse() && HUD.handleChatClick(event.x(), event.y())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void onChat(String msg, boolean addToRecent, CallbackInfo ci) {
        if (((IRCChatInput) input).floatClient$inputRejected()) {
            ci.cancel();
            if (addToRecent && IRCInputPolicy.allowChatHistory(msg)) {
                Minecraft.getInstance().gui.hud.getChat().addRecentChat(msg);
            }
            return;
        }
        ChatEvent event = new ChatEvent(msg);
        StandaloneEventAPI.getApi().call(event);
        if (event.canceled) {
            ci.cancel();
            if (addToRecent && event.addToHistory && IRCInputPolicy.allowChatHistory(msg)) {
                Minecraft.getInstance().gui.hud.getChat().addRecentChat(msg);
            }
        }
    }
}
