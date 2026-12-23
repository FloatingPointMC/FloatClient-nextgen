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

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.ModuleList;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.SessionInfo;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.util.world.TimerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.text.DecimalFormat;

public class HUD extends Module {
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon_256x256.png");
    private static final DecimalFormat FORMAT = new DecimalFormat("0.00");
    private static final Color PRIMARY_COLOR = new Color(Colors.PRIMARY, true);
    private static final Color ACTIVE_COLOR = new Color(Colors.CLICK_ACTIVE, true);
    public static final CheckBox CHAT_BACKGROUND = new CheckBox("chatbackground", true);
    private final CheckBox showModuleList = new CheckBox("modulelist", true);
    private final CheckBox noRenderModule = new CheckBox("norendermodule", true, showModuleList::getValue);
    private final CheckBox showSessionInfo = new CheckBox("sessioninfo", false);
    private final ModuleList moduleList = new ModuleList();
    private final SessionInfo sessionInfo = new SessionInfo();
    private final Spring statsPresence = new Spring(1);
    private final Spring blockGlow = new Spring(0);
    private Spring statsWidth;
    private final boolean[] blockStates = new boolean[20];
    private double moveSpeed;
    private int totalBlockTicks;

    public HUD() {
        super("hud", Category.RENDER);
        addArguments(showModuleList, noRenderModule, showSessionInfo, CHAT_BACKGROUND);
        ModuleRegistry.enable(this);
    }

    @Override
    protected void onDisable() {
        moduleList.reset();
        sessionInfo.reset();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (showSessionInfo.getValue()) sessionInfo.update(mc);
        else sessionInfo.reset();
    }

    @EventHandler
    public void onPlayerTicked(PlayerTickedEvent event) {
        if (showModuleList.getValue()) moduleList.update(noRenderModule.getValue());
        else moduleList.reset();
    }

    @EventHandler
    public void onRender2D(@NotNull Render2DEvent e) {
        if (mc.player == null) return;
        GuiGraphicsExtractor g = e.graphics;

        // Top-left watermark capsule pill
        String brand = FloatClientNextgen.NAME;
        String version = FloatClientNextgen.EDITION + FloatClientNextgen.VERSION;
        float brandWidth = FontRegistry.GEIST_BOLD.width(brand, 5.6f);
        float brandHeight = FontRegistry.GEIST_BOLD.height(brand, 5.6f);
        float verWidth = FontRegistry.GEIST.width(version, 4.4f);
        float verHeight = FontRegistry.GEIST.height(version, 4.4f);
        int pillLeft = 6, pillTop = 6, pillBottom = 30;
        float brandX = 29f;
        float wmDividerX = brandX + brandWidth + 6f;
        float verX = wmDividerX + 7f;
        float pillRight = verX + verWidth + 10f;

        // Bottom-left 3-column PlayerInfo telemetry card
        int height = g.guiHeight();
        boolean showStats = !mc.gui.hud.getChat().isChatFocused();
        float statsProgress = Math.clamp(statsPresence.approach(showStats ? 1f : 0f), 0f, 1f);
        float statsOffsetY = (1f - statsProgress) * 5f;
        int statsAlpha = Math.round(255 * statsProgress);
        boolean drawStats = statsAlpha > 1;
        float blockActive = Math.clamp(blockGlow.approach(totalBlockTicks > 0 ? 1f : 0f), 0f, 1f);

        String speedVal = FORMAT.format(moveSpeed);
        String speedUnit = " b/s";
        String blockVal = (totalBlockTicks * 5) + "%";
        Vec3 pos = mc.player.getPosition(mc.getDeltaTracker().getRealtimeDeltaTicks());
        String xyzVal = "%d  %d  %d".formatted((int) pos.x, (int) pos.y, (int) pos.z);

        float speedColW = Math.max(48f, FontRegistry.GEIST_BOLD.width(speedVal, 5.2f) + FontRegistry.GEIST.width(speedUnit, 3.5f));
        float blockColW = Math.max(30f, FontRegistry.GEIST_BOLD.width(blockVal, 5.2f));
        float xyzColW = Math.max(58f, FontRegistry.GEIST_BOLD.width(xyzVal, 5.0f));
        float outerPad = 11f;
        float divPad = 9f;
        float cardLeft = 6f;
        float targetCardWidth = outerPad * 2 + speedColW + blockColW + xyzColW + divPad * 4 + 2f;
        if (statsWidth == null) statsWidth = new Spring(targetCardWidth);
        float cardRight = cardLeft + statsWidth.approach(targetCardWidth);
        float cardTop = height - 42f + statsOffsetY;
        float cardBottom = height - 6f + statsOffsetY;

        var listMask = showModuleList.getValue() ? moduleList.prepare(g, e.sidebarHeight) : null;
        if (listMask != null) e.topRightBottom = listMask.bounds().bottom();
        BlurUtil.blurKawase(g, 1, 2,
                RenderUtil.glassMask(g, pillLeft, pillTop, pillRight, pillBottom, GlassStyle.CARD, 255),
                drawStats ? RenderUtil.glassMask(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, statsAlpha) : null,
                showSessionInfo.getValue() ? sessionInfo.mask(g) : null,
                listMask);

        // Draw watermark
        RenderUtil.glass(g, pillLeft, pillTop, pillRight, pillBottom, GlassStyle.CARD, Colors.HUD);
        RenderUtil.drawImage(g, ICON, 11, 11, 14, 14);
        FontRegistry.GEIST_BOLD.drawString(g, brand, 5.6f, brandX, pillTop + (24f - brandHeight) / 2f, Colors.PRIMARY);
        int wmDivInt = Math.round(wmDividerX);
        g.fill(wmDivInt, 12, wmDivInt + 1, 24, Colors.DIVIDER);
        FontRegistry.GEIST.drawString(g, version, 4.4f, verX, pillTop + (24f - verHeight) / 2f, Colors.MENU_CAPTION);

        // Draw PlayerInfo
        if (drawStats) {
            int hudTint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * statsProgress));
            RenderUtil.glass(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, hudTint);
            int labelColor = MathUtil.reAlpha(Colors.MENU_CAPTION, statsAlpha);
            int primaryColor = MathUtil.reAlpha(Colors.PRIMARY, statsAlpha);
            int dividerColor = MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * statsProgress));
            int blockColor = MathUtil.reAlpha(MathUtil.interpolate(PRIMARY_COLOR, ACTIVE_COLOR, blockActive).getRGB(), statsAlpha);

            int divTop = Math.round(cardTop + 8f);
            int divBottom = Math.round(cardBottom - 8f);
            float labelY = cardTop + 6f;
            float valueY = cardTop + 16f;

            float col1X = cardLeft + outerPad;
            FontRegistry.GEIST.drawString(g, "SPEED", 3.3f, col1X, labelY, labelColor);
            FontRegistry.GEIST_BOLD.drawString(g, speedVal, 5.2f, col1X, valueY, primaryColor);
            float unitX = col1X + FontRegistry.GEIST_BOLD.width(speedVal, 5.2f);
            float unitY = valueY + (FontRegistry.GEIST_BOLD.height(speedVal, 5.2f) - FontRegistry.GEIST.height(speedUnit, 3.5f)) * 0.72f;
            FontRegistry.GEIST.drawString(g, speedUnit, 3.5f, unitX, unitY, labelColor);

            int div1X = Math.round(col1X + speedColW + divPad);
            g.fill(div1X, divTop, div1X + 1, divBottom, dividerColor);

            float col2X = div1X + 1f + divPad;
            FontRegistry.GEIST.drawString(g, "BLOCK", 3.3f, col2X, labelY, labelColor);
            FontRegistry.GEIST_BOLD.drawString(g, blockVal, 5.2f, col2X, valueY, blockColor);

            int div2X = Math.round(col2X + blockColW + divPad);
            g.fill(div2X, divTop, div2X + 1, divBottom, dividerColor);

            float col3X = div2X + 1f + divPad;
            FontRegistry.GEIST.drawString(g, "XYZ", 3.3f, col3X, labelY, labelColor);
            FontRegistry.GEIST_BOLD.drawString(g, xyzVal, 5.0f, col3X, valueY, primaryColor);
        }

        if (showModuleList.getValue()) moduleList.draw(g);
        if (showSessionInfo.getValue()) sessionInfo.draw(g);
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        assert mc.player != null;
        moveSpeed = mc.player.getKnownSpeed().with(Direction.Axis.Y, 0).length() * 1000 / TimerUtil.getMsPerTick();
        if (blockStates[mc.player.tickCount % 20]) {
            totalBlockTicks--;
        }
        boolean isUsingItem = blockStates[mc.player.tickCount % 20] = InteractionUtil.isUsingItem() && InventoryUtil.isSword(mc.player.getActiveItem());
        if (isUsingItem) {
            totalBlockTicks++;
        }
    }
}
