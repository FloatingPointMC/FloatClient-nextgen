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

import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyboardInputEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.MoveEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.combat.KillAura;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class TargetStrafe extends Module {
    private final Slider range = new Slider("range", 1.5, 0.1, 3.0, 0.01);
    private final CheckBox keyOnly = new CheckBox("keyonly", false);
    private final KeyMapping keyMapping;
    private boolean left;

    public TargetStrafe() {
        super("targetstrafe", Category.MOVEMENT);
        addArguments(range, keyOnly);
        keyMapping = FloatClientNextgen.registerKeyMapping("targetstrafe", InputConstants.KEY_SPACE);
    }

    @EventHandler(-2)
    public void onMove(MoveEvent e) {
        if (KillAura.focusedEntity == null) {
            return;
        }
        assert mc.player != null;
        if (keyOnly.getValue() && !keyMapping.isDown()) return;
        if ((BlockUtil.isBelowVoid(mc.player.blockPosition()) && !Fly.enabled) || mc.player.horizontalCollision) {
            left = !left;
        }
        double xDist = KillAura.focusedEntity.getX() - mc.player.getX();
        double zDist = KillAura.focusedEntity.getZ() - mc.player.getZ();
        double dist = Math.hypot(xDist, zDist);
        double moveSpeed = Math.hypot(e.moveVector.x, e.moveVector.z);

        Vec2 move = new Vec2(left ? 1 : -1, Math.clamp((float) ((dist - range.getValue()) / range.getValue()), -1.0f, 1.0f))
                .normalized()
                .rotate(Mth.atan2(zDist, xDist) - 90 * Mth.DEG_TO_RAD)
                .scale((float) moveSpeed);
        e.moveVector = new Vec3(move.x, e.moveVector.y, move.y);
    }

    @EventHandler
    public void onKeyboardInput(KeyboardInputEvent e) {
        if (e.keyPresses.left()) left = true;
        if (e.keyPresses.right()) left = false;
    }
}
