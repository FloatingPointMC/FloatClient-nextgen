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

package io.github.floatingpointmc.client.nextgen.module.impl.player;

import io.github.floatingpointmc.client.nextgen.event.impl.player.AttackEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.DestroyBlockEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

public class AutoTool extends Module {
    public AutoTool() {
        super("autotool", Category.PLAYER);
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        assert mc.player != null && mc.gameMode != null;
        int res = InventoryUtil.findBestSword(-1, true);
        if (res != -1) {
            mc.player.getInventory().setSelectedSlot(res);
            mc.gameMode.ensureHasSentCarriedItem();
        }
    }

    @EventHandler
    public void onBreak(DestroyBlockEvent e) {
        assert mc.player != null && mc.gameMode != null;
        BlockState block = BlockUtil.getBlockState(e.pos);
        int slot = -1;
        if (block.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            slot = InventoryUtil.findBestPickaxe(-1, true);
        } else if (block.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            slot = InventoryUtil.findBestShovel(-1, true);
        } else if (block.is(BlockTags.MINEABLE_WITH_AXE)) {
            slot = InventoryUtil.findBestAxe(-1, true);
        }
        if (slot != -1) {
            mc.player.getInventory().setSelectedSlot(slot);
            mc.gameMode.ensureHasSentCarriedItem();
        }
    }
}
