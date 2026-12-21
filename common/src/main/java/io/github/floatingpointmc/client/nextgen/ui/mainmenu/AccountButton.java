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
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public class AccountButton extends AnimatedButton {
    private static final Minecraft mc = Minecraft.getInstance();

    private GameProfile profile;
    private Supplier<Identifier> skin;

    public float profileWidth() {
        return FontRegistry.GEIST.width(mc.getUser().getName(), 6) + 40;
    }

    private Identifier texture() {
        GameProfile current = mc.getGameProfile();
        if (skin == null || !current.equals(profile)) {
            profile = current;
            var lookup = mc.getSkinManager().createLookup(current, false);
            skin = () -> lookup.get().body().texturePath();
        }
        return skin.get();
    }

    public AccountButton(@NotNull String key, int width, int height, boolean accent, @NotNull Runnable clickListener) {
        super(key, width, height, accent, clickListener);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        float left = x - profileWidth();
        hovered = MathUtil.isHovered(left, y, x, y + 28, mouseX, mouseY);
        renderBackground(graphics, left, y, x - left, 28);
        PlayerFaceExtractor.extractRenderState(graphics, texture(), (int) left + 8, y + 6, 16, true, false, -1);
        FontRegistry.GEIST.drawString(graphics, mc.getUser().getName(), 6, left + 30, y + 6, Colors.MENU_LABEL);
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        float left = x - profileWidth();
        if (MathUtil.isHovered(left, y, x, y + 28, mouseX, mouseY)) {
            clickListener.run();
        }
    }
}
