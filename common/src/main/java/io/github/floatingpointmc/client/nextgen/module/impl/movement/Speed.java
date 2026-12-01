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
import io.github.floatingpointmc.client.nextgen.event.impl.entity.EntityTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.floatingpointmc.client.nextgen.util.world.TimerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class Speed extends Module {
    private final SelectionList mode = new SelectionList("mode", "ncphop", "ncphop", "jump", "onground", "custom");
    private final Slider amplifier = new Slider("amplifier", 2.0, () -> mode.isCurrent("onground") || mode.isCurrent("custom"), 1.0, 10.0, 0.1);
    private final Slider verticalAmplifier = new Slider("verticalamplifier", 1, () -> mode.isCurrent("custom"), 0.01, 10, 0.01);
    private final CheckBox immediatelyStop = new CheckBox("immediatelystop", true, () -> !mode.isCurrent("jump"));
    private int stage;
    private double moveSpeed;

    public Speed() {
        super("speed", Category.MOVEMENT);
        addArguments(mode, amplifier, verticalAmplifier, immediatelyStop);
    }

    @Override
    protected void onEnable() {
        stage = 0;
    }


    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onEntityTicked(EntityTickedEvent event) {
        if (mc.player == null) return;
        if (mc.player.isInLiquid()) return;
        Vec3 movement = mc.player.getDeltaMovement();
        if (PlayerUtil.isMoving()) {
            switch (mode.getValue()) {
                case "ncphop" -> {
                    if (mc.player.onGround()) {
                        movement = new Vec3(movement.x, PlayerUtil.getJumpPower(0.950881), movement.z); // 0.3997 / 0.42F, maybe 0.9508809523809524
                        stage = 0;
                    }
                    switch (stage) {
                        case 0 -> {
                            TimerUtil.append(1.15f);
                            moveSpeed = 0.2873 * 2.305f;
                        }
                        case 1 -> moveSpeed = 0.2873 * 1.55f;
                        case 2 -> moveSpeed = 0.2873 * 1.23f;
                        default -> moveSpeed -= moveSpeed / 159.9;
                    }
                    moveSpeed = Math.max(moveSpeed, 0.2873);
                    if (stage <= 2) {
                        Block block = BlockUtil.getBlock(mc.player.getBlockPosBelowThatAffectsMyMovement());
                        if (block.equals(Blocks.ICE) || block.equals(Blocks.PACKED_ICE) || block.equals(Blocks.BLUE_ICE) || block.equals(Blocks.FROSTED_ICE)) {
                            moveSpeed *= 1.05f;
                        }
                    }
                    Vec2 speed = PlayerUtil.getPlayerInput().scale((float) moveSpeed);
                    mc.player.setDeltaMovement(new Vec3(speed.x, movement.y, speed.y));
                    stage++;
                }
                case "custom", "onground" -> {
                    if (mode.isCurrent("custom") && mc.player.onGround()) {
                        movement = new Vec3(movement.x, PlayerUtil.getJumpPower(verticalAmplifier.getValue()), movement.z);
                    }
                    Vec2 speed = PlayerUtil.getPlayerInput().scale(amplifier.getValue().floatValue());
                    mc.player.setDeltaMovement(new Vec3(speed.x, movement.y, speed.y));
                    stage++;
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
}
