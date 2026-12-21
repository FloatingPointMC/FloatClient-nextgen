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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.TopLayer;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

public class SelectionListComponent extends ArgumentComponent<SelectionList> {
    private final TopLayer layer = new TopLayer() {
        private static final Identifier SELECTED = Identifier.fromNamespaceAndPath("floatclient_nextgen", "clickui/selected.png");
        private FunctionUtil<Integer> alpha;
        private FunctionUtil<Float> pos;
        private boolean expand = true;
        private int triggerY;

        @Override
        public void init(int x, int y) {
            triggerY = y - 20;
            int height = 18 * argument.getModes().size() + 6;
            boolean above = y + height > ClickUI.viewportHeight() - 4;
            super.init(x, above ? Math.max(4, triggerY - height - 2) : y);
            expand = true;
            alpha = FunctionUtil.cubicBezier(0, 255, 160, 0.25f, 1, 0.5f, 1);
            pos = FunctionUtil.cubicBezier(above ? 6f : -6f, 0, 160, 0.25f, 1, 0.5f, 1);
        }

        @Override
        public void draw(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            int alpha = Math.min(this.alpha.calculate(), ClickUI.alphaAnimation.calculate());
            float offset = pos.calculate();
            RenderUtil.glass(graphics, x, y + offset, x + 72, y + 18 * argument.getModes().size() + 6 + offset,
                    10, MathUtil.reAlpha(0x251A39, (int) (alpha * .97f)));
            for (int i = 0; i < argument.getModes().size(); i++) {
                String mode = argument.getModes().get(i);
                if (argument.isCurrent(mode)) {
                    RenderUtil.drawRoundedRect(graphics, x + 3, y + 18 * i + 3 + offset, x + 69, y + 18 * i + 21 + offset, 8, MathUtil.reAlpha(Colors.MAIN_THEME, (int) (alpha * 0.75f)));
                    FontRegistry.GEIST.drawString(graphics, getValue(mode), 3.5f, x + 10, y + 18 * i + 7 + offset, MathUtil.reAlpha(Colors.CLICK_HEADING, alpha));
                    RenderUtil.drawImage(graphics, SELECTED, x + 56, (int) (y + 18 * i + 8 + offset), 8, 8, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
                } else {
                    FontRegistry.GEIST.drawString(graphics, getValue(mode), 3.5f, x + 10, y + 18 * i + 7 + offset, MathUtil.reAlpha(Colors.CLICK_LABEL, alpha));
                }
            }
        }

        @Override
        public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
            if (MathUtil.isHovered(x, triggerY, x + 72, triggerY + 18, mouseX, mouseY)) return false;
            if (expand) {
                for (int i = 0; i < argument.getModes().size(); i++) {
                    if (MathUtil.isHovered(x + 3, y + 18 * i + 3, x + 69, y + 18 * i + 21, mouseX, mouseY)) {
                        String newMode = argument.getModes().get(i);
                        if (!argument.isCurrent(newMode)) argument.setValue(newMode);
                        break;
                    }
                }
                finish();
                return true;
            }
            return false;
        }

        @Override
        public void finish() {
            if (!expand) return;
            expand = false;
            alpha = FunctionUtil.cubicBezier(alpha.calculate(), 0, 160, 0.25f, 1, 0.5f, 1);
            pos = FunctionUtil.cubicBezier(pos.calculate(), y < triggerY ? 6f : -6f, 160, 0.25f, 1, 0.5f, 1);
            expanded = false;
            angle = FunctionUtil.linear(angle.calculate(), -90, 200);
        }

        @Override
        public boolean finished() {
            return alpha.calculate() == 0 && !expand;
        }
    };
    private @NotNull FunctionUtil<Integer> angle = FunctionUtil.done(-90);
    public boolean expanded = false, currentExpanded;

    public SelectionListComponent(@NotNull Module parent, @NonNull SelectionList argument) {
        super(parent, argument);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int labelColor = MathUtil.reAlpha(Colors.CLICK_LABEL, ClickUI.alphaAnimation.calculate());
        int iconColor = MathUtil.reAlpha(Colors.CLICK_ICON, ClickUI.alphaAnimation.calculate());
        if (currentExpanded != expanded) {
            currentExpanded = expanded;
            angle = FunctionUtil.linear(angle.calculate(), expanded ? 90 : -90, 200);
            if (expanded) {
                layer.init(x, y + 32);
                ClickUI.topLayer = layer;
            } else {
                layer.finish();
            }
        }
        FontRegistry.GEIST.drawString(graphics, getArgumentName(), 3.5f, x, y, labelColor);
        RenderUtil.glass(graphics, x, y + 12, x + 72, y + 30, 9, expanded ? 0xB2704ABD : 0xA448395F);
        FontRegistry.GEIST.drawString(graphics, getValue(argument.getValue()), 3.5f, x + 6, y + 16, MathUtil.reAlpha(Colors.CLICK_HEADING, ClickUI.alphaAnimation.calculate()));
        RenderUtil.drawChevron(graphics, x + 64, y + 21, angle.calculate(), iconColor);
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y + 12, x + 72, y + 30, mouseX, mouseY)) {
            expanded = !expanded;
        }
    }

    @Override
    public int getHeight() {
        return 34;
    }

    private String getValue(@NotNull String value) {
        return LanguageManager.get("module." + parent.getIdentity() + "." + argument.identity + ".entry." + value);
    }
}
