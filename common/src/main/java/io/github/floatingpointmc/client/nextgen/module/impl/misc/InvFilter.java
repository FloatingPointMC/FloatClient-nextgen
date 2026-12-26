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

package io.github.floatingpointmc.client.nextgen.module.impl.misc;

import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.level.EmptyBlockGetter;

import java.util.function.ToDoubleFunction;

public class InvFilter extends Module {
    public static final CheckBox keepSword = new CheckBox("keepsword", true);
    private static final CheckBox keepFood = new CheckBox("keepfood", true);
    private static final CheckBox keepGapple = new CheckBox("keepgapple", true);
    public static final CheckBox keepAxe = new CheckBox("keepaxe", true);
    public static final CheckBox keepPickaxe = new CheckBox("keeppickaxe", true);
    public static final CheckBox keepBow = new CheckBox("keepbow", true);
    private static final CheckBox keepFishingRod = new CheckBox("keepfishingrod", true);
    private static final CheckBox keepHead = new CheckBox("keephead", true);
    private static final CheckBox keepExpBottle = new CheckBox("keepexpbottle", true);
    private static final CheckBox keepPotion = new CheckBox("keeppotion", true);
    private static final SelectionList potionType = new SelectionList("potiontype", "both", keepPotion::getValue,
            "negative", "positive", "both");
    private static final Slider maxBlocks = new Slider("maxblocks", 64, 64, 1024, 64);

    public InvFilter() {
        super("invfilter", Category.MISC, false);
        addArguments(keepSword, keepFood, keepGapple, keepAxe, keepPickaxe, keepBow, keepFishingRod, keepHead,
                keepExpBottle, keepPotion, potionType, maxBlocks);
    }

    public static boolean keepFood(ItemStack stack) {
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) return keepGapple.getValue();
        return !InventoryUtil.isInvalidFood(stack) && keepFood.getValue();
    }

    public static boolean keepPotion(ItemStack stack) {
        if (!keepPotion.getValue() || InventoryUtil.isInvalidPotion(stack)) return false;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        boolean positive = false;
        boolean negative = false;
        for (var effect : contents.getAllEffects()) {
            MobEffectCategory category = effect.getEffect().value().getCategory();
            if (category == MobEffectCategory.BENEFICIAL) positive = true;
            if (category == MobEffectCategory.HARMFUL) negative = true;
        }
        return switch (potionType.getValue()) {
            case "positive" -> positive && !negative;
            case "negative" -> negative && !positive;
            case "both" -> positive || negative;
            default -> false;
        };
    }

    public static int getMaxBlocks() {
        return maxBlocks.getValue().intValue();
    }

    public static int remainingBlocks(int slotsToCount) {
        assert mc.player != null;
        int remaining = getMaxBlocks();
        ItemStack offhand = mc.player.getOffhandItem();
        if (!InventoryUtil.isInvalidBlock(offhand)) remaining -= offhand.getCount();
        for (int i = 0; i < slotsToCount; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!InventoryUtil.isInvalidBlock(stack)) remaining -= stack.getCount();
        }
        return Math.max(0, remaining);
    }

    public static boolean shouldTake(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!InventoryUtil.isInvalidFood(stack)) return keepFood(stack);
        if (stack.getItem() instanceof BlockItem item && !InventoryUtil.isInvalidBlock(stack)) {
            // Some placeable items (flowers, seeds) cannot support the player.
            var state = item.getBlock().defaultBlockState();
            return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()
                    && stack.getCount() <= remainingBlocks(36);
        }
        return shouldKeep(stack, -1);
    }

    // Slot -1 represents a chest item. Only take equipment that improves on the current best.
    public static boolean shouldKeep(ItemStack stack, int slot) {
        assert mc.player != null;
        if (stack.is(Items.EXPERIENCE_BOTTLE)) return keepExpBottle.getValue();
        if (!InventoryUtil.isInvalidPotion(stack)) return keepPotion(stack);
        if (stack.is(Items.PLAYER_HEAD)) return keepHead.getValue();
        if (stack.is(Items.FISHING_ROD)) {
            if (!keepFishingRod.getValue() || mc.player.getOffhandItem().is(Items.FISHING_ROD)) return false;
            for (int i = 0; i < (slot < 0 ? 36 : slot); i++) {
                if (mc.player.getInventory().getItem(i).is(Items.FISHING_ROD)) return false;
            }
            return true;
        }
        if (stack.is(Items.ENCHANTED_BOOK)) {
            if (stack.getDisplayName().getString().equals("[Recipe Book (Right Click)]")) return true;
        }
        if (!InventoryUtil.isInvalidFood(stack)) return keepFood(stack);
        if (InventoryUtil.isSword(stack)) return keepSword.getValue()
                && isBest(stack, slot, InventoryUtil.findBestSword(-1, false), InventoryUtil::getSwordDamage);
        if (InventoryUtil.isBow(stack)) return keepBow.getValue()
                && isBest(stack, slot, InventoryUtil.findBestBow(-1, false), InventoryUtil::getBowPower);
        if (InventoryUtil.isAxe(stack)) return keepAxe.getValue()
                && isBest(stack, slot, InventoryUtil.findBestAxe(-1, false), InventoryUtil::getEfficiency);
        if (InventoryUtil.isPickaxe(stack)) return keepPickaxe.getValue()
                && isBest(stack, slot, InventoryUtil.findBestPickaxe(-1, false), InventoryUtil::getEfficiency);
        if (InventoryUtil.isShovel(stack)) {
            return isBest(stack, slot, InventoryUtil.findBestShovel(-1, false), InventoryUtil::getEfficiency);
        }
        ArmorType armor = InventoryUtil.getArmorType(stack);
        if (armor != null) return isBestArmor(stack, slot, armor);
        return !InventoryUtil.isInvalidThrowable(stack) || stack.is(Items.ARROW)
                || stack.is(Items.SPECTRAL_ARROW) || stack.is(Items.TIPPED_ARROW);
    }

    private static boolean isBestArmor(ItemStack stack, int slot, ArmorType type) {
        assert mc.player != null;
        double score = InventoryUtil.getArmorReduction(type, stack);
        if (score <= InventoryUtil.getArmorReduction(type, mc.player.getItemBySlot(type.getSlot()))) return false;
        for (int i = 0; i < 36; i++) {
            if (i == slot) continue;
            ItemStack other = mc.player.getInventory().getItem(i);
            if (InventoryUtil.getArmorType(other) != type) continue;
            double otherScore = InventoryUtil.getArmorReduction(type, other);
            if (otherScore > score || (otherScore == score && (slot < 0 || i < slot))) return false;
        }
        return true;
    }

    private static boolean isBest(ItemStack stack, int slot, int bestSlot, ToDoubleFunction<ItemStack> score) {
        assert mc.player != null;
        if (slot >= 0) return slot == bestSlot;
        return bestSlot < 0 || score.applyAsDouble(stack) > score.applyAsDouble(mc.player.getInventory().getItem(bestSlot));
    }
}
