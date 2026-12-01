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

import io.github.floatingpointmc.client.nextgen.event.impl.entity.EntityTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class Fly extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "motion", "zoom");
    private final Slider amplifier = new Slider("Amplifier", 1, () -> mode.isCurrent("motion"), 0.1, 10, 0.1);
    private int stage;
    private double moveSpeed;
    private boolean isFlying;

    public Fly() {
        super("fly", Category.MOVEMENT);
        addArguments(mode, amplifier);
    }

    @Override
    protected void onEnable() {
        stage = 0;
    }

    @Override
    protected void onDisable() {
        assert mc.player != null;
        if (mc.player.isFallFlying() && !isFlying) mc.player.stopFallFlying();
    }

    @EventHandler
    public void onPreMotion(@NotNull EntityTickedEvent e) {
        assert mc.player != null;
        switch (mode.getValue()) {
            case "motion" -> {
                if (mc.player.input.keyPresses.jump()) {
                    mc.player.yya = (float) (0.42F * amplifier.getValue());
                } else if (mc.player.input.keyPresses.shift()) {
                    mc.player.yya = (float) (-0.42F * amplifier.getValue());
                } else mc.player.yya = 0;
            }
            case "zoom" -> {
                float y = 0;
                if (stage == 0) {
                    if (!mc.player.onGround()) return;
                    if (mc.player.hurtTime > 0) {
                        stage = 1;
                        return;
                    }
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + 4, mc.player.getZ(), false, mc.player.horizontalCollision));
                    mc.player.connection.send(new ServerboundClientTickEndPacket());
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY(), mc.player.getZ(), true, mc.player.horizontalCollision));
                    mc.player.connection.send(new ServerboundClientTickEndPacket());
                    y = 0.42F;
                }
                switch (stage) {
                    case 0:
                        moveSpeed = (mc.player.hasEffect(MobEffects.SPEED) ? 0.278 : 0.5072) * 2.11;
                        break;
                    case 1:
                        moveSpeed *= (mc.player.hasEffect(MobEffects.SPEED) ? 1.38 : 2.1299);
                        break;
                    case 2:
                        moveSpeed *= 0.98;
                    default:
                        moveSpeed -= moveSpeed / 159.9;
                        moveSpeed = Math.max(moveSpeed, 0.2873);
                        break;
                }
                stage++;
                Vec2 speed = PlayerUtil.getPlayerInput().scale((float) moveSpeed);
                if (speed.length() < 1e-4) moveSpeed = 0.2873;
                mc.player.setDeltaMovement(new Vec3(speed.x, y, speed.y));
            }
        }
    }
}
