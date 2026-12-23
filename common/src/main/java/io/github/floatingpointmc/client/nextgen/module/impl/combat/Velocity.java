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

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class Velocity extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "jump", "noxz");
    private final SelectionList jumpWhen = new SelectionList("jumpwhen", "packet", () -> mode.isCurrent("jump"), "packet", "advanced", "hurttime");
    private final Slider jumpResetHurtTime = new Slider("hurttime", 9, () -> mode.isCurrent("jump") && jumpWhen.isCurrent("hurttime"), 1, 10, 1);
    private boolean receivedVelocity, isFallDamage;

    public Velocity() {
        super("velocity", Category.COMBAT);
        addArguments(mode, jumpResetHurtTime, jumpWhen);
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent event) {
        if (mc.player == null) return;
        if (event.packet instanceof ClientboundSetEntityMotionPacket(
                int id, Vec3 movement
        ) && id == mc.player.getId()) {
            switch (mode.getValue()) {
                case "vanilla" -> event.canceled = true;
                case "jump" -> {
                    switch (jumpWhen.getValue()) {
                        case "packet" -> receivedVelocity = true;
                        case "advanced" -> {
                            double velocityX = movement.x;
                            double velocityY = movement.y;
                            double velocityZ = movement.z;
                            isFallDamage = velocityX <= 1e-4 && velocityZ <= 1e-4 && velocityY < 0;
                        }
                    }
                }
                case "noxz" -> event.packet = new ClientboundSetEntityMotionPacket(id, movement.multiply(0, 1, 0));
            }
        }
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        assert mc.player != null;
        if (mode.isCurrent("jump")) {
            if (!mc.player.onGround()) return;
            if (mc.player.isInLava() || (mc.player.isOnFire() && !mc.player.fireImmune()) || mc.player.isInWater())
                return;
            boolean shouldJump = switch (jumpWhen.getValue()) {
                case "packet" -> receivedVelocity;
                case "advanced" -> mc.player.hurtTime == 9 && mc.player.isSprinting() && !isFallDamage;
                case "hurttime" -> mc.player.hurtTime >= jumpResetHurtTime.getValue();
                default -> throw new IllegalArgumentException("Won't happen");
            };
            if (shouldJump) {
                mc.player.jumpFromGround();
                receivedVelocity = false;
            }
        }
    }
}
