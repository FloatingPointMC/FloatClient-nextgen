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

package io.github.floatingpointmc.client.nextgen.module.impl.player;

import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;

public class Regen extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "potion");
    private final CheckBox keepAbsorption = new CheckBox("keepabsorption", true);

    public Regen() {
        super("regen", Category.PLAYER);
        addArguments(mode, keepAbsorption);
    }

    @EventHandler
    public void onPre(PreMotionEvent e) {
        assert mc.player != null;
        if (keepAbsorption.getValue() && mc.player.hasEffect(MobEffects.ABSORPTION)) return;
        if (mc.player.getHealth() + 1 < mc.player.getMaxHealth()) {
            if (!mc.player.hasEffect(MobEffects.REGENERATION) && mode.isCurrent("potion")) {
                return;
            }
            for (int i = 0; i < 31; i++) {
                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.position(), false, mc.player.horizontalCollision));
            }
        }
    }
}
