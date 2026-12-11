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

package io.github.floatingpointmc.client.nextgen.util.world;

import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

@UtilityClass
public class RayTraceUtil {
    private static final Minecraft mc = Minecraft.getInstance();

    public static @NotNull HitResult rayTrace(@NotNull Rotation rotation, double range) {
        return rayTrace(rotation, range, 0);
    }

    public static @NotNull HitResult rayTrace(@NotNull Rotation rotation, double range, float partialTicks) {
        assert mc.level != null && mc.player != null;
        Vec3 from = mc.player.getEyePosition(partialTicks);
        Vec3 viewVector = Entity.calculateViewVector(rotation.pitch(), rotation.yaw());
        Vec3 to = from.add(viewVector.x * range, viewVector.y * range, viewVector.z * range);
        HitResult blockHitResult = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (blockHitResult.getType() != HitResult.Type.MISS) {
            range = blockHitResult.getLocation().distanceTo(from);
        }
        to = from.add(viewVector.x * range, viewVector.y * range, viewVector.z * range);
        AABB box = mc.player.getBoundingBox().expandTowards(viewVector.scale(range)).inflate(1.0, 1.0, 1.0);
        range *= range;
        EntityHitResult entityHitResult = ProjectileUtil.getEntityHitResult(mc.player, from, to, box, EntitySelector.CAN_BE_PICKED, range);
        return entityHitResult != null && entityHitResult.getLocation().distanceToSqr(from) <= range ? entityHitResult : blockHitResult;
    }
}
