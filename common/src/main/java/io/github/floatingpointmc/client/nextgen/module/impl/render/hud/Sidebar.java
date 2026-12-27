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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;

import java.util.Comparator;
import java.util.List;

public final class Sidebar {
    private static final int PADDING = 10;
    private static final int HEADER = 25;
    private static final int ROW = 13;

    record Row(Component label, Component score, int scoreWidth) {}

    static final int GAP = 6, BOTTOM_MARGIN = 24;
    private final Component title;
    private final List<Row> rows;

    public Sidebar(Objective objective, Comparator<PlayerScoreEntry> order) {
        var font = Minecraft.getInstance().font;
        var board = objective.getScoreboard();
        var format = objective.numberFormatOrDefault(StyledFormat.NO_STYLE);
        // Keep styled components intact, including resource-pack glyphs and server-defined number formats.
        rows = board.listPlayerScores(objective).stream()
                .filter(entry -> !entry.isHidden()).sorted(order).limit(15)
                .map(entry -> {
                    var team = board.getPlayersTeam(entry.owner());
                    var label = FontRegistry.hudText(PlayerTeam.formatNameForTeam(team, entry.ownerName()));
                    var score = FontRegistry.hudText(entry.formatValue(format));
                    return new Row(label, score, font.width(score));
                }).toList();

        title = FontRegistry.hudText(objective.getDisplayName());
    }

    Component title() {
        return title;
    }

    List<Row> rows() {
        return rows;
    }

    public int height() {
        return HEADER + ROW * rows.size() + 7;
    }

    public void draw(GuiGraphicsExtractor graphics, int topRightBottom) {
        var font = Minecraft.getInstance().font;
        int titleWidth = font.width(title);
        int contentWidth = Math.max(80, titleWidth);
        for (Row row : rows) {
            int gap = row.scoreWidth > 0 ? 12 : 0;
            contentWidth = Math.max(contentWidth, font.width(row.label) + gap + row.scoreWidth);
        }
        int width = contentWidth + PADDING * 2;
        int height = height();
        int minimumTop = Math.max(BOTTOM_MARGIN, topRightBottom + GAP);
        int available = graphics.guiHeight() - BOTTOM_MARGIN - minimumTop;
        float scale = Math.min(1f, Math.min((graphics.guiWidth() - 12f) / width, available / (float) height));
        int top = Math.max(minimumTop, Math.round((graphics.guiHeight() - height * scale) / 2));
        int right = graphics.guiWidth() - 6;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(right - width * scale, top).scale(scale);
            BlurUtil.liquidGlass(graphics, RenderUtil.glassMask(graphics, 0, 0, width, height, GlassStyle.CARD, 255));
            RenderUtil.glass(graphics, 0, 0, width, height, GlassStyle.CARD, Colors.HUD);
            graphics.text(font, title, (width - titleWidth) / 2, 8, Colors.PRIMARY, true);
            graphics.fill(PADDING, HEADER - 5, width - PADDING, HEADER - 4, Colors.DIVIDER);
            int y = HEADER;
            for (Row row : rows) {
                graphics.text(font, row.label, PADDING, y, Colors.SECONDARY, true);
                if (row.scoreWidth > 0) {
                    graphics.text(font, row.score, width - PADDING - row.scoreWidth, y, Colors.CLICK_ACTIVE, true);
                }
                y += ROW;
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }
}
