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

package io.github.floatingpointmc.client.nextgen.module.impl.world;

import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;

import java.util.List;

public class ChestStealer extends Module {
    private static final List<String> BLACKLIST = List.of("Quick Buy");
    private static Timer clickTimer = new Timer();
    private final RangeSlider delay = new RangeSlider("delay", 80, 100, 0, 1000, 10);
    private final CheckBox autoClose = new CheckBox("autoclose", true);
    private int slot = 0;
    private int containerId;

    public ChestStealer() {
        super("cheststealer", Category.WORLD);
        addArguments(delay, autoClose);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.gameMode == null) return;
        if (mc.gui.screen() instanceof ContainerScreen screen && mc.player.containerMenu instanceof ChestMenu menu) {
            if (menu.containerId != containerId) slot = 0;
            if (!screen.getTitle().getString().equals(Component.translatable("block.minecraft.chest").getString())) return;
            containerId = menu.containerId;
            if (clickTimer.isComplete(delay.getValue().longValue())) {
                int size = menu.getRowCount() * 9;
                obtain:
                {
                    while (true) {
                        while (slot < size) {
                            if (menu.slots.get(slot).hasItem()) {
                                mc.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.QUICK_MOVE, mc.player);
                                slot++;
                                if (delay.getValue() != 0 && slot != size) {
                                    break obtain;
                                }
                            } else slot++;
                        }
                        slot = 0;
                        while (slot < size) {
                            if (menu.slots.get(slot).hasItem()) {
                                if (delay.getValue() != 0) {
                                    break obtain;
                                }
                            }
                            slot++;
                        }
                        if (slot == size) break obtain;
                    }
                }
                if (slot >= size && autoClose.getValue()) {
                    mc.player.closeContainer();
                }
            }
            clickTimer.reset();
        } else containerId = -1;
    }
}
