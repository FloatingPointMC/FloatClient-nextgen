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
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.util.world.TimerUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.List;

public final class PlayerInfoComponent implements DraggableComponent {
    private static final float HEIGHT = 36f;
    private static final float OUTER_PAD = 11f;
    private static final float DIV_PAD = 9f;
    private static final DecimalFormat FORMAT = new DecimalFormat("0.00");
    private static final Color PRIMARY_COLOR = new Color(Colors.PRIMARY, true);
    private static final Color ACTIVE_COLOR = new Color(Colors.CLICK_ACTIVE, true);

    private final CheckBox showSpeed = new CheckBox("showspeed", true);
    private final CheckBox showBlock = new CheckBox("showblock", true);
    private final CheckBox showCoords = new CheckBox("showcoords", true);
    private final List<Argument<?>> args = List.of(showSpeed, showBlock, showCoords);

    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    private final Spring presence = new Spring(1);
    private final Spring blockGlow = new Spring(0);
    private @Nullable Spring widthSpring;
    private final boolean[] blockStates = new boolean[20];
    private double moveSpeed;
    private int totalBlockTicks;

    private float progress = 1f;
    private float measuredW = 190f;
    private float speedColW = 48f;
    private float blockColW = 30f;
    private float xyzColW = 58f;
    private String speedVal = "0.00";
    private String blockVal = "0%";
    private String xyzVal = "0  0  0";
    private Rect bounds = Rect.EMPTY;

    @Override
    public String id() {
        return "player_info";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("hud.component.player_info");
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

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        return enabled && (!ctx.chatFocused() || ctx.editMode() || progress > 0.01f);
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    public boolean isNearBottomLeft(int guiHeight) {
        if (!enabled || bounds.isEmpty()) return false;
        return bounds.x() < 260f && bounds.bottom() > guiHeight - 64f;
    }

    public void onPostMotion(Minecraft mc) {
        if (mc.player == null) return;
        moveSpeed = mc.player.getKnownSpeed().with(Direction.Axis.Y, 0).length() * 1000 / TimerUtil.getMsPerTick();
        int idx = mc.player.tickCount % 20;
        if (blockStates[idx]) {
            totalBlockTicks--;
        }
        boolean isUsingItem = blockStates[idx] = InteractionUtil.isUsingItem() && InventoryUtil.isSword(mc.player.getActiveItem());
        if (isUsingItem) {
            totalBlockTicks++;
        }
    }

    @Override
    public void reset() {
        Arrays.fill(blockStates, false);
        totalBlockTicks = 0;
        moveSpeed = 0.0;
        widthSpring = null;
        progress = 0f;
        bounds = Rect.EMPTY;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        Minecraft mc = ctx.mc();
        boolean show = enabled && (ctx.editMode() || !ctx.chatFocused());
        progress = Math.clamp(presence.approach(show ? 1f : 0f), 0f, 1f);

        speedVal = FORMAT.format(moveSpeed);
        blockVal = (totalBlockTicks * 5) + "%";
        if (mc.player != null) {
            Vec3 pos = mc.player.getPosition(mc.getDeltaTracker().getRealtimeDeltaTicks());
            xyzVal = "%d  %d  %d".formatted((int) pos.x, (int) pos.y, (int) pos.z);
        } else {
            xyzVal = "0  64  0";
        }
        speedColW = Math.max(48f, FontRegistry.GEIST_BOLD.width(speedVal, 5.2f) + FontRegistry.GEIST.width(" b/s", 3.5f));
        blockColW = Math.max(30f, FontRegistry.GEIST_BOLD.width(blockVal, 5.2f));
        xyzColW = Math.max(58f, FontRegistry.GEIST_BOLD.width(xyzVal, 5.0f));
        boolean s = showSpeed.getValue();
        boolean b = showBlock.getValue();
        boolean c = showCoords.getValue();
        if (!s && !b && !c) s = true;
        int cols = (s ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0);
        float targetW = OUTER_PAD * 2f + (s ? speedColW : 0f) + (b ? blockColW : 0f) + (c ? xyzColW : 0f)
                + Math.max(0, cols - 1) * (DIV_PAD * 2f + 1f);
        if (widthSpring == null) widthSpring = new Spring(targetW);
        measuredW = widthSpring.approach(targetW);
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return HEIGHT;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, measuredW, HEIGHT);
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) return;
        float offsetY = (1f - progress) * 5f;
        var mask = RenderUtil.glassMask(ctx.graphics(),
                bounds.x(), bounds.y() + offsetY, bounds.right(), bounds.bottom() + offsetY, GlassStyle.CARD, alpha);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) return;
        GuiGraphicsExtractor g = ctx.graphics();
        float offsetY = (1f - progress) * 5f;
        float cardLeft = bounds.x();
        float cardTop = bounds.y() + offsetY;
        float cardRight = bounds.right();
        float cardBottom = bounds.bottom() + offsetY;

        int hudTint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, hudTint);
        int labelColor = MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.85f));
        int primaryColor = MathUtil.reAlpha(Colors.PRIMARY, alpha);
        int dividerColor = MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress));
        float blockActive = Math.clamp(blockGlow.approach(totalBlockTicks > 0 ? 1f : 0f), 0f, 1f);
        int blockColor = MathUtil.reAlpha(MathUtil.interpolate(PRIMARY_COLOR, ACTIVE_COLOR, blockActive).getRGB(), alpha);

        int divTop = Math.round(cardTop + 8f);
        int divBottom = Math.round(cardBottom - 8f);
        float labelY = cardTop + 6f;
        float valueY = cardTop + 16f;

        boolean s = showSpeed.getValue();
        boolean b = showBlock.getValue();
        boolean c = showCoords.getValue();
        if (!s && !b && !c) s = true;
        float cursorX = cardLeft + OUTER_PAD;
        boolean drawnAny = false;
        if (s) {
            FontRegistry.GEIST.drawString(g, "SPEED", 3.3f, cursorX, labelY, labelColor, true);
            FontRegistry.GEIST_BOLD.drawString(g, speedVal, 5.2f, cursorX, valueY, primaryColor, true);
            float unitX = cursorX + FontRegistry.GEIST_BOLD.width(speedVal, 5.2f);
            float unitY = valueY + (FontRegistry.GEIST_BOLD.height(speedVal, 5.2f) - FontRegistry.GEIST.height(" b/s", 3.5f)) * 0.72f;
            FontRegistry.GEIST.drawString(g, " b/s", 3.5f, unitX, unitY, labelColor, true);
            cursorX += speedColW;
            drawnAny = true;
        }
        if (b) {
            if (drawnAny) {
                int divX = Math.round(cursorX + DIV_PAD);
                g.fill(divX, divTop, divX + 1, divBottom, dividerColor);
                cursorX = divX + 1f + DIV_PAD;
            }
            FontRegistry.GEIST.drawString(g, "BLOCK", 3.3f, cursorX, labelY, labelColor, true);
            FontRegistry.GEIST_BOLD.drawString(g, blockVal, 5.2f, cursorX, valueY, blockColor, true);
            cursorX += blockColW;
            drawnAny = true;
        }
        if (c) {
            if (drawnAny) {
                int divX = Math.round(cursorX + DIV_PAD);
                g.fill(divX, divTop, divX + 1, divBottom, dividerColor);
                cursorX = divX + 1f + DIV_PAD;
            }
            FontRegistry.GEIST.drawString(g, "XYZ", 3.3f, cursorX, labelY, labelColor, true);
            FontRegistry.GEIST_BOLD.drawString(g, xyzVal, 5.0f, cursorX, valueY, primaryColor, true);
        }
    }
}
