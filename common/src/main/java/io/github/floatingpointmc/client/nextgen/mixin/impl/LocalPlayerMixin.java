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

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.NoSlow;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.Step;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.SprintUtil;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LocalPlayer.class, priority = 999)
public abstract class LocalPlayerMixin extends AbstractClientPlayerMixin {
    @Shadow
    @Final
    protected Minecraft minecraft;

    @Shadow
    @Final
    public ClientPacketListener connection;

    @Shadow
    public ClientInput input;

    @Shadow
    protected abstract boolean isSprintingPossible(boolean allowedInShallowWater);

    @Shadow
    public abstract boolean isSlowDueToUsingItem();

    @Shadow
    public abstract boolean isMovingSlowly();

    @Unique
    private PreMotionEvent floatclient_nextgen$latestPreMotionEvent;

    @Inject(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D", ordinal = 0), cancellable = true)
    private void onSendingPosition(CallbackInfo ci) {
        Vec3 position = position();
        PreMotionEvent pre = new PreMotionEvent(position.x, position.y, position.z, getYRot(), getXRot(), onGround(), horizontalCollision);
        StandaloneEventAPI.getApi().call(pre);
        if (pre.canceled) ci.cancel();
        else floatclient_nextgen$latestPreMotionEvent = pre;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
    private double overrideX(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.x;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double overrideY(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.y;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
    private double overrideZ(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.z;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"))
    private float overrideYaw(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.yaw;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F"))
    private float overridePitch(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.pitch;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z"))
    private boolean overrideOnGround(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.onGround;
    }

    @Redirect(method = "sendPosition", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;horizontalCollision:Z", opcode = org.objectweb.asm.Opcodes.GETFIELD))
    private boolean overrideHorizontalCollision(LocalPlayer instance) {
        return floatclient_nextgen$latestPreMotionEvent.horizontalCollision;
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 overridePosition(LocalPlayer instance) {
        return new Vec3(floatclient_nextgen$latestPreMotionEvent.x, floatclient_nextgen$latestPreMotionEvent.y, floatclient_nextgen$latestPreMotionEvent.z);
    }

    @Inject(method = "sendPosition", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;autoJumpEnabled:Z", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void onPostMotion(CallbackInfo ci) {
        StandaloneEventAPI.getApi().call(new PostMotionEvent());
    }

    @Redirect(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void onMove(AbstractClientPlayer instance, MoverType moverType, Vec3 vec3) {
        if (!MoverType.SELF.equals(moverType)) {
            super.move(moverType, vec3);
        } else {
            MoveEvent moveEvent = new MoveEvent(vec3);
            StandaloneEventAPI.getApi().call(moveEvent);
            super.move(moverType, moveEvent.moveVector);
        }
    }

    @Inject(method = "isSlowDueToUsingItem", at = @At("RETURN"), cancellable = true)
    private void onSlow(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(cir.getReturnValueZ() && (!NoSlow.enabled || NoSlow.shouldSlow()));
    }

    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void onStartSprinting(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(FloatClientNextgen.client.getViaVersionAccessor().canStartSprinting(
                !isSprinting()
                        && input.hasForwardImpulse()
                        && isSprintingPossible(getAbilities().flying)
                        && !isSlowDueToUsingItem()
                        && (!isFallFlying() || isEyeInFluid(FluidTags.SWIMMABLE))
                        && (!isMovingSlowly() || isEyeInFluid(FluidTags.SWIMMABLE))
        ) && !SprintUtil.isStoppingSprinting());
    }

    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;sprint()Z"))
    private boolean onSprint(Input instance) {
        return SprintUtil.isClientSprinting();
    }

    @Inject(method = "shouldStopRunSprinting", at = @At("RETURN"), cancellable = true)
    private void onStopRunSprinting(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(cir.getReturnValueZ() || SprintUtil.isStoppingSprinting());
    }

    @Inject(method = "shouldStopSwimSprinting", at = @At("RETURN"), cancellable = true)
    private void onStopSwimSprinting(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(cir.getReturnValueZ() || SprintUtil.isStoppingSprinting());
    }

    @Redirect(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean onSlow(LocalPlayer instance) {
        if (NoSlow.enabled) {
            return NoSlow.shouldSlow();
        }
        return instance.isUsingItem();
    }

    @ModifyVariable(method = "onSyncedDataUpdated", at = @At(value = "STORE", ordinal = 0), name = "serverUsingItem")
    private boolean modifyServerUsingItem(boolean serverUsingItem, EntityDataAccessor<?> accessor) {
        return serverUsingItem || InteractionUtil.isUsingItem();
    }

    @Override
    public float maxUpStep() {
        return Step.enabled ? Step.height.getValue().floatValue() : super.maxUpStep();
    }
}
