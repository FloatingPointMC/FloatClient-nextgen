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

package io.github.floatingpointmc.client.nextgen.module.impl.combat;

import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoHeal extends Module {
    private final Slider delay = new Slider("delay", 500, 50, 1000, 50);
    private final Slider threshold = new Slider("threshold", 16, 1, 19, 1);
    private final Timer timer = new Timer();

    public AutoHeal() {
        super("autoheal", Category.COMBAT);
        addArguments(delay, threshold);
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent e) {
        assert mc.player != null;
        if (timer.isComplete(delay.getValue().longValue())) {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (stack.is(Items.POTATO)) {
                    if (stack.getDisplayName().getString().equals("[Rage Potato]")) {
                        if (stack.getCount() > 1 || mc.player.getHealth() + mc.player.getAbsorptionAmount() <= threshold.getValue()) {
                            doFastEat(i);
                            timer.reset();
                        }
                    }
                } else if (stack.is(Items.PLAYER_HEAD)) {
                    if (stack.getDisplayName().getString().equals("[Golden Head]")) {
                        if (stack.getCount() > 1 || mc.player.getHealth() + mc.player.getAbsorptionAmount() <= threshold.getValue() - 2) {
                            doFastEat(i);
                            timer.reset();
                        }
                    }
                }
            }
        }
    }

    private void doFastEat(int slot) {
        assert mc.player != null;
        int oldSlot = mc.player.getInventory().getSelectedSlot();
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        InteractionUtil.useItem(new Rotation(RotationUtil.getCurrentRotation().yaw(), 90), InteractionHand.MAIN_HAND);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(oldSlot));

    }
}
