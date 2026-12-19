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

import com.llamalad7.mixinextras.sugar.Local;
import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveRelativeEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.StepEvent;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Shadow
    public boolean horizontalCollision;
    // private double lastDistanceToGround;

    @Shadow
    public abstract double getZ();

    @Shadow
    public abstract double getY();

    @Shadow
    public abstract double getX();

    @Shadow
    public abstract boolean onGround();

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract Vec3 position();

    @Shadow
    public void move(MoverType moverType, Vec3 delta) {

    }

    @Shadow
    public abstract AABB getBoundingBox();

    @Shadow
    private Level level;

    @Shadow
    private AABB bb;

    @Shadow
    public abstract float maxUpStep();

    @Shadow
    public static Vec3 collideBoundingBox(Entity source, Vec3 movement, AABB boundingBox, Level level, List<VoxelShape> entityColliders) {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Shadow
    private static List<VoxelShape> collectCollidersIgnoringWorldBorder(@Nullable Entity source, Level level, List<VoxelShape> entityColliders, AABB boundingBox) {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Shadow
    private static float[] collectCandidateStepUpHeights(AABB boundingBox, List<VoxelShape> colliders, float maxStepHeight, float stepHeightToSkip) {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Shadow
    private static Vec3 collideWithShapes(Vec3 movement, AABB boundingBox, List<VoxelShape> shapes) {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @ModifyArg(method = "moveRelative", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getInputVector(Lnet/minecraft/world/phys/Vec3;FF)Lnet/minecraft/world/phys/Vec3;"), index = 2)
    private float changeYaw(float yRot) {
        if ((Object) this != Minecraft.getInstance().player) return yRot;
        MoveRelativeEvent moveRelativeEvent = new MoveRelativeEvent(yRot);
        StandaloneEventAPI.getApi().call(moveRelativeEvent);
        return moveRelativeEvent.yaw;
    }

    @Redirect(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;horizontalDistanceSqr()D", ordinal = 0))
    private double onStep(Vec3 stepFromGround, @Local(name = "movementStep") Vec3 movementStep, @Local(name = "aabb") AABB aabb, @Local(name = "groundedAABB") AABB groundedAABB) {
        double sqr = stepFromGround.horizontalDistanceSqr();
        if (sqr <= movementStep.horizontalDistanceSqr()) return sqr;
        double distanceToGround = aabb.minY - groundedAABB.minY;

        StepEvent stepEvent = new StepEvent(distanceToGround);
        StandaloneEventAPI.getApi().call(stepEvent);

        if (stepEvent.canceled) {
            return -1;
        }
        return sqr;
    }
}
