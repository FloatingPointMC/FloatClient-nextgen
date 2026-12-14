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

import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class AntiVoid extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "ncp");
    private final Slider threshold = new Slider("threshold", 5, 1, 10, 0.01);

    public AntiVoid() {
        super("antivoid", Category.MOVEMENT);
        addArguments(mode, threshold);
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent event) {
        assert mc.player != null;
        if (PlayerUtil.fallDistance > threshold.getValue() && BlockUtil.isBelowVoid(mc.player.blockPosition())) {
            switch (mode.getValue()) {
                case "vanilla" -> mc.player.setPos(PlayerUtil.lastOnGround);
                case "ncp" -> {
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.position().add(0, 8, 0), false, false));
                }
            }
        }
    }


}
