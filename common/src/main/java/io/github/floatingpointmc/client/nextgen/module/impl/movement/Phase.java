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

package io.github.floatingpointmc.client.nextgen.module.impl.movement;

import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

public class Phase extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "watchdog");

    public Phase() {
        super("phase", Category.MOVEMENT);
        addArguments(mode);
    }

    @EventHandler
    public void onPreMotion(PreMotionEvent e) {
        assert mc.player != null;
        if (mode.isCurrent("watchdog")) {
            boolean isInsideBlock = BlockUtil.collideBlockIntersects(mc.player.getBoundingBox());
            if (isInsideBlock) {
                mc.player.noPhysics = true;
                mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
                mc.player.setOnGround(true);
            }

            if (!mc.player.onGround() || mc.player.tickCount % 2 == 0 || !mc.player.horizontalCollision || !(!isInsideBlock || mc.player.isShiftKeyDown())) {
                return;
            }
            Vec2 moveVec = new Vec2(0.02f, 0.02f).rotate(mc.player.getYRot() * Mth.DEG_TO_RAD);
            float posX = moveVec.x, posZ = moveVec.y;
            for (int i = 0; i < 3; ++i) {
                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + 0.06, mc.player.getZ(), true, true));
                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX() + posX * i, mc.player.getY(), mc.player.getZ() + posZ * i, true, true));
            }
            mc.player.setBoundingBox(mc.player.getBoundingBox().move(posX, 0.0, posZ));
            mc.player.setPos(mc.player.position().add(posX, 0, posZ));
        }
    }
}
