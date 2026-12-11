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

import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.jetbrains.annotations.Nullable;

public class NoSlow extends Module {
    public static boolean enabled;
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "ncp", "oncp");

    public NoSlow() {
        super("noslow", Category.MOVEMENT);
        addArguments(mode);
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
    public void onPreMotion(PreMotionEvent e) {
        assert mc.player != null;
        if (mc.player.isUsingItem()) {
            switch (mode.getValue()) {
                case "ncp" ->
                        mc.player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM, BlockPos.ZERO, Direction.DOWN));
            }
        }
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        assert mc.player != null && mc.level != null;
        if (mc.player.isUsingItem()) {
            switch (mode.getValue()) {
                case "ncp", "oncp" -> {
                    BlockStatePredictionHandler predictionHandler = mc.level.getBlockStatePredictionHandler().startPredicting();
                    mc.player.connection.send(new ServerboundUseItemPacket(mc.player.getUsedItemHand(), predictionHandler.currentSequence(), RotationUtil.getCurrentRotation().yaw(), RotationUtil.getCurrentRotation().pitch()));
                    predictionHandler.close();
                }
            }
        }
    }

    public static boolean shouldSlow() {
        return false;
    }
}
