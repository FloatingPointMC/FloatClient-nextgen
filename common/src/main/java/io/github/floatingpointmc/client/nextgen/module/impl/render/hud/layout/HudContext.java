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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudContext {
    private final GuiGraphicsExtractor graphics;
    private final Minecraft mc;
    private final int screenWidth;
    private final int screenHeight;
    private final boolean editMode;
    private final boolean chatFocused;
    private final int sidebarHeight;
    private int topRightBottom;

    public HudContext(GuiGraphicsExtractor graphics, Minecraft mc,
                      int screenWidth, int screenHeight,
                      boolean editMode, boolean chatFocused, int sidebarHeight) {
        this.graphics = graphics;
        this.mc = mc;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.editMode = editMode;
        this.chatFocused = chatFocused;
        this.sidebarHeight = sidebarHeight;
    }

    public GuiGraphicsExtractor graphics() {
        return graphics;
    }

    public Minecraft mc() {
        return mc;
    }

    public int screenWidth() {
        return screenWidth;
    }

    public int screenHeight() {
        return screenHeight;
    }

    public boolean editMode() {
        return editMode;
    }

    public boolean chatFocused() {
        return chatFocused;
    }

    public int sidebarHeight() {
        return sidebarHeight;
    }

    public int topRightBottom() {
        return topRightBottom;
    }

    public void setTopRightBottom(int topRightBottom) {
        this.topRightBottom = Math.max(this.topRightBottom, topRightBottom);
    }
}
