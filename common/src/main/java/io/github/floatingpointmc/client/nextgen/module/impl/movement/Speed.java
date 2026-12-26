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

import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyboardInputEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.StepEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.player.SprintUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.floatingpointmc.client.nextgen.util.world.TimerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class Speed extends Module {
    public static boolean enabled;
    private final SelectionList mode = new SelectionList("mode", "ncphop", "ncphop", "jump", "watchdog", "onground", "custom");
    private final Slider amplifier = new Slider("amplifier", 2.0, () -> mode.isCurrent("onground") || mode.isCurrent("custom"), 1.0, 10.0, 0.1);
    private final Slider verticalAmplifier = new Slider("verticalamplifier", 1, () -> mode.isCurrent("custom"), 0.01, 10, 0.01);
    private final CheckBox immediatelyStop = new CheckBox("immediatelystop", true, () -> !mode.isCurrent("jump"));
    private int stage;
    private double moveSpeed;
    private boolean slow;
    private double lastY, currentY;
    private double stair;

    public Speed() {
        super("speed", Category.MOVEMENT);
        addArguments(mode, amplifier, verticalAmplifier, immediatelyStop);
    }

    @Override
    protected void onEnable() {
        stage = 0;
        enabled = true;
        if (mc.player != null) {
            lastY = mc.player.getY();
        }
    }

    @Override
    protected void onDisable() {
        enabled = false;
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent event) {
        if (mc.player == null || mc.level == null) return;
        if (mc.player.isInLiquid()) return;
        Vec3 movement = mc.player.getDeltaMovement();
        if (stair > 0) {
            stair -= 0.25;
        }
        if (PlayerUtil.isMoving()) {
            switch (mode.getValue()) {
                case "ncphop" -> {
                    stage++;
                    if (mc.player.onGround()) {
                        movement = new Vec3(movement.x, PlayerUtil.getJumpPower(0.950881), movement.z); // 0.3997 / 0.42F, maybe 0.9508809523809524
                        stage = 0;
                    }
                    if (stage <= 3) {
                        TimerUtil.append(1.15f);
                    }
                    mc.player.setDeltaMovement(movement);
                }
                case "watchdog" -> {
                    stage++;
                    if (PlayerUtil.touchGround(1e-2)) {
                        currentY = mc.player.getY();
                        if (lastY > currentY) {
                            stage = -10;
                            return;
                        }
                        if (stage < 0) {
                            if (mc.player.hurtTime == 0) return;
                        }
                        if (stair == 0) {
                            stage = 0;
                            movement = new Vec3(movement.x, PlayerUtil.getJumpPower(slow ? 1 : 0.969047), movement.z);
                            mc.player.setDeltaMovement(movement);
                            slow = mc.player.horizontalCollision;
                        }
                    } else if (mc.player.horizontalCollision) {
                        slow = true;
                    }
                    if (mc.player.hurtTime > 0) slow = false;
                    if (!slow) {
                        switch (stage) {
                            case 0 -> TimerUtil.append(1.89f);
                            case 1 -> TimerUtil.append(1.5f);
                            case 2 -> TimerUtil.append(1.2f);
                        }
                    }
                }
                case "custom" -> {
                    if (mode.isCurrent("custom") && PlayerUtil.touchGround(1e-4)) {
                        double jumpFactor = PlayerUtil.getJumpPower(verticalAmplifier.getValue());
                        if (mc.player.horizontalCollision)
                            jumpFactor = Math.max(PlayerUtil.getJumpPower(1), jumpFactor);
                        movement = new Vec3(movement.x, jumpFactor, movement.z);
                    }
                    mc.player.setDeltaMovement(movement);
                }
            }
        } else if (immediatelyStop.getValue()) {
            mc.player.setDeltaMovement(movement.multiply(0, 1, 0));
        }
    }

    @EventHandler
    public void onKeyboardInput(KeyboardInputEvent e) {
        assert mc.player != null;
        if (mode.isCurrent("jump") && PlayerUtil.isMoving()) {
            e.keyPresses = new Input(e.keyPresses.forward(), e.keyPresses.backward(), e.keyPresses.left(), e.keyPresses.right(), true, e.keyPresses.shift(), e.keyPresses.sprint());
        }
    }

    @EventHandler
    public void onPacketReceived(PacketReceiveEvent e) {
        if (mc.player == null) return;
        if ((e.packet instanceof ClientboundTeleportEntityPacket packet && packet.id() == mc.player.getId()) || e.packet instanceof ClientboundPlayerPositionPacket) {
            stage = -10;
            slow = true;
        }
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        assert mc.player != null;
        if (PlayerUtil.isMoving()) {
            switch (mode.getValue()) {
                case "ncphop" -> {
                    switch (stage) {
                        case 0 -> moveSpeed = PlayerUtil.getBaseMovementSpeed() * 2.305f;
                        case 1 -> moveSpeed = PlayerUtil.getBaseMovementSpeed() * 1.55f;
                        case 2 -> moveSpeed = PlayerUtil.getBaseMovementSpeed() * 1.23f;
                        default -> moveSpeed -= moveSpeed / 159.9;
                    }
                    moveSpeed = Math.max(moveSpeed, PlayerUtil.getBaseMovementSpeed());
                    if (stage <= 2) {
                        Block block = BlockUtil.getBlock(mc.player.getBlockPosBelowThatAffectsMyMovement());
                        if (block.equals(Blocks.ICE) || block.equals(Blocks.PACKED_ICE) || block.equals(Blocks.BLUE_ICE) || block.equals(Blocks.FROSTED_ICE)) {
                            moveSpeed *= 1.05f;
                        }
                    }
                    e.setSpeed(moveSpeed);
                }
                case "watchdog" -> {
                    switch (stage) {
                        case 0 -> {
                            moveSpeed = Math.clamp(moveSpeed * 1.89, PlayerUtil.getBaseMovementSpeed(), PlayerUtil.getBaseMovementSpeed() * 2.0565);
                            lastY = currentY;
                        }
                        case 1 -> moveSpeed = PlayerUtil.getBaseMovementSpeed() * 1.4428;
                        case 2 -> moveSpeed = PlayerUtil.getBaseMovementSpeed() * 1.435;
                        default -> moveSpeed -= 0.002192;
                    }
                    // if (lastSlowHop) moveSpeed *= 0.91;
                    moveSpeed = Math.max(moveSpeed, PlayerUtil.getBaseMovementSpeed());
                    if (slow) {
                        moveSpeed = 0.2;
                        SprintUtil.requestStopSprinting();
                    }
                    if (stage >= 0) e.setSpeed(moveSpeed);
                }
                case "onground", "custom" -> e.setSpeed(PlayerUtil.getBaseMovementSpeed() * amplifier.getValue());
            }
        } else {
            if (immediatelyStop.getValue()) {
                e.setSpeed(moveSpeed = 0);
            }
        }
    }

    @EventHandler
    public void onStep(StepEvent e) {
        if (e.stepHeight == 0.5) {
            stair = 0.75;
        }
    }
}
