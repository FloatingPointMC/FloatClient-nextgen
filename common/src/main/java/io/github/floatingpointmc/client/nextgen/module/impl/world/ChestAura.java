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

package io.github.floatingpointmc.client.nextgen.module.impl.world;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.WorldLoadEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ChestAura extends Module {
    private final CheckBox hide = new CheckBox("hide", false);
    private final CheckBox swing = new CheckBox("swing", true);
    private final ObjectArrayList<BlockPos> opened = new ObjectArrayList<>();
    private boolean opening;
    private Rotation targetRotation;

    public ChestAura() {
        super("chestaura", Category.WORLD);
        addArguments(hide, swing);
    }

    @EventHandler
    public void onLoad(WorldLoadEvent e) {
        opened.clear();
        opening = false;
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent e) {
        if (mc.player == null) return;
        if (e.packet instanceof ClientboundOpenScreenPacket packet) {
            opening = true;
            if (hide.getValue() && (packet.getType().equals(MenuType.GENERIC_9x3) || packet.getType().equals(MenuType.GENERIC_9x6))) {
                e.canceled = true;
                mc.player.containerMenu = packet.getType().create(packet.getContainerId(), mc.player.getInventory());
            }
        } else if (opening && e.packet instanceof ClientboundContainerClosePacket) {
            opening = false;
            if (!opened.isEmpty()) {
                opened.pop();
            }
        }
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent e) {
        if (e.packet instanceof ServerboundContainerClosePacket) {
            opening = false;
        }
    }

    @EventHandler
    public void onPlayerTicked(PlayerTickedEvent e) {
        if (targetRotation != null) RotationUtil.setCurrentRotation(targetRotation, 2);
        targetRotation = null;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (opening) return;
        Vec3 self = mc.player.getEyePosition(1.0F);
        for (int x = -5; x < 5; x++) {
            for (int y = -5; y < 5; y++) {
                for (int z = -5; z < 5; z++) {
                    BlockPos pos = mc.player.blockPosition().offset(x, y, z);
                    if (!opened.contains(pos) && BlockUtil.isChest(pos)) {
                        VoxelShape shape = Blocks.CHEST.defaultBlockState().getShape(mc.level, pos);
                        AABB boundingBox = shape.bounds().move(pos);
                        Vec3 hitVec = new Vec3(
                                Math.clamp(self.x, boundingBox.minX, boundingBox.maxX),
                                Math.clamp(self.y, boundingBox.minY, boundingBox.maxY),
                                Math.clamp(self.z, boundingBox.minZ, boundingBox.maxZ)
                        );
                        if (hitVec.distanceToSqr(self) > 20.25) continue;
                        PlayerUtil.addMessage(Component.literal("Opening chest at " + pos));
                        opened.push(pos);
                        opening = true;
                        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hitVec, Direction.UP, pos, false));
                        targetRotation = RotationUtil.getRotationWithOffset(RotationUtil.getRotationOffsetToVec(hitVec));
                        if (swing.getValue()) {
                            mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getInventory().getSelectedItem().getInteractAnimation(), false);
                        }
                        FloatClientNextgen.client.getViaVersionAccessor().sendUsingSwingPacket();
                    }
                }
            }
        }
    }
}
