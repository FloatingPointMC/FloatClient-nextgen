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

import io.github.floatingpointmc.client.nextgen.event.impl.player.StepEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jetbrains.annotations.Nullable;

public class Step extends Module {
    private static final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "watchdog");
    public static Slider height = new Slider("height", 1, 1, 2.5, 0.5);
    private static final double[][] offsets = new double[][]{new double[]{}, new double[]{0.39, 0.6938}, new double[]{0.42, 0.7532}, new double[]{0.42, 0.7532, 1.01, 1.093, 1.015}, new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652}, new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652, 1.869}, new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652, 1.869, 2.019, 1.919}};
    public static boolean enabled;

    public Step() {
        super("step", Category.MOVEMENT);
        addArguments(mode, height);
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
    public void onStep(StepEvent event) {
        assert mc.player != null;
        if (mode.isCurrent("watchdog")) {
            if (Speed.enabled && Speed.mode.isCurrent("watchdog")) {
                if (Math.abs(event.stepHeight - 1) <= 1e-4) {
                    event.canceled = true;
                    return;
                }
            }
            if (!mc.player.onGround() || mc.player.isInLiquid()) {
                if (event.stepHeight >= 6.0001) {
                    event.canceled = true;
                    return;
                }
            }
            double stepHeight = event.stepHeight;
            double[] offsets = Step.offsets[getIndex(stepHeight)];
            for (double offset : offsets) {
                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.position().add(0, offset, 0), mc.player.onGround(), mc.player.horizontalCollision));
                mc.player.connection.send(new ServerboundClientTickEndPacket());
            }
        }
    }

    private static int getIndex(double height) {
        if (height > 0.6f) {
            if (height < 0.8751) {
                return 1;
            } else if (height < 1.0001) {
                return 2;
            } else if (height < 1.5001) {
                return 3;
            } else if (height < 1.8751) {
                return 4;
            } else if (height < 2.0001) {
                return 5;
            } else if (height < 2.5001) {
                return 6;
            }
        }
        return 0;
    }
}
