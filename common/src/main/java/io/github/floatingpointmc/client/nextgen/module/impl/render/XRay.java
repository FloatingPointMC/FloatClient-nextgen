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
import io.github.floatingpointmc.client.nextgen.event.impl.client.WorldLoadEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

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
    private final CheckBox click = new CheckBox("click", false);
    private final Slider range = new Slider("range", 4, click::getValue, 0, 8, 0.01);
    private int pendingFade;
    private int stableTicks;
    private final ObjectSet<BlockPos> clicked = new ObjectOpenHashSet<>();

    public XRay() {
        super("xray", Category.RENDER);
        addArguments(opacity, click, range);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        clicked.clear();
    }

    @EventHandler
    public void onPlayerTicked(PlayerTickedEvent e) {
        if (click.getValue()) {
            assert mc.player != null;
            double r = range.getValue();
            r *= r;
            BlockPos self = mc.player.blockPosition();
            for (int x = -6; x < 6; x++) {
                for (int z = -6; z < 6; z++) {
                    for (int y = -6; y < 6; y++) {
                        BlockPos pos = self.offset(x, y, z);
                        if (mc.player.getEyePosition().distanceToSqr(new Vec3(pos)) > r) continue;
                        if (clicked.contains(pos)) continue;
                        clicked.add(pos);
                        if (BlockUtil.getBlock(pos) == Blocks.AIR) continue;
                        mc.player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, Direction.DOWN));
                        mc.player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.DOWN));
                    }
                }
            }
        }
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
