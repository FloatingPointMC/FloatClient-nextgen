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

import io.github.floatingpointmc.client.nextgen.event.impl.player.BlockCollisionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.Shapes;

public class LiquidWalk extends Module {
    public LiquidWalk() {
        super("liquidwalk", Category.MOVEMENT);
    }

    @EventHandler
    public void onCollide(BlockCollisionEvent e) {
        if (mc.player == null) return;
        if (e.blockState.is(Blocks.WATER) && !mc.player.isInWater()) {
            e.shape = Shapes.box(0, 0, 0, 1, 0.9, 1);
        }
    }
}
