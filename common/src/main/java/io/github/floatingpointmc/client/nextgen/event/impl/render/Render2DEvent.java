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

package io.github.floatingpointmc.client.nextgen.event.impl.render;

import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.Sidebar;
import io.github.vlouboos.standaloneevent.api.Event;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

@RequiredArgsConstructor
public final class Render2DEvent extends Event {
    public final GuiGraphicsExtractor graphics;
    public @Nullable Sidebar sidebar;
    public boolean sidebarHandled;
    public int sidebarHeight;
    public int topRightBottom;
}
