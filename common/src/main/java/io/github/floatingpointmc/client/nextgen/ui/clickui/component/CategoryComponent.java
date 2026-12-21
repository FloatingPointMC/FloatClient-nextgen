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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

public final class CategoryComponent {
    public static final int WIDTH = 100;
    private final Category category;
    private final Identifier icon;
    private final ReferenceArrayList<ModuleComponent> moduleComponents;
    private int x, y;
    private int grabX, grabY, bottom, scroll, maxScroll;
    private boolean dragging;

    public void place(int left, int stride, int y) {
        // Drawing order changes when a panel is brought to the front.
        this.x = left + category.ordinal() * stride;
        this.y = y;
        dragging = false;
        scroll = 0;
    }

    public CategoryComponent(Category category) {
        this.category = category;
        icon = Identifier.fromNamespaceAndPath("floatclient_nextgen",
                "clickui/" + category.name().toLowerCase(java.util.Locale.ROOT) + ".png");
        moduleComponents = new ReferenceArrayList<>();
        ReferenceSet<Module> modules = ModuleRegistry.getByCategory(category);
        modules.forEach(module -> moduleComponents.add(new ModuleComponent(module)));
    }

    public int contentHeight() {
        int height = 32;
        for (var module : moduleComponents) height += module.getHeight().calculate();
        return height;
    }

    public OperationRenderState prepare(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int width, int height, int alpha) {
        if (dragging) {
            x = Math.clamp(mouseX - grabX, 2, width - WIDTH - 2);
            y = Math.clamp(mouseY - grabY, 2, Math.max(2, height - 62));
        }
        bottom = y + contentHeight();
        maxScroll = Math.max(0, bottom - height + 4);
        scroll = Math.min(scroll, maxScroll);
        bottom -= maxScroll;
        return RenderUtil.glassMask(graphics, x, y, x + WIDTH, bottom, 12, alpha);
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int alpha = ClickUI.alphaAnimation.calculate();
        int text = MathUtil.reAlpha(Colors.CLICK_HEADING, alpha);
        RenderUtil.glass(graphics, x, y, x + WIDTH, bottom, 12, MathUtil.reAlpha(Colors.PANEL, alpha * 195 / 255));
        RenderUtil.drawImage(graphics, icon, x + 11, y + 9, 10, 10, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        FontRegistry.GEIST_BOLD.drawString(graphics, category.getName(), 4.4f, x + 26, y + 8, text, false);
        graphics.enableScissor(x, y + 26, x + WIDTH, bottom - 3);
        int currentY = 28 - scroll;
        for (ModuleComponent moduleComponent : moduleComponents) {
            moduleComponent.draw(graphics, x, y + currentY, mouseX, mouseY);
            currentY += moduleComponent.getHeight().calculate();
        }
        graphics.disableScissor();
        if (maxScroll > 0) {
            float track = bottom - y - 34;
            float thumb = Math.max(6, track * track / (track + maxScroll));
            float top = y + 27 + (track - thumb) * scroll / maxScroll;
            RenderUtil.drawRoundedRect(graphics, x + 97, top, x + 98.5f, top + thumb, .75f, 0x88DBD3EF);
        }
    }

    public boolean scroll(double mouseX, double mouseY, double delta) {
        if (!MathUtil.isHovered(x, y, x + WIDTH, bottom, mouseX, mouseY)) return false;
        scroll = Math.clamp(scroll - (int) Math.round(delta * 20), 0, maxScroll);
        return true;
    }

    public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
        if (MathUtil.isHovered(x, y, x + WIDTH, y + 24, mouseX, mouseY)) {
            if (mouseButton == 1) {
                grabX = (int) mouseX - x;
                grabY = (int) mouseY - y;
                dragging = true;
                return true;
            }
        } else if (MathUtil.isHovered(x + 4, y + 26, x + WIDTH, bottom - 3, mouseX, mouseY)) {
            int currentY = 28 - scroll;
            for (ModuleComponent moduleComponent : moduleComponents) {
                if (moduleComponent.onMouseClicked(x, y + currentY, mouseX, mouseY, mouseButton)) {
                    return true;
                }
                currentY += moduleComponent.getHeight().calculate();
            }
        }
        return false;
    }

    public void onMouseReleased(int mouseButton) {
        if (mouseButton == 1) dragging = false;
        moduleComponents.forEach(moduleComponent -> moduleComponent.onMouseReleased(mouseButton));
    }

    public void tick() {
        moduleComponents.forEach(ModuleComponent::tick);
    }
}
