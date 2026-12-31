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

import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.ReorderableList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.CheckBoxComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.RangeSliderComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.ReorderableListComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.SelectionListComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.SliderComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

public class ModuleComponent {
    private final Module module;
    private final ArrayList<ArgumentComponent<?>> components;
    private static final int ROW = 22, INSET = 6, PAD = 6;
    private static final int CONTROL_X = 14, BODY_GAP = 2, FOOTER = 3;
    private final ArrayList<ArgumentComponent<?>> visible = new ArrayList<>();
    private WrappedText title;
    private int header = ROW;
    private int bodyHeight;
    private boolean expanded;
    private int height = ROW;
    private final Spring expansion = new Spring(0);
    private final Spring angle = new Spring(-90);
    private final Spring hover = new Spring(0);
    private final Spring enabled;

    public ModuleComponent(Module module) {
        this.module = module;
        components = new ArrayList<>();
        for (Argument<?> argument : module.getArguments()) {
            switch (argument) {
                case CheckBox checkBox -> components.add(new CheckBoxComponent(module, checkBox));
                case Slider slider -> components.add(new SliderComponent(module, slider));
                case SelectionList selectionList -> components.add(new SelectionListComponent(module, selectionList));
                case ReorderableList<?> reorderableList -> components.add(new ReorderableListComponent(module, reorderableList));
                case RangeSlider rangeSlider -> components.add(new RangeSliderComponent(module, rangeSlider));
                case null, default -> {
                }
            }
        }
        enabled = new Spring(module.isEnabled() ? 1 : 0);
    }

    public int height() {
        return height;
    }

    public void measure(int localMouseX) {
        title = WrappedText.of(FontRegistry.GEIST, module.getName(), 4f,
                components.isEmpty() ? CategoryComponent.WIDTH - 20 : CategoryComponent.WIDTH - 31);
        header = Math.max(ROW, (int) Math.ceil(title.height()) + 8);
        if (expanded) {
            visible.clear();
            int content = 0;
            for (var component : components) {
                if (!component.isDisplayable()) continue;
                component.onPointerMove(localMouseX - CONTROL_X);
                component.measure();
                visible.add(component);
                content += component.getHeight();
            }
            bodyHeight = content == 0 ? 0 : BODY_GAP + 2 * PAD + content + FOOTER;
        }
        // Animate the reveal, not each row's coordinates. A wrapped value and
        // its hit area move together, even while the panel is opening.
        height = header + Math.round(bodyHeight * expansion.approach(expanded ? 1 : 0));
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY,
                     int viewportTop, int viewportBottom) {
        int alpha = ClickUI.alpha;
        float active = enabled.approach(module.isEnabled() ? 1 : 0);
        float center = y + header / 2f;
        float focus = hover.approach(mouseY >= 0 && MathUtil.isHovered(x + 4, y, x + CategoryComponent.WIDTH - 4, y + header - 1, mouseX, mouseY) ? 1 : 0);
        int nameColor = MathUtil.reAlpha(module.isEnabled() ? Colors.CLICK_ACTIVE : Colors.CLICK_LABEL, alpha);
        if (focus > .01f) {
            RenderUtil.drawRoundedRect(graphics, x + 5, y + 1, x + CategoryComponent.WIDTH - 5, y + header - 1, GlassStyle.nested(GlassStyle.CARD, 5),
                    MathUtil.reAlpha(Colors.CLICK_HEADING, (int) (alpha * focus * .07f)));
        }
        if (active > .01f) {
            float half = 5 * active;
            RenderUtil.drawRoundedRect(graphics, x + 5, center - half, x + 7, center + half, 1,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, (int) (alpha * active * .85f)));
        }
        title.draw(graphics, x + 12, center - title.height() / 2, nameColor);
        if (!components.isEmpty()) {
            RenderUtil.drawChevron(graphics, x + CategoryComponent.WIDTH - 12, center, angle.approach(expanded ? 90 : -90),
                    MathUtil.reAlpha(expanded ? Colors.CLICK_ACTIVE : Colors.CLICK_ICON, alpha));
        }
        int bodyTop = y + header + BODY_GAP;
        int bottom = y + height - FOOTER;
        if (bottom <= bodyTop) return;
        RenderUtil.drawRoundedRect(graphics, x + INSET, bodyTop, x + CategoryComponent.WIDTH - INSET, bottom,
                GlassStyle.nested(GlassStyle.CARD, INSET),
                MathUtil.reAlpha(Colors.INSET, alpha * (Colors.INSET >>> 24) / 255));
        int currentY = bodyTop + PAD;
        if (bottom - PAD <= currentY) return;
        graphics.enableScissor(x + INSET, currentY, x + CategoryComponent.WIDTH - INSET, bottom - PAD);
        try {
            for (var component : visible) {
                if (currentY >= bottom - PAD || currentY >= viewportBottom) break;
                if (currentY + component.getHeight() > viewportTop) {
                    component.draw(graphics, x + CONTROL_X, currentY, mouseX, mouseY);
                }
                currentY += component.getHeight();
            }
        } finally {
            graphics.disableScissor();
        }
    }

    public @Nullable HoverBar.Target hoveredTarget(String categoryName, int x, int y, double mouseX, double mouseY,
                                                   int viewportTop, int viewportBottom) {
        if (mouseX < x + 4 || mouseX > x + CategoryComponent.WIDTH - 4 || mouseY < viewportTop || mouseY >= viewportBottom) {
            return null;
        }
        if (mouseY >= y && mouseY < y + header) {
            String desc = module.getDescription();
            if (desc.isBlank() || desc.equals("module.%s.desc".formatted(module.getIdentity()))) return null;
            return new HoverBar.Target(categoryName, module.getName(), desc);
        }
        int bodyTop = y + header + BODY_GAP;
        int bottom = y + height - FOOTER;
        int clipTop = Math.max(viewportTop, bodyTop + PAD);
        int clipBottom = Math.min(viewportBottom, bottom - PAD);
        if (!expanded || clipBottom <= clipTop || mouseY < clipTop || mouseY >= clipBottom
                || mouseX < x + INSET || mouseX > x + CategoryComponent.WIDTH - INSET) {
            return null;
        }
        int currentY = bodyTop + PAD;
        for (var component : visible) {
            if (mouseY >= currentY && mouseY < currentY + component.getHeight()) {
                String desc = component.getArgumentDescription();
                if (desc.isBlank() || desc.equals(component.getArgumentDescriptionKey())) return null;
                return new HoverBar.Target(module.getName(), component.getArgumentName(), desc);
            }
            currentY += component.getHeight();
        }
        return null;
    }

    public boolean onMouseClicked(int x, int y, double mouseX, double mouseY, int mouseButton) {
        if (mouseY < y || mouseY >= y + height || mouseX < x + 4 || mouseX > x + CategoryComponent.WIDTH - 4) return false;
        if (mouseY < y + header) {
            if (mouseButton == 1 && module.isToggleable()) {
                module.setEnabled(!module.isEnabled());
            } else if (mouseButton == 3 && !components.isEmpty()) {
                expanded = !expanded;
            }
        } else if (expanded && mouseButton == 1 && mouseY < y + height - FOOTER - PAD) {
            int currentY = y + header + BODY_GAP + PAD;
            for (var component : visible) {
                if (mouseY >= currentY && mouseY < currentY + component.getHeight()) {
                    component.onMouseClicked(x + CONTROL_X, currentY, mouseX, mouseY);
                    break;
                }
                currentY += component.getHeight();
            }
        }
        return true;
    }

    public void onMouseReleased(int mouseButton) {
        components.forEach(component -> component.onMouseReleased(mouseButton));
    }
}
