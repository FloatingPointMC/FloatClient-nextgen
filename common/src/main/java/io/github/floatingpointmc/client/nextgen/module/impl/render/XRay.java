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

package io.github.floatingpointmc.client.nextgen.module.impl.render;

import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

public class XRay extends Module {
    private static final Set<Block> ORES = Set.of(
            Blocks.ANCIENT_DEBRIS, Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE,
            Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
            Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
            Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE
    );
    private static volatile int fade;
    private final Slider opacity = new Slider("opacity", 0.8, 0, 1, 0.01);
    private int pendingFade;
    private int stableTicks;

    public XRay() {
        super("xray", Category.RENDER);
        addArguments(opacity);
    }

    // Each worker uses one opacity snapshot for the entire section.
    public static final class SectionFade {
        private static final ThreadLocal<SectionFade> CURRENT = new ThreadLocal<>();
        public final int amount = fade;
        private boolean ore;

        public static void begin() {
            CURRENT.set(new SectionFade());
        }

        public static SectionFade current() {
            return CURRENT.get();
        }

        public static SectionFade finish() {
            SectionFade section = CURRENT.get();
            CURRENT.remove();
            return section;
        }

        public boolean translucent() {
            return amount != 0 && !ore;
        }

        public void select(BlockState state) {
            ore = amount != 0 && ORES.contains(state.getBlock());
        }

        public boolean exposeFace(BlockState state, BlockState neighbor) {
            return ore && ORES.contains(state.getBlock()) && !ORES.contains(neighbor.getBlock());
        }
    }

    @Override
    protected void onEnable() {
        pendingFade = (int) Math.round(opacity.getValue() * 255);
        applyFade(pendingFade);
    }

    @Override
    protected void onDisable() {
        applyFade(0);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        // Wait for the slider to settle before rebuilding all visible sections.
        int value = (int) Math.round(opacity.getValue() * 255);
        if (value != pendingFade) {
            pendingFade = value;
            stableTicks = 3;
        } else if (stableTicks > 0 && --stableTicks == 0) {
            applyFade(value);
        }
    }

    private static void applyFade(int value) {
        if (fade == value) return;
        fade = value;
        if (mc.level != null) mc.levelExtractor.allChanged();
    }
}
