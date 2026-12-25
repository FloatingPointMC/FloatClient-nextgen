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

import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

@Log4j2
@UtilityClass
public class PlayerUtil {
    private final Minecraft mc = Minecraft.getInstance();
    public double fallDistance;
    public Vec3 lastOnGround;
    private double lastSendY;

    static {
        StandaloneEventAPI.getApi().register(PlayerUtil.class);
    }

    public void init() {
        log.info("Loaded player utilities.");
    }

    public void addMessage(@NotNull Component component) {
        addMessage(component, FloatClientNextgen.NAME);
    }

    public void addMessage(@NotNull Component component, @NotNull String prefix) {
        Component message = Component.literal(prefix.isBlank() ? "" : "[" + prefix + "] ")
                .withColor(TextColor.LIGHT_PURPLE)
                .append(component);
        if (mc.isSameThread()) {
            if (mc.gui != null) {
                mc.gui.hud.getChat().addClientSystemMessage(message);
            }
        } else {
            mc.execute(() -> {
                if (mc.gui != null) {
                    mc.gui.hud.getChat().addClientSystemMessage(message);
                }
            });
        }
    }

    public Vec2 getPlayerInput() {
        assert mc.player != null;
        int forward = MathUtil.impulse(mc.player.input.keyPresses.forward(), mc.player.input.keyPresses.backward());
        int strafe = MathUtil.impulse(mc.player.input.keyPresses.left(), mc.player.input.keyPresses.right());
        return new Vec2(strafe, forward).normalized().rotate(mc.player.getYRot() * Mth.DEG_TO_RAD);
    }

    public boolean isMoving() {
        return getPlayerInput().length() >= 1e-4;
    }

    public double getJumpPower(double scale) {
        assert mc.player != null;
        return (float) (mc.player.getAttributeValue(Attributes.JUMP_STRENGTH)
                * mc.player.getBlockJumpFactor()
                + (mc.player.hasEffect(MobEffects.JUMP_BOOST) ? 0.1F * (Objects.requireNonNull(mc.player.getEffect(MobEffects.JUMP_BOOST)).getAmplifier() + 1.0F) : 0.0F))
                * scale;
    }

    public double getBaseMovementSpeed() {
        assert mc.player != null;
        double base = mc.player.isSprinting() ? 0.2873 : 0.215859;
        if (mc.player.hasEffect(MobEffects.SPEED)) {
            base += 0.1 * (Objects.requireNonNull(mc.player.getEffect(MobEffects.SPEED)).getAmplifier() + 1);
        }
        return base;
    }

    public boolean touchGround(double offset) {
        assert mc.level != null && mc.player != null;
        return mc.level.getCollisions(mc.player, mc.player.getBoundingBox().move(0, -offset, 0)).iterator().hasNext();
    }

    @EventHandler(-2)
    public void onPre(PreMotionEvent e) {
        assert mc.player != null;
        if (mc.player.onGround()) {
            fallDistance = 0;
            lastOnGround = mc.player.position();
        } else if (e.y < lastSendY) fallDistance += lastSendY - e.y;
        lastSendY = e.y;
    }
}
