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

package io.github.floatingpointmc.client.nextgen.module.impl.combat;

import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.impl.misc.Target;
import io.github.floatingpointmc.client.nextgen.util.math.LocationUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import it.unimi.dsi.fastutil.objects.ReferenceList;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.phys.Vec3;

public class TPAura extends Module {
    public static boolean enabled;
    private Entity target;
    private ReferenceList<Vec3> path;

    public TPAura() {
        super("tpaura", Category.COMBAT);
    }

    @Override
    protected void onEnable() {
        enabled = true;
    }

    @Override
    protected void onDisable() {
        enabled = false;
    }

    @Override
    protected boolean failedPrecheck() {
        return KillAura.enabled;
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent event) {
        assert mc.player != null && mc.level != null;
        target = null;
        double shortestDistance = Double.MAX_VALUE;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (Target.notQualified(entity)) continue;
            if (entity instanceof Fireball) continue;
            double distance = entity.distanceToSqr(mc.player);
            if (distance < shortestDistance) {
                shortestDistance = distance;
                target = entity;
            }
        }
        if (target == null) {
            path = null;
            return;
        }
        path = LocationUtil.findFlyingPath(mc.player.position(), target.position(), 5);
        for (Vec3 pathPoint : path) {
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(pathPoint, true, false));
            mc.player.connection.send(new ServerboundClientTickEndPacket());
        }
        mc.player.connection.send(new ServerboundAttackPacket(target.getId()));
        for (Vec3 pathPoint : path.reversed()) {
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(pathPoint, true, false));
            mc.player.connection.send(new ServerboundClientTickEndPacket());
        }
    }
}
