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
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.util.function.Supplier;

public class AccountButton extends AnimatedButton {
    private static final Minecraft mc = Minecraft.getInstance();

    static final int HEIGHT = 28;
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

    public AccountButton(@NotNull Runnable clickListener) {
        super("account", 0, HEIGHT, false, clickListener);
    }

    @Override
    protected float radius() {
        return HEIGHT / 2f;
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        float left = x - profileWidth();
        hovered = MathUtil.isHovered(left, y, x, y + HEIGHT, mouseX, mouseY);
        renderBackground(graphics, left, y, x - left, HEIGHT);
        PlayerFaceExtractor.extractRenderState(graphics, texture(), (int) left + 8, y + 6, 16, true, false, -1);
        String name = mc.getUser().getName();
        FontRegistry.GEIST.drawString(graphics, name, 6, left + 30,
                y + (HEIGHT - FontRegistry.GEIST.height(name, 6)) / 2, Colors.MENU_LABEL);
    }

    @Override
    protected void renderBackground(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
        emphasis = highlight.approach(hovered ? 1 : focused ? .55f : 0);
        Color fill = MathUtil.interpolate(new Color(0x3612141E, true), new Color(0x58242838, true), emphasis);
        RenderUtil.glass(graphics, x, y, x + width, y + height, radius(), fill.getRGB());
        if (focused) {
            RenderUtil.drawRoundedOutline(graphics, x, y, x + width, y + height, radius(), 1.25f, Colors.CLICK_ACTIVE);
        }
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        float left = x - profileWidth();
        if (MathUtil.isHovered(left, y, x, y + HEIGHT, mouseX, mouseY)) {
            activate();
        }
    }

    public float buttonWidth() {
        return FontRegistry.GEIST.width(mc.getUser().getName(), 6) + 32;
    }
}
