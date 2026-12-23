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
import io.github.floatingpointmc.client.nextgen.irc.IRCChatInput;
import io.github.floatingpointmc.client.nextgen.irc.IRCInputPolicy;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Shadow protected EditBox input;

    @Inject(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/EditBox;setValue(Ljava/lang/String;)V"))
    private void enableIrcInput(CallbackInfo callback) {
        ((IRCChatInput) input).floatClient$enableIrcInput();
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
