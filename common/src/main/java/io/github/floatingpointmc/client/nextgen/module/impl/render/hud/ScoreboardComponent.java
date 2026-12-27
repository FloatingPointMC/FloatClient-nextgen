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

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ScoreboardComponent implements DraggableComponent {
    private static final int PADDING = 10;
    private static final int SERVER_HEADER = 25;
    private static final int SERVER_ROW = 13;
    private static final float FAKE_TITLE_SIZE = 5.4f;
    private static final float FAKE_ROW_SIZE = 4.6f;
    private static final float FAKE_FOOTER_SIZE = 3.8f;
    private static final float FAKE_HEADER_H = 22f;
    private static final float FAKE_ROW_H = 13f;
    private static final float FAKE_FOOTER_H = 14f;

    private record FakeRow(String label, String value, int valueColor) {}

    private final CheckBox showNumbers = new CheckBox("shownumbers", true);
    private final List<Argument<?>> args = List.of(showNumbers);

    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    private Rect bounds = Rect.EMPTY;

    private @Nullable Sidebar serverSidebar;
    private final List<FakeRow> fakeRows = new ArrayList<>(4);
    private float measuredW;
    private float measuredH;
    private boolean renderingFake;

    @Override
    public String id() {
        return "scoreboard";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("hud.component.scoreboard");
    }

    @Override
    public List<Argument<?>> arguments() {
        return args;
    }

    @Override
    public @Nullable HudLayout parent() {
        return parent;
    }

    @Override
    public void setParent(@Nullable HudLayout parent) {
        this.parent = parent;
    }

    @Override
    public LayoutParams layoutParams() {
        return params;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setServerSidebar(@Nullable Sidebar sidebar) {
        this.serverSidebar = sidebar;
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        return enabled && (serverSidebar != null || ctx.editMode());
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    @Override
    public void reset() {
        serverSidebar = null;
        bounds = Rect.EMPTY;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        if (!enabled) {
            measuredW = 0f;
            measuredH = 0f;
            renderingFake = false;
            return;
        }
        if (serverSidebar != null) {
            renderingFake = false;
            var font = ctx.mc().font;
            int contentW = Math.max(80, font.width(serverSidebar.title()));
            boolean numbers = showNumbers.getValue();
            for (Sidebar.Row row : serverSidebar.rows()) {
                int scoreW = numbers ? row.scoreWidth() : 0;
                int gap = scoreW > 0 ? 12 : 0;
                contentW = Math.max(contentW, font.width(row.label()) + gap + scoreW);
            }
            measuredW = contentW + PADDING * 2f;
            measuredH = SERVER_HEADER + SERVER_ROW * serverSidebar.rows().size() + 7f;
            return;
        }
        if (!ctx.editMode()) {
            measuredW = 0f;
            measuredH = 0f;
            renderingFake = false;
            return;
        }
        renderingFake = true;
        buildFakeRows(ctx.mc());
        String title = FloatClientNextgen.NAME;
        float contentW = Math.max(94f, FontRegistry.GEIST_BOLD.width(title, FAKE_TITLE_SIZE));
        for (FakeRow row : fakeRows) {
            float rw = FontRegistry.GEIST.width(row.label, FAKE_ROW_SIZE) + 12f
                    + FontRegistry.GEIST_BOLD.width(row.value, FAKE_ROW_SIZE);
            contentW = Math.max(contentW, rw);
        }
        String footer = FloatClientNextgen.NAME + " " + FloatClientNextgen.EDITION.replace("-", "");
        contentW = Math.max(contentW, FontRegistry.GEIST.width(footer, FAKE_FOOTER_SIZE));
        measuredW = Math.min(Math.max(114f, contentW + PADDING * 2f), Math.max(80f, maxWidth));
        measuredH = FAKE_HEADER_H + fakeRows.size() * FAKE_ROW_H + FAKE_FOOTER_H;
    }

    private void buildFakeRows(Minecraft mc) {
        fakeRows.clear();
        String playerName = mc.player != null ? mc.player.getScoreboardName() : mc.getUser().getName();
        fakeRows.add(new FakeRow(LanguageManager.get("hud.scoreboard.player"), playerName, Colors.PRIMARY));
        ServerData server = mc.getCurrentServer();
        String addr = server != null && server.ip != null && !server.ip.isBlank()
                ? server.ip
                : LanguageManager.get("hud.scoreboard.singleplayer");
        fakeRows.add(new FakeRow(LanguageManager.get("hud.scoreboard.server"), addr, Colors.PRIMARY));
        fakeRows.add(new FakeRow(LanguageManager.get("hud.scoreboard.fps"), Integer.toString(mc.getFps()), Colors.CLICK_ACTIVE));
        int ping = 0;
        ClientPacketListener conn = mc.getConnection();
        if (conn != null && mc.player != null) {
            PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = Math.max(0, info.getLatency());
        }
        fakeRows.add(new FakeRow(LanguageManager.get("hud.scoreboard.ping"), ping + "ms", Colors.CLICK_ACTIVE));
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return measuredH;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        if (!enabled || measuredW <= 0f || measuredH <= 0f) {
            bounds = Rect.EMPTY;
            return;
        }
        bounds = new Rect(x, y, measuredW, measuredH);
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        if (!enabled || bounds.isEmpty()) return;
        var mask = RenderUtil.glassMask(ctx.graphics(), bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), GlassStyle.CARD, 255);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        if (!enabled || bounds.isEmpty()) return;
        GuiGraphicsExtractor g = ctx.graphics();
        float x = bounds.x();
        float y = bounds.y();
        float w = bounds.width();
        float h = bounds.height();
        RenderUtil.glass(g, x, y, x + w, y + h, GlassStyle.CARD, Colors.HUD);

        if (!renderingFake && serverSidebar != null) {
            var font = ctx.mc().font;
            int titleW = font.width(serverSidebar.title());
            g.text(font, serverSidebar.title(), Math.round(x + (w - titleW) * 0.5f), Math.round(y + 8f), Colors.PRIMARY, true);
            g.fill(Math.round(x + PADDING), Math.round(y + SERVER_HEADER - 5f),
                    Math.round(x + w - PADDING), Math.round(y + SERVER_HEADER - 4f), Colors.DIVIDER);
            int ry = Math.round(y + SERVER_HEADER);
            boolean numbers = showNumbers.getValue();
            for (Sidebar.Row row : serverSidebar.rows()) {
                g.text(font, row.label(), Math.round(x + PADDING), ry, Colors.SECONDARY, true);
                if (numbers && row.scoreWidth() > 0) {
                    g.text(font, row.score(), Math.round(x + w - PADDING - row.scoreWidth()), ry, Colors.CLICK_ACTIVE, true);
                }
                ry += SERVER_ROW;
            }
            return;
        }

        // Fake scoreboard fallback
        String title = FloatClientNextgen.NAME;
        float titleW = FontRegistry.GEIST_BOLD.width(title, FAKE_TITLE_SIZE);
        float titleH = FontRegistry.GEIST_BOLD.height(title, FAKE_TITLE_SIZE);
        FontRegistry.GEIST_BOLD.drawString(g, title, FAKE_TITLE_SIZE,
                x + (w - titleW) * 0.5f, y + (FAKE_HEADER_H - 4f - titleH) * 0.5f + 1f, Colors.PRIMARY, true);
        int divY = Math.round(y + FAKE_HEADER_H - 4f);
        g.fill(Math.round(x + PADDING), divY, Math.round(x + w - PADDING), divY + 1, Colors.DIVIDER);

        float ry = y + FAKE_HEADER_H;
        float innerW = Math.max(20f, w - PADDING * 2f);
        for (FakeRow row : fakeRows) {
            float lw = FontRegistry.GEIST.width(row.label, FAKE_ROW_SIZE);
            String val = MediaHud.fitText(FontRegistry.GEIST_BOLD, row.value, FAKE_ROW_SIZE,
                    Math.max(16f, innerW - lw - 8f));
            float vw = FontRegistry.GEIST_BOLD.width(val, FAKE_ROW_SIZE);
            FontRegistry.GEIST.drawString(g, row.label, FAKE_ROW_SIZE, x + PADDING, ry, Colors.SECONDARY, true);
            FontRegistry.GEIST_BOLD.drawString(g, val, FAKE_ROW_SIZE, x + w - PADDING - vw, ry, row.valueColor, true);
            ry += FAKE_ROW_H;
        }

        String footer = FloatClientNextgen.NAME + " " + FloatClientNextgen.EDITION.replace("-", "");
        float fw = FontRegistry.GEIST.width(footer, FAKE_FOOTER_SIZE);
        FontRegistry.GEIST.drawString(g, footer, FAKE_FOOTER_SIZE,
                x + (w - fw) * 0.5f, ry + 2f, Colors.CLICK_ACTIVE, true);
    }
}
