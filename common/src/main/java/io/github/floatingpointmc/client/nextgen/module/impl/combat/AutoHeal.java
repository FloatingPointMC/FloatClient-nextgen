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
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

public class AutoHeal extends Module {
    private final Slider delay = new Slider("delay", 500, 50, 1000, 50);
    private final Slider threshold = new Slider("threshold", 16, 1, 19, 1);
    private final CheckBox potato = new CheckBox("potato", true);
    private final CheckBox head = new CheckBox("head", true);
    private final CheckBox potion = new CheckBox("potion", true);
    private final CheckBox splashOnly = new CheckBox("splashonly", false, potion::getValue);
    private final Timer timer = new Timer();
    public static boolean working = false;

    public AutoHeal() {
        super("autoheal", Category.COMBAT);
        addArguments(delay, threshold, potato, head, potion, splashOnly);
    }

    @EventHandler(1) // Prior than InvManager
    public void onTick(PlayerTickedEvent e) {
        assert mc.player != null;
        working = false;
        if (timer.isComplete(delay.getValue().longValue())) {
            for (int i = 0; i < 36; i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (stack.is(Items.POTATO) && potato.getValue()) {
                    if (stack.getDisplayName().getString().equals("[Rage Potato]")) {
                        if (stack.getCount() > 1 || mc.player.getHealth() + mc.player.getAbsorptionAmount() <= threshold.getValue()) {
                            doFastEatOrThrow(i);
                            timer.reset();
                            break;
                        }
                    }
                } else if (stack.is(Items.PLAYER_HEAD) && head.getValue()) {
                    if (stack.getDisplayName().getString().contains("Head")) {
                        if (stack.getCount() > 1 || mc.player.getHealth() + mc.player.getAbsorptionAmount() <= threshold.getValue() - 2) {
                            doFastEatOrThrow(i);
                            timer.reset();
                            break;
                        }
                    }
                } else if ((stack.getItem() instanceof PotionItem || stack.getItem() instanceof SplashPotionItem) && potion.getValue()) {
                    if (!PlayerUtil.touchGround(1e-3)) return;
                    PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
                    if (contents != null && contents.hasEffects() && (contents.is(Potions.REGENERATION) || contents.is(Potions.STRONG_REGENERATION) || contents.is(Potions.STRONG_HEALING) || contents.is(Potions.HEALING)) && mc.player.getHealth() + mc.player.getAbsorptionAmount() <= threshold.getValue()) {
                        if (stack.getItem() instanceof SplashPotionItem || !splashOnly.getValue()) {
                            doFastEatOrThrow(i);
                            timer.reset();
                            break;
                        }
                    }
                }
            }
        }
    }

    private void doFastEatOrThrow(int slot) {
        assert mc.player != null;
        int oldSlot = mc.player.getInventory().getSelectedSlot();
        if (slot >= 9) {
            working = true;
            InventoryUtil.click(0, slot, slot = InventoryUtil.findFreeHotbarSlot(), ContainerInput.SWAP);
        }
        mc.player.getInventory().setSelectedSlot(slot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        mc.player.connection.send(new ServerboundMovePlayerPacket.PosRot(mc.player.position(), RotationUtil.getCurrentRotation().yaw(), 90, mc.player.onGround(), mc.player.horizontalCollision));
        InteractionUtil.useItem(new Rotation(RotationUtil.getCurrentRotation().yaw(), 90), InteractionHand.MAIN_HAND);
        mc.player.connection.send(new ServerboundClientTickEndPacket());
        mc.player.getInventory().setSelectedSlot(oldSlot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(oldSlot));
    }
}
