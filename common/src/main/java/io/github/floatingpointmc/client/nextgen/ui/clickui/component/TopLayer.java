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

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.jetbrains.annotations.NotNull;

public abstract class TopLayer {
    protected int x, y;

    public void init(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public abstract void draw(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY);

    public abstract boolean onMouseClicked(double mouseX, double mouseY, int mouseButton);

    public abstract void scroll(double delta);

    public abstract boolean keyPressed(KeyEvent event);

    public abstract void finish();

    public abstract boolean finished();
}
