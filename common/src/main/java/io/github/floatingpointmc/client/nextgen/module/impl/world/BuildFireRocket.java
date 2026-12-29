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

import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class BuildFireRocket extends Module {
    private final CheckBox delay = new CheckBox("delay", false);
    private int stage = 0;

    public BuildFireRocket() {
        super("buildfirerocket", Category.WORLD);
        addArguments(delay);
    }


    @Override
    protected void onEnable() {
        stage = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.gameMode == null) return;
        int slot = InventoryUtil.findBlockSlot();
        if (slot == -1) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("missing.block")).withColor(TextColor.RED));
            return;
        }
        if (!checkSpace()) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("missing.space")).withColor(TextColor.RED));
            return;
        }
        if (slot >= 9) {
            int freeSlot = InventoryUtil.findFreeHotbarSlot();
            mc.gameMode.handleContainerInput(0, slot, freeSlot, ContainerInput.SWAP, mc.player);
        }
        int oldSlot = mc.player.getInventory().getSelectedSlot();
        if (oldSlot != slot) {
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        }
        ItemStack stack = mc.player.getInventory().getItem(slot);
        BlockPos pos = mc.player.blockPosition().relative(mc.player.getDirection(), 1);
        while (stage < 5) {
            switch (stage) {
                case 0 ->
                        place((mc.player.getDirection() == Direction.EAST || mc.player.getDirection() == Direction.WEST) ? pos.north() : pos.east(), slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                case 1 -> place(pos, slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                case 2 ->
                        place((mc.player.getDirection() == Direction.EAST || mc.player.getDirection() == Direction.WEST) ? pos.south() : pos.west(), slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                case 3 -> place(pos.above(), slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                case 4 -> place(pos.above(2), slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            }
            stage++;
            if (delay.getValue() && stage <= 5) return;
        }
        if (oldSlot != slot) {
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(oldSlot));
        }
        destroy(pos);
        setEnabled(false);
    }

    private boolean checkSpace() {
        return true;
    }

    private void place(BlockPos pos, InteractionHand hand) {
        assert mc.gameMode != null && mc.player != null;
        BlockPos supporting = pos.below();
        Vec3 vec3 = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        Rotation rotation = RotationUtil.getRotationWithOffset(RotationUtil.wrap(RotationUtil.getRotationOffsetToVec(vec3), 180));
        mc.player.connection.send(new ServerboundMovePlayerPacket.PosRot(mc.player.position(), rotation.yaw(), rotation.pitch(), true, mc.player.horizontalCollision));
        mc.gameMode.useItemOn(mc.player, hand, new BlockHitResult(vec3, Direction.UP, supporting, false));
        mc.player.connection.send(new ServerboundClientTickEndPacket());
    }

    private void destroy(BlockPos pos) {
        assert mc.gameMode != null && mc.player != null;
        mc.gameMode.startDestroyBlock(pos, Direction.UP);
        mc.gameMode.destroyDelay = 0;
        mc.gameMode.destroyProgress = 1f;
        mc.player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, Direction.UP));
        //mc.gameMode.destroyBlock(pos);
    }
}
