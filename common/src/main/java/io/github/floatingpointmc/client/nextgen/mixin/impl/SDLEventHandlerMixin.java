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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.SDLEventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.sdl.SDL_MouseWheelEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SDLEventHandler.class)
public abstract class SDLEventHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @SuppressWarnings("all")
    @ModifyExpressionValue(method = "handleMouseWheelEvent", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/sdl/SDL_Event;wheel()Lorg/lwjgl/sdl/SDL_MouseWheelEvent;"))
    private SDL_MouseWheelEvent floatclient$preserveChatScroll(SDL_MouseWheelEvent wheel) {
        // ViaFabricPlus can defer screen input until the next tick, after SDL reuses the event buffer.
        // You did really good.
        if (minecraft.gui.screen() instanceof ChatScreen) return SDL_MouseWheelEvent.create().set(wheel);
        return wheel;
    }
}
