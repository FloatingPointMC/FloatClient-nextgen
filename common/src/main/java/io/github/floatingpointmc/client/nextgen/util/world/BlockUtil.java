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

import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@UtilityClass
public class BlockUtil {
    public static final List<Block> PROHIBITED = List.of(
            Blocks.AIR,
            Blocks.CAKE // To be filled.
    );

    public static @NotNull BlockState getBlockState(@NotNull BlockPos pos) {
        if (Minecraft.getInstance().level == null) throw new IllegalStateException("Minecraft.getInstance().level == null");
        return Minecraft.getInstance().level.getBlockState(pos);
    }

    public static @NotNull Block getBlock(@NotNull BlockPos pos) {
        return getBlockState(pos).getBlock();
    }

    public static boolean isBlockReplaceable(@NotNull BlockPos pos) {
        return getBlockState(pos).canBeReplaced();
    }

    public static boolean isBelowVoid(@NotNull BlockPos pos) {
        assert Minecraft.getInstance().level != null;
        int lowest = Minecraft.getInstance().level.getMinY();
        for (int y = lowest; y < pos.getY(); y++) {
            if (!isBlockReplaceable(new BlockPos(pos.getX(), y, pos.getZ()))) return false;
        }
        return true;
    }
}
