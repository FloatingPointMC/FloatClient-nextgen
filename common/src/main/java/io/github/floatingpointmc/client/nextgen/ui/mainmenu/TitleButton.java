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

package io.github.floatingpointmc.client.nextgen.ui.mainmenu;

import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TitleButton extends AnimatedButton {
    private final @Nullable Identifier icon;

    public TitleButton(String key, @NotNull Runnable clickListener) {
        this(key, 66, 23, false, clickListener, null);
    }

    public TitleButton(String key, int width, int height, boolean accent, @NotNull Runnable clickListener, @Nullable Identifier icon) {
        super(key, width, height, accent, clickListener);
        this.icon = icon;
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        renderHovered(x, y, mouseX, mouseY);
        renderBackground(graphics, x, y, width, height);
        String label = Component.translatable(key).getString();
        if (icon == null) {
            float size = 4.5f;
            float textWidth = FontRegistry.GEIST.width(label, size);
            if (textWidth > width - 13) size *= (width - 13) / textWidth;
            FontRegistry.GEIST.drawString(graphics, label, size,
                    x + (width - FontRegistry.GEIST.width(label, size)) / 2,
                    y + (height - FontRegistry.GEIST.height(label, size)) / 2, Colors.MENU_LABEL, false);
            return;
        }
        RenderUtil.drawImage(graphics, icon, x + 10, y + 8, 10, 10);
        RenderUtil.drawChevron(graphics, x + width - 13, y + height / 2f, 180, Colors.SECONDARY);
        FontRegistry.GEIST.drawString(graphics, label, 5, x + 26,
                y + (height - FontRegistry.GEIST.height(label, 5)) / 2,
                accent ? Colors.MENU_ACCENT_LABEL : Colors.MENU_LABEL, false);
    }
}
