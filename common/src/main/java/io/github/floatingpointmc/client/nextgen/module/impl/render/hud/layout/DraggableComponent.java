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

import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Contract for HUD widgets managed inside the layout tree.
 * Notification is intentionally excluded from this interface.
 */
public interface DraggableComponent extends HudNode {
    default List<Argument<?>> arguments() {
        return List.of();
    }

    default void tick(Minecraft mc) {
    }

    default void onPlayerTicked() {
    }

    default void reset() {
    }

    @Override
    default boolean isContainer() {
        return false;
    }
}
