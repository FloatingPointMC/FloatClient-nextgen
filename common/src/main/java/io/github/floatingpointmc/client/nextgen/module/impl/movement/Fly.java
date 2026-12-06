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

package io.github.floatingpointmc.client.nextgen.module.impl.movement;

import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class Fly extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "motion", "zoom");
    private final SelectionList damageMode = new SelectionList("damagemode", "vanilla", () -> mode.isCurrent("zoom"), "vanilla", "watchdog");
    private final Slider amplifier = new Slider("Amplifier", 1, () -> mode.isCurrent("motion"), 0.1, 10, 0.1);
    private int stage;
    private double moveSpeed;

    public Fly() {
        super("fly", Category.MOVEMENT);
        addArguments(mode, damageMode, amplifier);
    }

    @Override
    protected void onEnable() {
        stage = 0;
    }

    @Override
    protected void onDisable() {
        assert mc.player != null;
        mc.player.getAbilities().flying = false;
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onTicked(@NotNull PlayerTickedEvent e) {
        assert mc.player != null;
        switch (mode.getValue()) {
            case "vanilla" -> mc.player.getAbilities().flying = true;
            case "motion" -> {
                float y = 0;
                if (mc.player.input.keyPresses.jump()) {
                    y = (float) (0.42F * amplifier.getValue());
                }
                if (mc.player.input.keyPresses.shift()) {
                    y -= (float) (-0.42F * amplifier.getValue());
                }
                Vec3 deltaMove = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(new Vec3(deltaMove.x, y, deltaMove.z));
            }
            case "zoom" -> {
                float y = 0;
                if (stage == 0) {
                    if (!mc.player.onGround()) {
                        return;
                    }
                    if (mc.player.hurtTime <= 0) {
                        switch (damageMode.getValue()) {
                            case "vanilla" -> {
                                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + 4, mc.player.getZ(), false, mc.player.horizontalCollision));
                                mc.player.connection.send(new ServerboundClientTickEndPacket());
                            }
                            case "watchdog" -> {
                                for (int i = 0; i < 50; i++) {
                                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + 0.0625f, mc.player.getZ(), false, mc.player.horizontalCollision));
                                    mc.player.connection.send(new ServerboundClientTickEndPacket());
                                    if (i != 49) {
                                        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + 3.25e-4, mc.player.getZ(), false, mc.player.horizontalCollision));
                                        mc.player.connection.send(new ServerboundClientTickEndPacket());
                                    }
                                }
                            }
                        }
                        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY(), mc.player.getZ(), true, mc.player.horizontalCollision));
                        mc.player.connection.send(new ServerboundClientTickEndPacket());
                    }
                    y = 0.42F;
                }
                stage++;
                Vec3 deltaMove = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(new Vec3(deltaMove.x, y, deltaMove.z));
                mc.player.setPos(mc.player.position().add(0, (stage % 2 == 0 ? 3.25e-4 : -3.25e-4), 0));
            }
        }
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        assert mc.player != null;
        if (PlayerUtil.isMoving()) {
            switch (mode.getValue()) {
                case "motion" -> {
                    moveSpeed = amplifier.getValue() * PlayerUtil.getBaseMovementSpeed();
                    e.setSpeed(moveSpeed);
                }
                case "zoom" -> {
                    switch (stage) {
                        case 0 -> moveSpeed = 0;
                        case 1 ->
                                moveSpeed = (mc.player.hasEffect(MobEffects.SPEED) ? 1.26 : 2.15) * PlayerUtil.getBaseMovementSpeed();
                        case 2 -> moveSpeed *= (mc.player.hasEffect(MobEffects.SPEED) ? 1.38 : 2.15);
                        default -> moveSpeed -= moveSpeed / 159.9;
                    }
                    if (mc.player.horizontalCollision) moveSpeed = 0.0;
                    moveSpeed = Math.max(moveSpeed, PlayerUtil.getBaseMovementSpeed());
                    e.setSpeed(moveSpeed);
                }
            }
        } else {
            e.setSpeed(moveSpeed = 0);
        }
    }
}
