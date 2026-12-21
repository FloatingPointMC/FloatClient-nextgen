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

package io.github.floatingpointmc.client.nextgen.ui.font;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import lombok.extern.log4j.Log4j2;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

@Log4j2
public final class FontRegistry {
    private static final FontDescription.Resource HUD_FACE = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(FloatClientNextgen.MOD_ID, "hud"));

    // Inherit Geist without overriding explicit fonts, click events or formatting supplied by the server.
    public static Component hudText(Component text) {
        return Component.empty().withStyle(style -> style.withFont(HUD_FACE)).append(text);
    }

    public static final Font BALOO;
    public static final Font GEIST;
    public static final Font GEIST_BOLD;
    public static final Font SANS;

    static {
        BALOO = getFont("baloo");
        GEIST = getFont("geist");
        GEIST_BOLD = getFont("geist-bold");
        SANS = getFont("sans");
    }

    private static @NotNull Font getFont(@NotNull String path) {
        return new Font(Identifier.fromNamespaceAndPath(FloatClientNextgen.MOD_ID, "fonts/%s.ttf".formatted(path)));
    }

    public static void init() {
        log.info("Loaded {} fonts.", 2);
    }
}
