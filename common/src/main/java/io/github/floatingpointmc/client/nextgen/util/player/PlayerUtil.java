/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * mc.gameMode program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * mc.gameMode program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with mc.gameMode program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.util.player;

import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec2;
import org.apache.commons.lang3.mutable.MutableObject;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

@Log4j2
@UtilityClass
public class PlayerUtil {
    private static final Minecraft mc = Minecraft.getInstance();

    static {
        StandaloneEventAPI.getApi().register(PlayerUtil.class);
    }

    public static void init() {
        log.info("Loaded player utilities.");
    }

    public static void addMessage(@NotNull Component component) {
        mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Float] ")
                .withColor(TextColor.LIGHT_PURPLE)
                .append(component)
        );
    }

    public static Vec2 getPlayerInput() {
        assert mc.player != null;
        int forward = MathUtil.impulse(mc.player.input.keyPresses.forward(), mc.player.input.keyPresses.backward());
        int strafe = MathUtil.impulse(mc.player.input.keyPresses.left(), mc.player.input.keyPresses.right());
        return new Vec2(strafe, forward).normalized().rotate(mc.player.getYRot() * Mth.DEG_TO_RAD);
    }

    public static boolean isMoving() {
        return getPlayerInput().length() >= 1e-4;
    }

    public static double getJumpPower(double scale) {
        assert mc.player != null;
        return (float) (mc.player.getAttributeValue(Attributes.JUMP_STRENGTH)
                * mc.player.getBlockJumpFactor()
                + (mc.player.hasEffect(MobEffects.JUMP_BOOST) ? 0.1F * (Objects.requireNonNull(mc.player.getEffect(MobEffects.JUMP_BOOST)).getAmplifier() + 1.0F) : 0.0F))
                * scale;
    }

    public static boolean isUsingItemServerSide() {
        return true;
    }

    public static double getBaseMovementSpeed() {
        assert mc.player != null;
        double base = mc.player.isSprinting() ? 0.2873 : 0.215859;
        if (mc.player.hasEffect(MobEffects.SPEED)) {
            base += 0.2 * (Objects.requireNonNull(mc.player.getEffect(MobEffects.SPEED)).getAmplifier() + 1);
        }
        return base;
    }

    public static InteractionResult interact(@NotNull Rotation rotation, @NotNull InteractionHand hand) {
        assert mc.gameMode != null && mc.level != null && mc.player != null;
        if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR) {
            return InteractionResult.PASS;
        }

        mc.gameMode.ensureHasSentCarriedItem();
        MutableObject<InteractionResult> interactionResult = new MutableObject<>();
        mc.gameMode.startPrediction(mc.level, sequence -> {
            assert mc.gameMode != null && mc.level != null && mc.player != null;
            ServerboundUseItemPacket packet = new ServerboundUseItemPacket(hand, sequence, rotation.yaw(), rotation.pitch());
            ItemStack itemStack = mc.player.getItemInHand(hand);
            if (mc.player.getCooldowns().isOnCooldown(itemStack)) {
                interactionResult.setValue(InteractionResult.PASS);
                return packet;
            }

            InteractionResult resultHolder = itemStack.use(mc.level, mc.player, hand);
            ItemStack result;
            if (resultHolder instanceof InteractionResult.Success success) {
                result = Objects.requireNonNullElseGet(success.heldItemTransformedTo(), () -> {
                    assert mc.player != null;
                    return mc.player.getItemInHand(hand);
                });
            } else {
                result = mc.player.getItemInHand(hand);
            }

            if (result != itemStack) {
                mc.player.setItemInHand(hand, result);
            }

            interactionResult.setValue(resultHolder);
            return packet;
        });
        return interactionResult.get();
    }
}
