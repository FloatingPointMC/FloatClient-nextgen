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

import com.mojang.authlib.services.ProfileResult;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.FloatMetadataResources;
import io.github.floatingpointmc.client.nextgen.account.UserWrapper;
import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.module.impl.render.Animation;
import io.github.floatingpointmc.client.nextgen.util.io.KeyboardUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;

    @Inject(method = "tick", at = @At("HEAD"))
    private void tick(CallbackInfo ci) {
        IRCGame.tick();
        StandaloneEventAPI.getApi().call(new TickEvent());
    }

    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void onKey(CallbackInfo ci) {
        while (!KeyboardUtil.KEY_BUFFER.isEmpty()) {
            InputConstants.Key key = KeyboardUtil.KEY_BUFFER.poll();
            assert key != null;
            KeyEvent e = new KeyEvent(key.getValue());
            StandaloneEventAPI.getApi().call(e);
            if (e.canceled) {
                for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
                    if (mapping.matches(key)) {
                        mapping.release();
                    }
                }
                ci.cancel();
            }
        }
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;setIcon(Lnet/minecraft/server/packs/PackMetadataResources;Lcom/mojang/blaze3d/platform/IconSet;)V"), index = 0)
    private PackMetadataResources onIcon(PackMetadataResources resources) {
        return new FloatMetadataResources();
    }

    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/main/GameConfig$UserData;user:Lnet/minecraft/client/User;", opcode = Opcodes.GETFIELD))
    private User wrapUser(GameConfig.UserData instance) {
        UserWrapper.set(instance.user);
        return new UserWrapper();
    }

    @Redirect(method = "isNameBanned", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;profileFuture:Ljava/util/concurrent/CompletableFuture;", opcode = Opcodes.GETFIELD))
    private CompletableFuture<ProfileResult> isNameBanned(Minecraft mc) {
        return UserWrapper.getProfileFuture();
    }

    @Redirect(method = "getProfileResult", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;profileFuture:Ljava/util/concurrent/CompletableFuture;", opcode = Opcodes.GETFIELD))
    private CompletableFuture<ProfileResult> getProfileResult(Minecraft mc) {
        return UserWrapper.getProfileFuture();
    }

    @Redirect(method = "getGameProfile", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;profileFuture:Ljava/util/concurrent/CompletableFuture;", opcode = Opcodes.GETFIELD))
    private CompletableFuture<ProfileResult> getGameProfile(Minecraft mc) {
        return UserWrapper.getProfileFuture();
    }

    @ModifyArg(method = "createTitle", at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;<init>(Ljava/lang/String;)V"))
    private String onTitle(String str) {
        return "Float-Nextgen %s | %s".formatted(FloatClientNextgen.VERSION, str);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void onClose(CallbackInfo ci) {
        FloatClientNextgen.shutdown();
    }

    @Inject(method = "emergencySave", at = @At("HEAD"))
    private void onEmergencySave(CallbackInfo ci) {
        FloatClientNextgen.shutdown();
    }

    @Redirect(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 2))
    private boolean shouldCancelUsingItem(KeyMapping instance) {
        return instance.isDown() || InteractionUtil.isUsingItem();
    }

    @Inject(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;itemUsed(Lnet/minecraft/world/InteractionHand;)V", ordinal = 1), cancellable = true)
    private void onRenderUseItem(CallbackInfo ci) {
        assert player != null;
        if (Animation.oldBlocking.getValue() && player.getUseItem().has(DataComponents.BLOCKS_ATTACKS) && !player.getUseItem().is(Items.SHIELD)) {
            ci.cancel();
        }
    }
}
