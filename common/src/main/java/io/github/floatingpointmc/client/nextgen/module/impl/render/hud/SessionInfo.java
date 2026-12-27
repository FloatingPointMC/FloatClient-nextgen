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

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class SessionInfo implements DraggableComponent {
    public static final int WIDTH = 128;
    public static final int HEIGHT = 56;
    private static final float ROW_SIZE = 5f;

    private final CheckBox showKills = new CheckBox("showkills", true);
    private final CheckBox showPlayTime = new CheckBox("showplaytime", true);
    private final List<Argument<?>> args = List.of(showKills, showPlayTime);

    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled;
    private Rect bounds = Rect.EMPTY;

    private @Nullable ClientPacketListener connection;
    private Spring presence = new Spring(0);
    private float progress;
    private long startedAt;
    private long elapsedSeconds = -1;
    private String playTime = "00:00:00";

    @Override
    public String id() {
        return "session_info";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("module.hud.sessioninfo");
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
        if (!enabled) reset();
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        return enabled && (ctx.editMode() || connection != null);
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    @Override
    public void reset() {
        connection = null;
        presence = new Spring(0);
        progress = 0f;
        bounds = Rect.EMPTY;
    }

    @Override
    public void tick(Minecraft mc) {
        if (!enabled) {
            if (connection != null) reset();
            return;
        }
        update(mc);
    }

    public void update(Minecraft mc) {
        ClientPacketListener current = mc.getConnection();
        if (current == null) {
            connection = null;
            return;
        }
        if (mc.player == null) return;
        long now = Util.getMillis();
        if (current != connection) {
            connection = current;
            startedAt = now;
        }
        long seconds = (now - startedAt) / 1000;
        if (seconds != elapsedSeconds) {
            elapsedSeconds = seconds;
            playTime = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        }
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        boolean visible = enabled && (ctx.editMode() || connection != null);
        progress = Math.clamp(presence.approach(visible ? 1f : 0f), 0f, 1f);
    }

    private float currentHeight() {
        int rows = (showKills.getValue() ? 1 : 0) + (showPlayTime.getValue() ? 1 : 0);
        return rows == 0 ? 24f : 23f + rows * 15f + 3f;
    }

    @Override
    public float measuredWidth() {
        return WIDTH;
    }

    @Override
    public float measuredHeight() {
        return currentHeight();
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, WIDTH, currentHeight());
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) return;
        float top = bounds.y() + (1f - progress) * 4f;
        var mask = RenderUtil.glassMask(ctx.graphics(), bounds.x(), top, bounds.right(), top + currentHeight(), GlassStyle.CARD, alpha);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) return;
        GuiGraphicsExtractor graphics = ctx.graphics();
        float left = bounds.x();
        float top = bounds.y() + (1f - progress) * 4f;
        float h = currentHeight();
        int tint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(graphics, left, top, left + WIDTH, top + h, GlassStyle.CARD, tint);
        float pulse = (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 420.0));
        RenderUtil.drawRoundedRect(graphics, left + 7, top + 9, left + 11, top + 13, 2,
                MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(alpha * (0.45f + 0.55f * pulse))));
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("module.hud.sessioninfo"), 5.5f,
                left + 15, top + 4, MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
        if (showKills.getValue() || showPlayTime.getValue()) {
            int dividerY = Math.round(top + 20);
            graphics.fill(Math.round(left + 7), dividerY, Math.round(left + WIDTH - 7), dividerY + 1,
                    MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
            float rowY = top + 23f;
            if (showKills.getValue()) {
                drawRow(graphics, left, rowY, LanguageManager.get("module.hud.sessioninfo.kills"), Integer.toString(kills()), alpha);
                rowY += 15f;
            }
            if (showPlayTime.getValue()) {
                drawRow(graphics, left, rowY, LanguageManager.get("module.hud.sessioninfo.playtime"), playTime, alpha);
            }
        }
    }

    private static void drawRow(GuiGraphicsExtractor graphics, float left, float y, String label, String value, int alpha) {
        FontRegistry.GEIST.drawString(graphics, label, ROW_SIZE, left + 7, y, MathUtil.reAlpha(Colors.SECONDARY, alpha), true);
        float x = left + WIDTH - 7 - FontRegistry.GEIST_BOLD.width(value, ROW_SIZE);
        FontRegistry.GEIST_BOLD.drawString(graphics, value, ROW_SIZE, x, y, MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
    }

    private int kills() {
        return 0;
    }
}
