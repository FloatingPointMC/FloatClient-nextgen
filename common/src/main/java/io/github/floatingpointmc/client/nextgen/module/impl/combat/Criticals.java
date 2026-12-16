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

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.AttackEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.Fly;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.Speed;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

public class Criticals extends Module {
    private static final SelectionList mode = new SelectionList("mode", "packet", "packet", "minis", "noground");
    private static final Slider hurtTime = new Slider("hurttime", 10, 1, 10, 1);
    private static final double[] mysteriousOffsets = new double[]{0.0042, 0.0011};
    public static boolean enabled;

    public Criticals() {
        super("criticals", Category.COMBAT);
        addArguments(mode, hurtTime);
    }

    @Override
    protected void onEnable() {
        enabled = true;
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
    public void onAttack(AttackEvent e) {
        crit(e.target);
    }

    public static void crit(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return;
        if (living.hurtTime > hurtTime.getValue()) return;
        assert mc.player != null;
        if (mc.player.input.keyPresses.jump() || Speed.enabled || Fly.enabled) return;
        switch (mode.getValue()) {
            case "packet" -> {
                if (mc.player.onGround()) {
                    for (final double offset : mysteriousOffsets) {
                        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY() + offset, mc.player.getZ(), false, mc.player.horizontalCollision));
                        mc.player.connection.send(new ServerboundClientTickEndPacket());
                    }
                }
            }
            case "minis" -> {
                if (mc.player.onGround()) {
                    mc.player.setPos(mc.player.getX(), mc.player.getY() + 0.25, mc.player.getZ());
                }
            }
        }
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent e) {
        if (mode.isCurrent("noground")) {
            if (e.packet instanceof ServerboundMovePlayerPacket packet) {
                switch (packet) {
                    case ServerboundMovePlayerPacket.Pos pos ->
                            e.packet = new ServerboundMovePlayerPacket.Pos(pos.getX(0), pos.getY(0), pos.getZ(0), false, pos.horizontalCollision());
                    case ServerboundMovePlayerPacket.Rot rot ->
                            e.packet = new ServerboundMovePlayerPacket.Rot(rot.getYRot(0), rot.getXRot(0), false, rot.horizontalCollision());
                    case ServerboundMovePlayerPacket.PosRot posRot ->
                            e.packet = new ServerboundMovePlayerPacket.PosRot(posRot.getX(0), posRot.getY(0), posRot.getZ(0), posRot.getYRot(0), posRot.getXRot(0), false, posRot.horizontalCollision());
                    case ServerboundMovePlayerPacket.StatusOnly statusOnly ->
                            e.packet = new ServerboundMovePlayerPacket.StatusOnly(false, statusOnly.horizontalCollision());
                    default -> throw new IllegalStateException("Unexpected value: " + packet);
                }
            }
        }
    }
}
