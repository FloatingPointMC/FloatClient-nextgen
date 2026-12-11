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
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.jetbrains.annotations.Nullable;

public class FastBreak extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "potion");
    private final Slider amplifier = new Slider("amplifier", 2, 1, 5, 1);

    public FastBreak() {
        super("fastbreak", Category.WORLD);
        addArguments(mode, amplifier);
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.gameMode == null || mc.player == null) return;
        mc.gameMode.destroyDelay = 0;
        switch (mode.getValue()) {
            case "vanilla" -> {
                if (mc.gameMode.destroyProgress > (5 - amplifier.getValue().floatValue()) / 5) {
                    mc.gameMode.destroyProgress = 1;
                }
            }
            case "potion" -> mc.player.addEffect(new MobEffectInstance(MobEffects.HASTE, 1, amplifier.getValue().intValue()));
        }
    }

    @Override
    protected void onDisable() {
        if (mc.player != null) {
            mc.player.removeEffect(MobEffects.HASTE);
        }
    }
}
