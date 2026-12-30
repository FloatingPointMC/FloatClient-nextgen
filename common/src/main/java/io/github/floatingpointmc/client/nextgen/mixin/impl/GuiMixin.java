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

import io.github.floatingpointmc.client.nextgen.module.impl.movement.InvMove;
import io.github.floatingpointmc.client.nextgen.ui.mainmenu.FloatTitleScreen;
import io.github.floatingpointmc.client.nextgen.ui.multiplayer.FloatDisconnectedScreen;
import io.github.floatingpointmc.client.nextgen.ui.multiplayer.FloatMultiplayerScreen;
import io.github.floatingpointmc.client.nextgen.ui.viaversion.FloatViaVersionScreen;
import io.github.floatingpointmc.client.nextgen.ui.world.FloatSelectWorldScreen;
import io.github.floatingpointmc.client.nextgen.util.io.KeyboardUtil;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Gui.class)
public class GuiMixin {
    @ModifyVariable(method = "setScreen", argsOnly = true, at = @At("HEAD"), name = "newScreen")
    private Screen onScreenSet(Screen newScreen) {
        if (newScreen instanceof TitleScreen titleScreen) return new FloatTitleScreen(titleScreen.fading);
        if (newScreen != null && newScreen.getClass() == SelectWorldScreen.class) {
            return new FloatSelectWorldScreen(new FloatTitleScreen(false));
        }
        if (newScreen != null && newScreen.getClass() == JoinMultiplayerScreen.class) {
            return new FloatMultiplayerScreen(new FloatTitleScreen(false));
        }
        if (newScreen != null && newScreen.getClass() == DisconnectedScreen.class) {
            var accessor = (DisconnectedScreenAccessor) newScreen;
            return new FloatDisconnectedScreen(accessor.floatclient$getParent(), newScreen.getTitle(),
                    accessor.floatclient$getDetails(), accessor.floatclient$getButtonText());
        }
        if (newScreen != null && newScreen.getClass().getName().equals("com.viaversion.viafabricplus.screen.impl.ProtocolSelectionScreen")) {
            return new FloatViaVersionScreen(Minecraft.getInstance().gui.screen());
        }
        return newScreen;
    }

    @Redirect(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V"))
    private void releaseAll() {
        if (InvMove.enabled && Minecraft.getInstance().level != null && Minecraft.getInstance().gui.screen() != null && !(Minecraft.getInstance().gui.screen() instanceof ChatScreen))  {
            for (KeyMapping keyMapping : KeyMapping.ALL.values()) {
                if (KeyboardUtil.movementKeys.get().contains(keyMapping)) {
                    if (keyMapping == Minecraft.getInstance().options.keyJump) {
                        if (InvMove.jump.getValue()) continue;
                    } else if (keyMapping == Minecraft.getInstance().options.keyShift) {
                        if (InvMove.sneak.getValue()) continue;
                    } else continue;
                }
                keyMapping.release();
            }
            return;
        }
        KeyMapping.releaseAll();
    }

    @ModifyVariable(method = "setScreen", at = @At(value = "STORE", ordinal = 0), name = "newScreen", argsOnly = true)
    private Screen storeScreen(Screen newScreen) {
        return new FloatTitleScreen(false);
    }
}
