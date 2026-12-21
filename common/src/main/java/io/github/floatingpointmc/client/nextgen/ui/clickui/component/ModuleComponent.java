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
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.CheckBoxComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.RangeSliderComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.SelectionListComponent;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl.SliderComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import lombok.Getter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;

public class ModuleComponent {
    private final Module module;
    private final ArrayList<ArgumentComponent<?>> components;
    @Getter
    private int expectHeight;
    private boolean expanded;
    @Getter
    private @NotNull FunctionUtil<Integer> height;
    private FunctionUtil<Integer> angle = FunctionUtil.done(-90);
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
                case RangeSlider rangeSlider -> components.add(new RangeSliderComponent(module, rangeSlider));
                case null, default -> {
                }
            }
        }
        expectHeight = 20;
        height = FunctionUtil.done(20);
        enabled = new Spring(module.isEnabled() ? 1 : 0);
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alphaAnimation.calculate();
        float active = enabled.approach(module.isEnabled() ? 1 : 0);
        float focus = hover.approach(MathUtil.isHovered(x + 4, y, x + 96, y + 19, mouseX, mouseY) ? 1 : 0);
        int nameColor = MathUtil.reAlpha(module.isEnabled() ? Colors.CLICK_ACTIVE : Colors.CLICK_LABEL, alpha);
        if (focus > .01f) {
            RenderUtil.drawRoundedRect(graphics, x + 4, y + 1, x + 96, y + 18, 5,
                    MathUtil.reAlpha(Colors.CLICK_HEADING, (int) (alpha * focus * .07f)));
        }
        if (active > .01f) {
            float half = 5 * active;
            RenderUtil.drawRoundedRect(graphics, x + 3, y + 9.5f - half, x + 5, y + 9.5f + half, 1,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, (int) (alpha * active * .85f)));
        }
        FontRegistry.GEIST.drawString(graphics, module.getName(), 4f, x + 12, y + 4, nameColor, false);
        if (!module.getArguments().isEmpty()) {
            RenderUtil.drawChevron(graphics, x + 88, y + 10, angle.calculate(), MathUtil.reAlpha(Colors.CLICK_ICON, alpha));
            if (expanded || height.calculate() != 20) {
                int currentY = 28;
                RenderUtil.glass(graphics, x + 8, y + 22, x + 92, y + height.calculate() - 3, 8,
                        MathUtil.reAlpha(Colors.INSET, alpha * 116 / 255));
                graphics.enableScissor(x + 4, y, x + 96, y + height.calculate());
                for (ArgumentComponent<?> component : components) {
                    if (component.isDisplayable()) {
                        component.draw(graphics, x + 14, y + currentY, mouseX, mouseY);
                        currentY += component.getHeight();
                    }
                }
                graphics.disableScissor();
            }
        }
    }

    public boolean onMouseClicked(int x, int y, double mouseX, double mouseY, int mouseButton) {
        if (MathUtil.isHovered(x + 4, y, x + 96, y + height.calculate(), mouseX, mouseY)) {
            if (MathUtil.isHovered(x + 4, y, x + 96, y + 19, mouseX, mouseY)) {
                if (mouseButton == 1 && module.isToggleable()) {
                    module.setEnabled(!module.isEnabled());
                } else if (mouseButton == 3 && !module.getArguments().isEmpty()) {
                    expanded = !expanded;
                }
            } else if (expanded && mouseButton == 1) {
                int currentY = 28;
                for (ArgumentComponent<?> component : components) {
                    if (component.isDisplayable()) {
                        component.onMouseClicked(x + 14, y + currentY, mouseX, mouseY);
                        currentY += component.getHeight();
                    }
                }
            }
            return true;
        }
        return false;
    }

    public void onMouseReleased(int mouseButton) {
        components.forEach(component -> component.onMouseReleased(mouseButton));
    }


    public void tick() {
        int currentY = 20;
        if (expanded) {
            currentY += 8;
            for (ArgumentComponent<?> component : components) {
                if (component.isDisplayable()) currentY += component.getHeight();
            }
            currentY += 5;
        }
        if (expectHeight != currentY) {
            expectHeight = currentY;
            height = FunctionUtil.easeOutQuad(height.calculate(), expectHeight, 200);
            angle = FunctionUtil.linear(angle.calculate(), expanded ? 90 : -90, 200);
        }
    }
}
