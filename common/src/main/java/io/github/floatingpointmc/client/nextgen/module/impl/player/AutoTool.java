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
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.world.item.ItemStack;

public class AutoTool extends Module {
    public AutoTool() {
        super("autotool", Category.PLAYER);
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        assert mc.player != null;
        double currentDmg = 0;
        int res = mc.player.getInventory().getSelectedSlot();
        ItemStack current = mc.player.getMainHandItem();
        if (InventoryUtil.isSword(current)) currentDmg = InventoryUtil.getSwordDamage(current);
        for (int i = 0; i < 9; i++) {
            if (i == res) continue;
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (InventoryUtil.isSword(stack)) {
                double newDmg = InventoryUtil.getSwordDamage(stack);
                if (newDmg > currentDmg) {
                    currentDmg = newDmg;
                    res = i;
                }
            }
        }
        mc.player.getInventory().setSelectedSlot(res);
    }

    @EventHandler
    public void onBreak() {
        // Future
    }
}
