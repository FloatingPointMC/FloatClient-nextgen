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

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.apache.commons.lang3.mutable.MutableObject;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

@Log4j2
@UtilityClass
public class InteractionUtil {
    private static final Minecraft mc = Minecraft.getInstance();
    @Getter
    private static boolean usingItem;
    private static boolean lastUsingItem;
    private static int actualSlot = 0;

    static {
        StandaloneEventAPI.getApi().register(InteractionUtil.class);
    }

    public static void init() {
        log.info("Loaded interaction utilities.");
    }

    public static void requestUsingItem(@NotNull InteractionHand hand) {
        assert mc.player != null;
        usingItem = true;
        mc.player.startUsingItem(hand);
    }

    public static InteractionResult useItem(@NotNull Rotation rotation, @NotNull InteractionHand hand) {
        assert mc.gameMode != null && mc.level != null && mc.player != null;
        if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR) {
            return InteractionResult.PASS;
        }

        mc.gameMode.ensureHasSentCarriedItem();
        MutableObject<InteractionResult> interactionResult = new MutableObject<>();
        mc.gameMode.startPrediction(mc.level, sequence -> {
            assert mc.gameMode != null && mc.level != null && mc.player != null;
            ServerboundUseItemPacket packet = new ServerboundUseItemPacket(hand, sequence, rotation.yaw(), rotation.pitch());
            ItemStack itemStack = hand == InteractionHand.OFF_HAND ? mc.player.getItemInHand(hand) : mc.player.getInventory().getItem(actualSlot);
            if (mc.player.getCooldowns().isOnCooldown(itemStack)) {
                interactionResult.setValue(InteractionResult.PASS);
                return packet;
            }

            InteractionResult resultHolder = itemStack.use(mc.level, mc.player, hand);
            ItemStack result;
            if (resultHolder instanceof InteractionResult.Success success) {
                result = Objects.requireNonNullElseGet(success.heldItemTransformedTo(), () -> {
                    assert mc.player != null;
                    return hand == InteractionHand.OFF_HAND ? mc.player.getItemInHand(hand) : mc.player.getInventory().getItem(actualSlot);
                });
            } else {
                result = hand == InteractionHand.OFF_HAND ? mc.player.getItemInHand(hand) : mc.player.getInventory().getItem(actualSlot);
            }

            if (result != itemStack) {
                if (hand == InteractionHand.OFF_HAND) {
                    mc.player.setItemInHand(hand, itemStack);
                } else {
                    mc.player.getInventory().setItem(actualSlot, result);
                }
            }

            interactionResult.setValue(resultHolder);
            return packet;
        });
        return interactionResult.get();
    }

    @EventHandler
    public static void onTick(TickEvent e) {
        if (mc.player != null) {
            usingItem = mc.options.keyUse.isDown();
        }
    }

    @EventHandler(-1)
    public static void onTicked(PlayerTickedEvent e) {
        assert mc.player != null && mc.gameMode != null;
        if (!usingItem) {
            if (lastUsingItem) {
                mc.gameMode.releaseUsingItem(mc.player);
            }
        }
        lastUsingItem = usingItem;
    }

    @EventHandler
    public static void onPacketSend(PacketSendEvent e) {
        if (e.packet instanceof ServerboundSetCarriedItemPacket packet) {
            actualSlot = packet.getSlot();
        }
    }

    @EventHandler
    public static void onPacketReceive(PacketReceiveEvent e) {
        if (e.packet instanceof ClientboundSetHeldSlotPacket(int slot)) {
            actualSlot = slot;
        }
    }
}
