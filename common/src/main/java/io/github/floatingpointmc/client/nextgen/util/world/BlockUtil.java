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

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@UtilityClass
public class BlockUtil {
    private final Minecraft mc = Minecraft.getInstance();
    public final ObjectSet<Block> PROHIBITED;

    static  {
        ObjectSet<Block> blocks = new ObjectOpenHashSet<>(List.of(
                Blocks.AIR, Blocks.CRAFTING_TABLE, Blocks.ENCHANTING_TABLE, Blocks.CARTOGRAPHY_TABLE,
                Blocks.SMITHING_TABLE, Blocks.STONECUTTER, Blocks.GRINDSTONE, Blocks.LOOM, Blocks.ANVIL,
                Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL, Blocks.BREWING_STAND, Blocks.FURNACE,
                Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.BEACON, Blocks.LECTERN,

                Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.ENDER_CHEST, Blocks.BARREL, Blocks.SHULKER_BOX,
                Blocks.HOPPER, Blocks.DISPENSER, Blocks.DROPPER, Blocks.CRAFTER, Blocks.CHISELED_BOOKSHELF,
                Blocks.DECORATED_POT, Blocks.VAULT,

                Blocks.LEVER, Blocks.REPEATER, Blocks.COMPARATOR, Blocks.REDSTONE_WIRE, Blocks.DAYLIGHT_DETECTOR,
                Blocks.NOTE_BLOCK, Blocks.JUKEBOX, Blocks.BELL, Blocks.TNT, Blocks.REDSTONE_ORE,
                Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.MOVING_PISTON,

                Blocks.STRAW_BED, Blocks.RESPAWN_ANCHOR, Blocks.DRAGON_EGG, Blocks.CAKE, Blocks.CANDLE,
                Blocks.CANDLE_CAKE, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE, Blocks.CAULDRON, Blocks.WATER_CAULDRON,
                Blocks.LAVA_CAULDRON, Blocks.POWDER_SNOW_CAULDRON, Blocks.COMPOSTER, Blocks.BEE_NEST, Blocks.BEEHIVE,
                /*Blocks.PUMPKIN, */Blocks.SWEET_BERRY_BUSH, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT,

                Blocks.COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK,
                Blocks.STRUCTURE_BLOCK, Blocks.JIGSAW, Blocks.LIGHT, Blocks.TEST_BLOCK, Blocks.TEST_INSTANCE_BLOCK,

                Blocks.PLAYER_HEAD, Blocks.PLAYER_WALL_HEAD, Blocks.TORCH, Blocks.REDSTONE_TORCH, Blocks.WALL_TORCH, Blocks.REDSTONE_WALL_TORCH,

                Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES,

                Blocks.LILY_PAD
        ));
        blocks.addAll(Blocks.BED.asList());
        blocks.addAll(Blocks.DYED_SHULKER_BOX.asList());
        blocks.addAll(Blocks.DYED_CANDLE.asList());
        blocks.addAll(Blocks.DYED_CANDLE_CAKE.asList());
        blocks.addAll(Blocks.COPPER_CHEST.asList());
        blocks.addAll(Blocks.COPPER_GOLEM_STATUE.asList());
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof SignBlock || block instanceof ShelfBlock || block instanceof FlowerPotBlock
                    || block instanceof ButtonBlock || block instanceof FenceBlock || block instanceof FenceGateBlock
                    || block instanceof DoorBlock door && door.type().canOpenByHand()
                    || block instanceof TrapDoorBlock && block != Blocks.IRON_TRAPDOOR) {
                Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                if (Identifier.DEFAULT_NAMESPACE.equals(id.getNamespace())) blocks.add(block);
            }
        }
        PROHIBITED = ObjectSets.unmodifiable(blocks);
    }

    public @NotNull BlockState getBlockState(@NotNull BlockPos pos) {
        if (mc.level == null)
            throw new IllegalStateException("Minecraft.getInstance().level == null");
        return mc.level.getBlockState(pos);
    }

    public @NotNull Block getBlock(@NotNull BlockPos pos) {
        return getBlockState(pos).getBlock();
    }

    public boolean isBlockReplaceable(@NotNull BlockPos pos) {
        return getBlockState(pos).canBeReplaced();
    }

    public boolean isBelowVoid(@NotNull BlockPos pos) {
        assert mc.level != null;
        int lowest = mc.level.getMinY();
        for (int y = lowest; y < pos.getY(); y++) {
            if (!isBlockReplaceable(new BlockPos(pos.getX(), y, pos.getZ()))) return false;
        }
        return true;
    }

    public boolean collideBlockIntersects(AABB aabb) {
        assert mc.player != null && mc.level != null;
        for (int x = Mth.floor(mc.player.getBoundingBox().minX); x < Mth.floor(mc.player.getBoundingBox().maxX) + 1; x++) {
            for (int z = Mth.floor(mc.player.getBoundingBox().minX); z < Mth.floor(mc.player.getBoundingBox().maxX) + 1; z++) {
                BlockPos blockPos = new BlockPos(x, (int) aabb.minY, z);
                BlockState block = getBlockState(blockPos);
                if (!(block.getBlock() instanceof AirBlock)) {
                    VoxelShape shape = block.getCollisionShape(mc.level, blockPos);
                    if (shape.isEmpty()) continue;
                    AABB boundingBox = shape.bounds();
                    if (mc.player.getBoundingBox().intersects(boundingBox)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public boolean isChest(BlockPos pos) {
        BlockState state = getBlockState(pos);
        return state.is(Blocks.CHEST);
    }
}
