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

import io.github.floatingpointmc.client.nextgen.irc.IRCChatInput;
import io.github.floatingpointmc.client.nextgen.irc.IRCInputPolicy;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EditBoxMixin implements IRCChatInput {
    @Shadow private int maxLength;
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow private String value;
    @Unique private int floatClient$chatLimit;
    @Unique private boolean floatClient$rejected;

    @Override
    public void floatClient$enableIrcInput() {
        floatClient$chatLimit = maxLength;
    }

    @Override
    public boolean floatClient$inputRejected() {
        return floatClient$rejected;
    }

    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void onInsert(String input, CallbackInfo callback) {
        if (floatClient$chatLimit == 0) return;
        int start = Math.min(cursorPos, highlightPos);
        int end = Math.max(cursorPos, highlightPos);
        floatClient$checkInput(value.substring(0, start) + input + value.substring(end), callback);
    }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void onSetValue(String value, CallbackInfo callback) {
        if (floatClient$chatLimit != 0) floatClient$checkInput(value, callback);
    }

    @Unique
    private void floatClient$checkInput(String next, CallbackInfo callback) {
        boolean irc = IRCInputPolicy.isIrcCommand(next);
        if (irc && !IRCInputPolicy.isValidIrcEditInput(next)) {
            floatClient$rejected = true;
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("irc.error.input")), "IRC");
            callback.cancel();
            return;
        }
        maxLength = irc ? IRCInputPolicy.IRC_EDIT_MAX_LENGTH : floatClient$chatLimit;
    }

    @Inject(method = "onValueChange", at = @At("HEAD"))
    private void onEdit(String value, CallbackInfo callback) {
        floatClient$rejected = false;
        if (floatClient$chatLimit != 0 && !IRCInputPolicy.isIrcCommand(value)) {
            maxLength = floatClient$chatLimit;
        }
    }
}
