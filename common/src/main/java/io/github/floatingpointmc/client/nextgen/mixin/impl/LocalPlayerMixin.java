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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin extends AbstractClientPlayerMixin {
    @Shadow
    @Final
    protected Minecraft minecraft;

    @Shadow
    protected abstract void sendIsSprintingIfNeeded();

    @Shadow
    protected abstract boolean isControlledCamera();

    @Shadow
    private double xLast;

    @Shadow
    private double yLast;

    @Shadow
    private double zLast;

    @Shadow
    private float yRotLast;

    @Shadow
    private float xRotLast;

    @Shadow
    private int positionReminder;

    @Shadow
    @Final
    public ClientPacketListener connection;

    @Shadow
    private boolean lastOnGround;

    @Shadow
    private boolean lastHorizontalCollision;

    @Shadow
    private boolean autoJumpEnabled;

    /**
     * @author FloatingPoint-MC
     * @reason Injecting {@code PreMotionEvent}
     */
    @Overwrite
    public void sendPosition() {
        this.sendIsSprintingIfNeeded();
        if (this.isControlledCamera()) {
            Vec3 position = position();
            PreMotionEvent event = new PreMotionEvent(position.x, position.y, position.z, getYRot(), getXRot(), onGround(), horizontalCollision);
            StandaloneEventAPI.getApi().call(event);
            if (event.canceled) return;
            Vec3 newPosition = new Vec3(event.x, event.y, event.z);
            double deltaX = event.x - xLast;
            double deltaY = event.y - yLast;
            double deltaZ = event.z - zLast;
            double deltaYRot = event.yaw - yRotLast;
            double deltaXRot = event.pitch - xRotLast;
            ++positionReminder;
            boolean move = Mth.lengthSquared(deltaX, deltaY, deltaZ) > Mth.square(2.0E-4) || positionReminder >= 20;
            boolean rot = deltaYRot != (double) 0.0F || deltaXRot != (double) 0.0F;
            if (move && rot) {
                connection.send(new ServerboundMovePlayerPacket.PosRot(newPosition, event.yaw, event.pitch, event.onGround, event.horizontalCollision));
            } else if (move) {
                connection.send(new ServerboundMovePlayerPacket.Pos(newPosition, event.onGround, event.horizontalCollision));
            } else if (rot) {
                connection.send(new ServerboundMovePlayerPacket.Rot(event.yaw, event.pitch, event.onGround, event.horizontalCollision));
            } else if (lastOnGround != event.onGround || lastHorizontalCollision != event.horizontalCollision) {
                connection.send(new ServerboundMovePlayerPacket.StatusOnly(event.onGround, event.horizontalCollision));
            }

            if (move) {
                xLast = event.x;
                yLast = event.y;
                zLast = event.z;
                positionReminder = 0;
            }

            if (rot) {
                yRotLast = event.yaw;
                xRotLast = event.pitch;
            }

            lastOnGround = event.onGround;
            lastHorizontalCollision = event.horizontalCollision;
            autoJumpEnabled = minecraft.options.autoJump().get();
            StandaloneEventAPI.getApi().call(new PostMotionEvent());
        }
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

    @Inject(method = "canStartSprinting", at = @At("RETURN"), cancellable = true)
    private void onStartSprinting(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(cir.getReturnValueZ() && !SprintUtil.isStoppingSprinting());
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
