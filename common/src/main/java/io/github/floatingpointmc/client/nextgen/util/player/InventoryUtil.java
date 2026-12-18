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

import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

import static net.minecraft.tags.ItemTags.*;
import static net.minecraft.world.item.Items.*;
import static net.minecraft.world.item.enchantment.Enchantments.*;

@UtilityClass
public class InventoryUtil {
    private final Minecraft mc = Minecraft.getInstance();
    private final List<Armor> armors = List.of(
            new Armor(List.of(
                    LEATHER_HELMET,
                    LEATHER_CHESTPLATE,
                    LEATHER_LEGGINGS,
                    LEATHER_BOOTS
            ), ArmorMaterials.LEATHER),
            new Armor(List.of(
                    COPPER_HELMET,
                    COPPER_CHESTPLATE,
                    COPPER_LEGGINGS,
                    COPPER_BOOTS
            ), ArmorMaterials.COPPER),
            new Armor(List.of(
                    CHAINMAIL_HELMET,
                    CHAINMAIL_CHESTPLATE,
                    CHAINMAIL_LEGGINGS,
                    CHAINMAIL_BOOTS
            ), ArmorMaterials.CHAINMAIL),
            new Armor(List.of(
                    IRON_HELMET,
                    IRON_CHESTPLATE,
                    IRON_LEGGINGS,
                    IRON_BOOTS
            ), ArmorMaterials.IRON),
            new Armor(List.of(
                    GOLDEN_HELMET,
                    GOLDEN_CHESTPLATE,
                    GOLDEN_LEGGINGS,
                    GOLDEN_BOOTS
            ), ArmorMaterials.GOLD),
            new Armor(List.of(
                    DIAMOND_HELMET,
                    DIAMOND_CHESTPLATE,
                    DIAMOND_LEGGINGS,
                    DIAMOND_BOOTS
            ), ArmorMaterials.DIAMOND),
            new Armor(List.of(
                    NETHERITE_HELMET,
                    NETHERITE_CHESTPLATE,
                    NETHERITE_LEGGINGS,
                    NETHERITE_BOOTS
            ), ArmorMaterials.NETHERITE)
    );
    private final List<Tool> tools = List.of(
            new Tool(List.of(
                    WOODEN_SWORD,
                    WOODEN_AXE,
                    WOODEN_HOE,
                    WOODEN_PICKAXE,
                    WOODEN_SPEAR,
                    WOODEN_SHOVEL
            ), ToolMaterial.WOOD),
            new Tool(List.of(
                    STONE_SWORD,
                    STONE_AXE,
                    STONE_HOE,
                    STONE_PICKAXE,
                    STONE_SPEAR,
                    STONE_SHOVEL
            ), ToolMaterial.STONE),
            new Tool(List.of(
                    COPPER_SWORD,
                    COPPER_AXE,
                    COPPER_HOE,
                    COPPER_PICKAXE,
                    COPPER_SPEAR,
                    COPPER_SHOVEL
            ), ToolMaterial.COPPER),
            new Tool(List.of(
                    IRON_SWORD,
                    IRON_AXE,
                    IRON_HOE,
                    IRON_PICKAXE,
                    IRON_SPEAR,
                    IRON_SHOVEL
            ), ToolMaterial.IRON),
            new Tool(List.of(
                    GOLDEN_SWORD,
                    GOLDEN_AXE,
                    GOLDEN_HOE,
                    GOLDEN_PICKAXE,
                    GOLDEN_SPEAR,
                    GOLDEN_SHOVEL
            ), ToolMaterial.GOLD),
            new Tool(List.of(
                    DIAMOND_SWORD,
                    DIAMOND_AXE,
                    DIAMOND_HOE,
                    DIAMOND_PICKAXE,
                    DIAMOND_SPEAR,
                    DIAMOND_SHOVEL
            ), ToolMaterial.DIAMOND),
            new Tool(List.of(
                    NETHERITE_SWORD,
                    NETHERITE_AXE,
                    NETHERITE_HOE,
                    NETHERITE_PICKAXE,
                    NETHERITE_SPEAR,
                    NETHERITE_SHOVEL
            ), ToolMaterial.NETHERITE)
    );
    /*private final HolderSet<Item> HELMETS = List.of(
            LEATHER_HELMET, COPPER_HELMET, CHAINMAIL_HELMET, IRON_HELMET, GOLDEN_HELMET, DIAMOND_HELMET, NETHERITE_HELMET
    )), CHESTPLATES = List.of(
            LEATHER_CHESTPLATE, COPPER_CHESTPLATE, CHAINMAIL_CHESTPLATE, IRON_CHESTPLATE, GOLDEN_CHESTPLATE, DIAMOND_CHESTPLATE, NETHERITE_CHESTPLATE
    )), LEGGINGS = List.of(
            LEATHER_LEGGINGS, COPPER_LEGGINGS, CHAINMAIL_LEGGINGS, IRON_LEGGINGS, GOLDEN_LEGGINGS, DIAMOND_LEGGINGS, NETHERITE_LEGGINGS
    )), BOOTS = List.of(
            LEATHER_BOOTS, COPPER_BOOTS, CHAINMAIL_BOOTS, IRON_BOOTS, GOLDEN_BOOTS, DIAMOND_BOOTS, NETHERITE_BOOTS
    )), SWORDS = List.of(
            WOODEN_SWORD, STONE_SWORD, COPPER_SWORD, IRON_SWORD, GOLDEN_SWORD, DIAMOND_SWORD, NETHERITE_SWORD
    ));*/

    public int findInHotbar(@NotNull Item item) {
        assert mc.player != null;
        for (int i = 0; i < 9; i++) {
            if (item.equals(mc.player.getInventory().getItem(i).getItem())) return i;
        }
        return item.equals(mc.player.getInventory().getItem(40).getItem()) ? 40 : -1;
    }

    public double getArmorReduction(@NotNull ArmorType type, @NotNull ItemStack stack) {
        assert mc.player != null && mc.level != null;
        if (stack.isEmpty()) return 0;
        for (Armor armor : armors) {
            if (armor.items.contains(stack.getItem())) {
                double reduction = Math.min(0.8, armor.material.defense().get(type) * 0.04);
                return reduction + EnchantmentHelper.getItemEnchantmentLevel(mc.level.registryAccess().getOrThrow(PROTECTION), stack) * 0.04;
            }
        }
        return 0;
    }

    public @Nullable ArmorType getArmorType(@NotNull ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(HEAD_ARMOR)) return ArmorType.HELMET;
        if (stack.is(CHEST_ARMOR)) return ArmorType.CHESTPLATE;
        if (stack.is(LEG_ARMOR)) return ArmorType.LEGGINGS;
        if (stack.is(FOOT_ARMOR)) return ArmorType.BOOTS;
        return null;
    }

    public int findBestSword(int start) {
        assert mc.player != null;
        int res = -1;
        double currentDamage = 0;
        if (start != -1) {
            ItemStack stack = mc.player.getInventory().getItem(start);
            if (isSword(stack)) {
                currentDamage = getSwordDamage(stack);
                res = start;
            }
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!isSword(stack)) continue;
            double newDamage = getSwordDamage(stack);
            if (newDamage > currentDamage) {
                currentDamage = newDamage;
                res = i;
            }
        }
        return res;
    }

    public int findBestPickaxe(int start) {
        assert mc.player != null;
        int res = -1;
        double currentEfficiency = 0;
        if (start != -1) {
            ItemStack stack = mc.player.getInventory().getItem(start);
            if (isPickaxe(stack)) {
                currentEfficiency = getEfficiency(stack);
                res = start;
            }
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!isPickaxe(stack)) continue;
            double newEfficiency = getEfficiency(stack);
            if (newEfficiency > currentEfficiency) {
                currentEfficiency = newEfficiency;
                res = i;
            }
        }
        return res;
    }

    public int findBestShovel(int start) {
        assert mc.player != null;
        int res = -1;
        double currentEfficiency = 0;
        if (start != -1) {
            ItemStack stack = mc.player.getInventory().getItem(start);
            if (isShovel(stack)) {
                currentEfficiency = getEfficiency(stack);
                res = start;
            }
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!isShovel(stack)) continue;
            double newEfficiency = getEfficiency(stack);
            if (newEfficiency > currentEfficiency) {
                currentEfficiency = newEfficiency;
                res = i;
            }
        }
        return res;
    }

    public int findBestAxe(int start) {
        assert mc.player != null;
        int res = -1;
        double currentEfficiency = 0;
        if (start != -1) {
            ItemStack stack = mc.player.getInventory().getItem(start);
            if (isAxe(stack)) {
                currentEfficiency = getEfficiency(stack);
                res = start;
            }
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!isAxe(stack)) continue;
            double newEfficiency = getEfficiency(stack);
            if (newEfficiency > currentEfficiency) {
                currentEfficiency = newEfficiency;
                res = i;
            }
        }
        return res;
    }

    public int findBestBow(int start) {
        assert mc.player != null && mc.level != null;
        int res = -1;
        double currentPower = -1;
        if (start != -1) {
            ItemStack stack = mc.player.getInventory().getItem(start);
            if (isBow(stack)) {
                currentPower = getBowPower(stack);
                res = start;
            }
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!isBow(stack)) continue;
            double newPower = getBowPower(stack);
            if (newPower > currentPower) {
                currentPower = newPower;
                res = i;
            }
        }
        return res;
    }

    public int getBowPower(ItemStack stack) {
        assert mc.level != null;
        return EnchantmentHelper.getItemEnchantmentLevel(mc.level.registryAccess().getOrThrow(POWER), stack);
    }

    public boolean isSword(@NotNull ItemStack stack) {
        return stack.is(SWORDS);
    }

    public boolean isBow(@NotNull ItemStack stack) {
        return stack.is(BOW);
    }

    public boolean isAxe(@NotNull ItemStack stack) {
        return stack.is(AXES);
    }

    public boolean isPickaxe(@NotNull ItemStack stack) {
        return stack.is(PICKAXES);
    }

    public boolean isShovel(@NotNull ItemStack stack) {
        return stack.is(SHOVELS);
    }

    public boolean isHoe(@NotNull ItemStack stack) {
        return stack.is(HOES);
    }

    private boolean isTool(@NotNull ItemStack stack) {
        return isAxe(stack) || isPickaxe(stack) || isShovel(stack) || isHoe(stack);
    }

    public double getSwordDamage(@NotNull ItemStack stack) {
        assert mc.level != null;
        assert isSword(stack);
        for (Tool tool : tools) {
            if (tool.items.contains(stack.getItem())) {
                return 4 + tool.material.attackDamageBonus() + EnchantmentHelper.getItemEnchantmentLevel(mc.level.registryAccess().getOrThrow(SHARPNESS), stack) * 1.25;
            }
        }
        return 0; // Should never happen
    }

    public double getEfficiency(@NotNull ItemStack stack) {
        assert mc.level != null;
        assert isTool(stack);
        for (Tool tool : tools) {
            if (tool.items.contains(stack.getItem())) {
                double base = tool.material.speed();
                int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(mc.level.registryAccess().getOrThrow(EFFICIENCY), stack);
                if (enchantLevel > 0) {
                    base += enchantLevel * enchantLevel + 1;
                }
                return base;
            }
        }
        return 0;
    }

    public int findBlockSlot() {
        assert mc.player != null && mc.level != null;
        ItemStack stack;
        for (int i = 0; i < 9; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidBlock(stack)) continue;
            return i;
        }
        stack = mc.player.getInventory().getItem(40);
        if (!isInvalidBlock(stack)) return 40;
        for (int i = 9; i < 36; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidBlock(stack)) continue;
            return i;
        }
        return -1;
    }

    public int findFoodSlot(Predicate<ItemStack> keepFood) {
        assert mc.player != null && mc.level != null;
        ItemStack stack;
        for (int i = 0; i < 9; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (!keepFood.test(stack)) continue;
            return i;
        }
        stack = mc.player.getInventory().getItem(40);
        if (keepFood.test(stack)) return 40;
        for (int i = 9; i < 36; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (!keepFood.test(stack)) continue;
            return i;
        }
        return -1;
    }

    public int findPotionSlot() {
        assert mc.player != null && mc.level != null;
        ItemStack stack;
        for (int i = 0; i < 9; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidPotion(stack)) continue;
            return i;
        }
        stack = mc.player.getInventory().getItem(40);
        if (!isInvalidPotion(stack)) return 40;
        for (int i = 9; i < 36; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidPotion(stack)) continue;
            return i;
        }
        return -1;
    }

    public int findThrowableSlot() {
        assert mc.player != null && mc.level != null;
        ItemStack stack;
        for (int i = 0; i < 9; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidThrowable(stack)) continue;
            return i;
        }
        stack = mc.player.getInventory().getItem(40);
        if (!isInvalidThrowable(stack)) return 40;
        for (int i = 9; i < 36; i++) {
            stack = mc.player.getInventory().getItem(i);
            if (isInvalidThrowable(stack)) continue;
            return i;
        }
        return -1;
    }

    public boolean garbage(@NotNull ItemStack stack) {
        return !stack.isEmpty()
                && isInvalidBlock(stack)
                && isInvalidThrowable(stack)
                && isInvalidPotion(stack)
                && isInvalidFood(stack)
                && !stack.is(ARROW)
                && !stack.is(SPECTRAL_ARROW)
                && !stack.is(TIPPED_ARROW);
    }

    public boolean isInvalidBlock(ItemStack stack) {
        return stack.isEmpty() || !(stack.getItem() instanceof BlockItem block) || BlockUtil.PROHIBITED.contains(block.getBlock());
    }

    public boolean isInvalidFood(ItemStack stack) {
        return stack.isEmpty() || !stack.has(DataComponents.FOOD);
    }

    public boolean isInvalidPotion(ItemStack stack) {
        return stack.isEmpty() || !(stack.getItem() instanceof PotionItem potion);
    }

    public boolean isInvalidThrowable(ItemStack stack) {
        return stack.isEmpty() || !(stack.getItem() instanceof EnderpearlItem);
    }

    public int findFreeSlot() {
        assert mc.player != null;
        for (int i = 0; i < 9; i++) {
            if (!mc.player.getInventory().getItem(i).isEmpty()) continue;
            return i;
        }
        if (mc.player.getInventory().getItem(40).isEmpty()) return 40;
        for (int i = 0; i < 9; i++) {
            if (i == mc.player.getInventory().getSelectedSlot()) continue;
            return i;
        }
        return -1; // Never achieve
    }

    public static void click(int containerId, int slot, int button, @NotNull ContainerInput containerInput) {
        assert mc.gameMode != null && mc.player != null;
        if (slot < 9) slot += 36;
        else if (slot == 40) slot = 45; // Offhand in the player inventory menu
        else if (slot >= 36) slot = 44 - slot;
        mc.gameMode.handleContainerInput(containerId, slot, button, containerInput, mc.player);
    }

    private record Armor(List<Item> items, ArmorMaterial material) {
    }

    private record Tool(List<Item> items, ToolMaterial material) {
    }
}
