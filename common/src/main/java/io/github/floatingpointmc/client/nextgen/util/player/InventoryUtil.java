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

package io.github.floatingpointmc.client.nextgen.util.player;

import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

@UtilityClass
public class InventoryUtil {
    private static final Minecraft mc = Minecraft.getInstance();

    public static boolean isSword(@NotNull ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        return item.equals(Items.WOODEN_SWORD)
                || item.equals(Items.STONE_SWORD)
                || item.equals(Items.COPPER_SWORD)
                || item.equals(Items.IRON_SWORD)
                || item.equals(Items.GOLDEN_SWORD)
                || item.equals(Items.DIAMOND_SWORD)
                || item.equals(Items.NETHERITE_SWORD);
    }

    public static int findInHotbar(@NotNull Item item) {
        assert mc.player != null;
        for (int i = 0; i < 9; i++) {
            if (item.equals(mc.player.getInventory().getItem(i).getItem())) return i;
        }
        return item.equals(mc.player.getInventory().getItem(40).getItem()) ? 40 : -1;
    }
}
