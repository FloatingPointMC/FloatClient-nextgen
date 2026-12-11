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

import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.InvMove;
import io.github.floatingpointmc.client.nextgen.util.io.KeyboardUtil;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
    @ModifyVariable(method = "keyPress", at = @At(value = "STORE"), name = "handlesGameInput")
    private boolean onHandleKey(boolean handlesGameInput, final long handle, final @KeyEvent.Action int action, final KeyEvent event) {
        if (InvMove.enabled && Minecraft.getInstance().level != null && Minecraft.getInstance().gui.screen() != null && !(Minecraft.getInstance().gui.screen() instanceof ChatScreen)) {
            List<KeyMapping> keyMappings = KeyMapping.MAP.get(InputConstants.getKey(event));
            if (keyMappings == null) return handlesGameInput;
            for (KeyMapping keyMapping : keyMappings) {
                if (KeyboardUtil.movementKeys.get().contains(keyMapping)) {
                    if (KeyboardUtil.movementKeys.get().contains(keyMapping)) {
                        if (keyMapping == Minecraft.getInstance().options.keyJump) {
                            if (InvMove.jump.getValue()) return true;
                        } else if (keyMapping == Minecraft.getInstance().options.keyShift) {
                            if (InvMove.sneak.getValue()) return true;
                        } else return true;
                    }
                }
            }
        }
        return handlesGameInput;
    }
}
