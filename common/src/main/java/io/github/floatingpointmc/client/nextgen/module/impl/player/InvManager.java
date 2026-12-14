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

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.*;
import io.github.floatingpointmc.client.nextgen.util.container.I18nString;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.ArmorType;

import java.util.HashMap;
import java.util.List;

public class InvManager extends Module {
    private final RangeSlider delay = new RangeSlider("delay", 80, 100, 0, 1000, 10);
    private final CheckBox autoArmor = new CheckBox("autoarmor", true);
    private final CheckBox invOnly = new CheckBox("invonly", false);
    private final CheckBox sorting = new CheckBox("sorting", true);
    private final I18nReorderableList hotbarOrder = new I18nReorderableList("hotbarorder", List.of(
            ReorderableList.Element.of(new I18nString("inventory.weapon"), true),
            ReorderableList.Element.of(new I18nString("inventory.bow"), true),
            ReorderableList.Element.of(new I18nString("inventory.axe"), true),
            ReorderableList.Element.of(new I18nString("inventory.pickaxe"), true),
            ReorderableList.Element.of(new I18nString("inventory.shovel"), true),
            ReorderableList.Element.of(new I18nString("inventory.block"), true),
            ReorderableList.Element.of(new I18nString("inventory.food"), true),
            ReorderableList.Element.of(new I18nString("inventory.potion"), true),
            ReorderableList.Element.of(new I18nString("inventory.throwable"), true)
    ), sorting::getValue);
    private final Slider maxBlocks = new Slider("maxblocks", 64, 64, 1024, 64);
    private final HashMap<ArmorType, ArmorItem> maxArmor = new HashMap<>();
    private final Timer timer = new Timer();
    private boolean invOpened;

    public InvManager() {
        super("invmanager", Category.PLAYER);
        addArguments(delay, autoArmor, invOnly, sorting, hotbarOrder, maxBlocks);
    }

    @Override
    protected void onDisable() {
        invOpened = false;
        maxArmor.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.gameMode == null) return;
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof InventoryScreen)) {
            return;
        }
        if (invOnly.getValue() && !invOpened) {
            return;
        }
        ItemStack firstItem = mc.player.getInventory().getItem(0);
        if (!firstItem.isEmpty()) {
            if (firstItem.is(Items.COMPASS) && firstItem.getDisplayName().getString().equals("[Game Menu (Right Click)]")) {
                return; // Lobby
            }
            if (firstItem.is(Items.BOW) && firstItem.getDisplayName().getString().equals("[Kit Selector (Right Click)]")) {
                return; // Not start yet
            }
            if (firstItem.is(Items.COMPASS) && firstItem.getDisplayName().getString().equals("[Teleporter (Right Click)]")) {
                return; // Died, u noob
            }
        }
        action:
        {
            if (timer.isComplete(delay.getValue().longValue())) {
                if (autoArmor.getValue()) {
                    maxArmor.clear();
                    for (ArmorType type : ArmorType.values()) {
                        if (ArmorType.BODY.equals(type)) continue;
                        int slot = type.getSlot().getIndex(36);
                        maxArmor.put(type, new ArmorItem(InventoryUtil.getArmorReduction(type, mc.player.getInventory().getItem(slot)), slot));
                    }
                    maxArmor.putIfAbsent(ArmorType.HELMET, new ArmorItem(0, -1));
                    maxArmor.putIfAbsent(ArmorType.CHESTPLATE, new ArmorItem(0, -1));
                    maxArmor.putIfAbsent(ArmorType.LEGGINGS, new ArmorItem(0, -1));
                    maxArmor.putIfAbsent(ArmorType.BOOTS, new ArmorItem(0, -1));
                    for (int i = 0; i < 36; i++) {
                        ItemStack stack = mc.player.getInventory().getItem(i);
                        ArmorType type = InventoryUtil.getArmorType(stack);
                        if (type == null) continue;
                        double value = InventoryUtil.getArmorReduction(type, stack);
                        if (i < 9) i += 36;
                        if (value > maxArmor.get(type).armor) maxArmor.put(type, new ArmorItem(value, i));
                    }
                    for (ArmorType type : ArmorType.values()) {
                        if (ArmorType.BODY.equals(type)) continue;
                        int slot = type.getSlot().getIndex(36);
                        if (maxArmor.get(type).slotIndex != -1 && maxArmor.get(type).slotIndex != slot) {
                            if (!mc.player.getInventory().getItem(slot).isEmpty()) {
                                mc.gameMode.handleContainerInput(0, 44 - slot, 0, ContainerInput.THROW, mc.player);
                                if (delay.getValue() != 0) {
                                    timer.reset();
                                    break action;
                                }
                            }
                            mc.gameMode.handleContainerInput(0, maxArmor.get(type).slotIndex, 0, ContainerInput.QUICK_MOVE, mc.player);
                            if (delay.getValue() != 0) {
                                timer.reset();
                                break action;
                            }
                        }
                    }
                }
                // Best armors have been equipped.
                int j = 0;
                if (sorting.getValue()) {
                    for (ReorderableList.Element<Integer> i : hotbarOrder.getValue()) {
                        if (!i.isEnabled()) {
                            j++;
                            continue;
                        }
                        int bestSlot = switch (i.getValue()) {
                            case 0 -> InventoryUtil.findBestSword(j);
                            case 1 -> InventoryUtil.findBestBow(j);
                            case 2 -> InventoryUtil.findBestAxe(j);
                            case 3 -> InventoryUtil.findBestPickaxe(j);
                            case 4 -> InventoryUtil.findBestShovel(j);
                            case 5 ->
                                    InventoryUtil.isInvalidBlock(mc.player.getInventory().getItem(j)) ? InventoryUtil.findBlockSlot() : j;
                            case 6 ->
                                    InventoryUtil.isInvalidFood(mc.player.getInventory().getItem(j)) ? InventoryUtil.findFoodSlot() : j;
                            case 7 ->
                                    InventoryUtil.isInvalidPotion(mc.player.getInventory().getItem(j)) ? InventoryUtil.findPotionSlot() : j;
                            case 8 ->
                                    InventoryUtil.isInvalidThrowable(mc.player.getInventory().getItem(j)) ? InventoryUtil.findThrowableSlot() : j;
                            default -> throw new IllegalStateException("Unexpected value: " + i.getValue());
                        };
                        if (j != bestSlot && bestSlot != -1) {
                            if (bestSlot < 9) {
                                bestSlot += 36;
                            }
                            mc.gameMode.handleContainerInput(0, bestSlot, j, ContainerInput.SWAP, mc.player);
                            if (delay.getValue() != 0) {
                                timer.reset();
                                break action;
                            }
                        }
                        j++;
                    }
                }
                int blockCounts = 0;
                for (int i = 0; i < 36; i++) {
                    ItemStack stack = mc.player.getInventory().getItem(i);
                    if (InventoryUtil.isSword(stack) && i == InventoryUtil.findBestSword(-1)) continue;
                    if (InventoryUtil.isBow(stack) && i == InventoryUtil.findBestBow(-1)) continue;
                    if (InventoryUtil.isAxe(stack) && i == InventoryUtil.findBestAxe(-1)) continue;
                    if (InventoryUtil.isPickaxe(stack) && i == InventoryUtil.findBestPickaxe(-1)) continue;
                    if (InventoryUtil.isShovel(stack) && i == InventoryUtil.findBestShovel(-1)) continue;
                    boolean garbage = InventoryUtil.garbage(stack);
                    if (!InventoryUtil.isInvalidBlock(stack)) {
                        if (blockCounts > maxBlocks.getValue()) garbage = true;
                        blockCounts += stack.getCount();
                    }
                    if (garbage) {
                        if (i < 9) {
                            i += 36;
                        }
                        mc.gameMode.handleContainerInput(0, i, 1, ContainerInput.THROW, mc.player);
                        if (delay.getValue() != 0) {
                            timer.reset();
                            break action;
                        }
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent e) {
        if (mc.player == null) return;
        if (e.packet instanceof ServerboundPlayerCommandPacket packet) {
            if (ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY.equals(packet.getAction()) && packet.getId() == mc.player.getId()) {
                invOpened = true;
            }
        } else if (e.packet instanceof ServerboundContainerClosePacket) {
            invOpened = false;
        }
    }

    private record ArmorItem(double armor, int slotIndex) {
    }
}
