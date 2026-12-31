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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component;

import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class CategoryComponent {
    public static final int WIDTH = 116;
    private static final int HEADER = 28, FOOTER = 6;
    private final Category category;
    private final Identifier icon;
    private final ReferenceArrayList<ModuleComponent> moduleComponents;
    private int x, y;
    private int grabX, grabY, bottom, scroll, displayScroll, maxScroll;
    private Spring scrollSpring = new Spring(0);
    private boolean dragging;

    public void place(int left, int stride, int y) {
        // Drawing order changes when a panel is brought to the front.
        this.x = left + category.ordinal() * stride;
        this.y = y;
        dragging = false;
        scroll = 0;
        displayScroll = 0;
        scrollSpring = new Spring(0);
    }

    public CategoryComponent(Category category) {
        this.category = category;
        icon = Identifier.fromNamespaceAndPath("floatclient_nextgen",
                "clickui/" + category.name().toLowerCase(java.util.Locale.ROOT) + ".png");
        moduleComponents = new ReferenceArrayList<>();
        ReferenceSet<Module> modules = ModuleRegistry.getByCategory(category);
        modules.forEach(module -> moduleComponents.add(new ModuleComponent(module)));
    }

    public int initialHeight() {
        onMouseReleased(1);
        for (var module : moduleComponents) module.measure(0);
        return contentHeight();
    }

    private int contentHeight() {
        int height = HEADER + FOOTER;
        for (var module : moduleComponents) height += module.height();
        return height;
    }

    public OperationRenderState prepare(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int width, int height, int alpha) {
        if (dragging) {
            x = Math.clamp(mouseX - grabX, 2, width - WIDTH - 2);
            y = Math.clamp(mouseY - grabY, 2, Math.max(2, height - 62));
        }
        // Sample expansion once. The mask, content, and hit areas share this geometry.
        for (var module : moduleComponents) module.measure(mouseX - x);
        bottom = y + contentHeight();
        maxScroll = Math.max(0, bottom - height + 4);
        scroll = Math.min(scroll, maxScroll);
        displayScroll = Math.clamp(Math.round(scrollSpring.approach(scroll)), 0, maxScroll);
        bottom -= maxScroll;
        return RenderUtil.glassMask(graphics, x, y, x + WIDTH, bottom, GlassStyle.CARD, alpha);
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int alpha = ClickUI.alpha;
        int text = MathUtil.reAlpha(Colors.CLICK_HEADING, alpha);
        RenderUtil.glass(graphics, x, y, x + WIDTH, bottom, GlassStyle.CARD, Colors.PANEL, alpha);
        RenderUtil.drawImage(graphics, icon, x + 11, y + 9, 10, 10, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        FontRegistry.GEIST_BOLD.drawString(graphics, category.getName(), 4.4f, x + 26, y + 8, text, false);
        int start = y + HEADER, end = bottom - FOOTER;
        if (end <= start) return;
        graphics.enableScissor(x + 4, start, x + WIDTH - 4, end);
        try {
            int currentY = start - displayScroll;
            for (var module : moduleComponents) {
                if (currentY >= end) break;
                if (currentY + module.height() > start) {
                    module.draw(graphics, x, currentY, mouseX, mouseY >= start && mouseY < end ? mouseY : -1, start, end);
                }
                currentY += module.height();
            }
        } finally {
            graphics.disableScissor();
        }
        if (maxScroll > 0) {
            float track = end - start;
            float thumb = Math.max(6, track * track / (track + maxScroll));
            float top = start + (track - thumb) * displayScroll / maxScroll;
            RenderUtil.drawRoundedRect(graphics, x + WIDTH - 4, top, x + WIDTH - 2.5f, top + thumb, .75f,
                    MathUtil.reAlpha(Colors.SECONDARY, alpha / 2));
        }
    }

    public @Nullable HoverBar.Target hoveredTarget(double mouseX, double mouseY) {
        if (dragging) return null;
        int start = y + HEADER, end = bottom - FOOTER;
        if (end <= start || mouseX < x + 4 || mouseX > x + WIDTH - 4 || mouseY < start || mouseY >= end) {
            return null;
        }
        int currentY = start - displayScroll;
        for (var module : moduleComponents) {
            if (currentY >= end) break;
            if (currentY + module.height() > start) {
                HoverBar.Target target = module.hoveredTarget(category.getName(), x, currentY, mouseX, mouseY, start, end);
                if (target != null) return target;
            }
            currentY += module.height();
        }
        return null;
    }

    public boolean contains(double mouseX, double mouseY) {
        return MathUtil.isHovered(x, y, x + WIDTH, bottom, mouseX, mouseY);
    }

    public boolean scroll(double mouseX, double mouseY, double delta) {
        if (!contains(mouseX, mouseY)) return false;
        scroll = Math.clamp(scroll - (int) Math.round(delta * 20), 0, maxScroll);
        return true;
    }

    public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
        if (!contains(mouseX, mouseY)) return false;
        if (mouseY < y + HEADER) {
            if (mouseButton == 1) {
                grabX = (int) mouseX - x;
                grabY = (int) mouseY - y;
                dragging = true;
                return true;
            }
        } else if (mouseY < bottom - FOOTER) {
            int currentY = HEADER - displayScroll;
            for (ModuleComponent moduleComponent : moduleComponents) {
                if (moduleComponent.onMouseClicked(x, y + currentY, mouseX, mouseY, mouseButton)) {
                    return true;
                }
                currentY += moduleComponent.height();
            }
        }
        // Empty padding on a foreground panel still occludes panels underneath.
        return true;
    }

    public void onMouseReleased(int mouseButton) {
        if (mouseButton == 1) dragging = false;
        moduleComponents.forEach(moduleComponent -> moduleComponent.onMouseReleased(mouseButton));
    }
}
