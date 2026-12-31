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

package io.github.floatingpointmc.client.nextgen.ui.clickui;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.CategoryComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.HoverBar;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.TopLayer;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.hud.HudEditorScreen;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ClickUI extends Screen {
    private static final @NotNull ClickUI INSTANCE;
    private static final List<CategoryComponent> categories;
    private static final Timer mouseStopping;
    public static @Nullable TopLayer topLayer = null;
    public static int alpha;
    private static Spring entrance = new Spring(0);

    private static final int GAP = 12;
    private static final float EDITOR_PILL_H = 26f;
    private float scale, offsetX;
    private int layoutWidth, layoutHeight;
    private final Spring editorHover = new Spring(0);
    private final HoverBar hoverBar = new HoverBar();
    private float editorPillX, editorPillY, editorPillW;

    static {
        categories = new ArrayList<>();
        for (Category category : Category.values()) {
            categories.add(new CategoryComponent(category));
        }
        mouseStopping = new Timer();
        INSTANCE = new ClickUI();
    }

    public ClickUI() {
        super(Component.literal("floatclient_clickui"));
    }

    public static @NotNull ClickUI INSTANCE() {
        return INSTANCE;
    }

    @Override
    protected void init() {
        entrance = new Spring(0);
        int stride = CategoryComponent.WIDTH + GAP;
        int span = categories.size() * stride - GAP;
        scale = Math.min(1f, width / (float) (span + 2 * GAP));
        int margin = (int) Math.floor((width / scale - span) / 2);
        layoutWidth = span + 2 * margin;
        layoutHeight = Math.round(height / scale);
        // Keep fractional pixels outside the layout so both margins are identical.
        offsetX = (width - layoutWidth * scale) / 2;
        int tallest = categories.stream().mapToInt(CategoryComponent::initialHeight).max().orElse(0);
        int top = Math.max(GAP, (layoutHeight - tallest) / 2);
        for (var category : categories) category.place(margin, stride, top);
        if (topLayer != null) topLayer.finish();
        topLayer = null;
        hoverBar.reset();
    }

    private double localX(double screenX) {
        return (screenX - offsetX) / scale;
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        int mouseX = (int) localX(graphics.mouseX());
        int mouseY = (int) (graphics.mouseY() / scale);
        float progress = Math.clamp(entrance.approach(1), 0f, 1f);
        alpha = Math.round(255 * progress);
        float lift = (1f - progress) * 4f;
        graphics.fill(0, 0, width, height, MathUtil.reAlpha(Colors.EXTREME_DARK_THEME, alpha / 3));
        graphics.pose().pushMatrix();
        graphics.pose().translate(offsetX, lift).scale(scale);
        var masks = new OperationRenderState[categories.size()];
        for (int i = 0; i < categories.size(); i++) {
            masks[i] = categories.get(i).prepare(graphics, mouseX, mouseY, layoutWidth, layoutHeight, alpha);
        }
        BlurUtil.liquidGlassPanel(graphics, masks);
        CategoryComponent hovered = null;
        if (topLayer == null) {
            for (var category : categories.reversed()) {
                if (category.contains(mouseX, mouseY)) {
                    hovered = category;
                    break;
                }
            }
        }
        for (var category : categories) {
            category.draw(graphics, mouseX, category == hovered ? mouseY : -1);
        }
        if (topLayer != null) {
            topLayer.draw(graphics, mouseX, mouseY);
            if (topLayer.finished()) topLayer = null;
        }
        graphics.pose().popMatrix();

        // Bottom-center HUD Layout Editor entry pill
        if (HUD.getInstance() != null) {
            String label = LanguageManager.get("hud.editor.entry");
            float lw = FontRegistry.GEIST_BOLD.width(label, 4.4f);
            float lh = FontRegistry.GEIST_BOLD.height(label, 4.4f);
            editorPillW = 24f + lw + 12f;
            editorPillX = (width - editorPillW) * 0.5f;
            editorPillY = height - EDITOR_PILL_H - 14f + lift;
            boolean pillHovered = topLayer == null && MathUtil.isHovered(
                    editorPillX, editorPillY, editorPillX + editorPillW, editorPillY + EDITOR_PILL_H,
                    graphics.mouseX(), graphics.mouseY());
            float emphasis = Math.clamp(editorHover.approach(pillHovered ? 1f : 0f), 0f, 1f);
            BlurUtil.liquidGlassPanel(graphics, RenderUtil.glassMask(graphics,
                    editorPillX, editorPillY, editorPillX + editorPillW, editorPillY + EDITOR_PILL_H, 13f, alpha));
            int pillBg = MathUtil.interpolate(new java.awt.Color(Colors.PANEL, true),
                    new java.awt.Color(Colors.CONTROL_HOVER, true), emphasis).getRGB();
            RenderUtil.glass(graphics, editorPillX, editorPillY, editorPillX + editorPillW, editorPillY + EDITOR_PILL_H,
                    13f, pillBg, alpha);
            if (emphasis > 0.04f) {
                RenderUtil.drawRoundedOutline(graphics, editorPillX, editorPillY,
                        editorPillX + editorPillW, editorPillY + EDITOR_PILL_H, 13f, 0.9f,
                        MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(alpha * 0.7f * emphasis)));
            }
            // Minimal 2x2 layout glyph
            float ix = editorPillX + 10f;
            float iy = editorPillY + 8.5f;
            int iconCol = MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha);
            RenderUtil.drawRoundedRect(graphics, ix, iy, ix + 3.8f, iy + 3.8f, 1f, iconCol);
            RenderUtil.drawRoundedRect(graphics, ix + 5.2f, iy, ix + 9f, iy + 3.8f, 1f, iconCol);
            RenderUtil.drawRoundedRect(graphics, ix, iy + 5.2f, ix + 3.8f, iy + 9f, 1f, iconCol);
            RenderUtil.drawRoundedRect(graphics, ix + 5.2f, iy + 5.2f, ix + 9f, iy + 9f, 1f,
                    MathUtil.reAlpha(Colors.PRIMARY, Math.round(alpha * 0.8f)));
            FontRegistry.GEIST_BOLD.drawString(graphics, label, 4.4f, editorPillX + 24f,
                    editorPillY + (EDITOR_PILL_H - lh) * 0.5f, MathUtil.reAlpha(Colors.PRIMARY, alpha), false);
        }

        HoverBar.Target hoverTarget = null;
        CategoryComponent targetCategory = hovered;
        if (targetCategory == null) {
            for (var category : categories.reversed()) {
                if (category.contains(mouseX, mouseY)) {
                    targetCategory = category;
                    break;
                }
            }
        }
        if (targetCategory != null) {
            hoverTarget = targetCategory.hoveredTarget(mouseX, mouseY);
        }
        hoverBar.draw(graphics, width, hoverTarget, progress, lift);
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (event.isLeftMouse() && topLayer == null && HUD.getInstance() != null
                && MathUtil.isHovered(editorPillX, editorPillY, editorPillX + editorPillW, editorPillY + EDITOR_PILL_H,
                event.x(), event.y())) {
            minecraft.setScreenAndShow(new HudEditorScreen(this, HUD.getInstance()));
            return true;
        }
        double mouseX = localX(event.x()), mouseY = event.y() / scale;
        int mouseButton = event.button();
        if (topLayer != null && topLayer.onMouseClicked(mouseX, mouseY, mouseButton)) {
            return true;
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            CategoryComponent category = categories.get(i);
            if (category.onMouseClicked(mouseX, mouseY, mouseButton)) {
                categories.remove(i);
                categories.add(category);
                return true;
            }
        }
        return true;
    }

    public static int viewportHeight() {
        return INSTANCE.layoutHeight;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (topLayer != null) {
            topLayer.scroll(scrollY);
            return true;
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            if (categories.get(i).scroll(localX(mouseX), mouseY / scale, scrollY)) return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (topLayer != null && topLayer.keyPressed(event)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseReleased(@NotNull MouseButtonEvent event) {
        int mouseButton = event.button();
        categories.forEach(categoryComponent -> categoryComponent.onMouseReleased(mouseButton));
        return true;
    }

    @Override
    public void onClose() {
        if (topLayer != null) topLayer.finish();
        topLayer = null;
        hoverBar.reset();
        categories.forEach(categoryComponent -> categoryComponent.onMouseReleased(1));
        categories.forEach(categoryComponent -> categoryComponent.onMouseReleased(2));
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void mouseMoved(double x, double y) {
        mouseStopping.reset();
    }

    public static boolean isStopping() {
        return mouseStopping.isComplete(700);
    }
}
