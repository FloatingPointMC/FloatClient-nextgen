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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class WatermarkComponent implements DraggableComponent {
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon_256x256.png");
    private static final float HEIGHT = 24f;

    private final CheckBox showVersion = new CheckBox("showversion", true);
    private final List<Argument<?>> args = List.of(showVersion);
    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    private float measuredW;
    private float brandWidth;
    private float brandHeight;
    private float verHeight;
    private Rect bounds = Rect.EMPTY;

    @Override
    public String id() {
        return "watermark";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("hud.component.watermark");
    }

    @Override
    public List<Argument<?>> arguments() {
        return args;
    }

    @Override
    public @Nullable HudLayout parent() {
        return parent;
    }

    @Override
    public void setParent(@Nullable HudLayout parent) {
        this.parent = parent;
    }

    @Override
    public LayoutParams layoutParams() {
        return params;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        return enabled;
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        String brand = FloatClientNextgen.NAME;
        brandWidth = FontRegistry.GEIST_BOLD.width(brand, 5.6f);
        brandHeight = FontRegistry.GEIST_BOLD.height(brand, 5.6f);
        if (showVersion.getValue()) {
            String version = FloatClientNextgen.EDITION + FloatClientNextgen.VERSION;
            float verWidth = FontRegistry.GEIST.width(version, 4.4f);
            verHeight = FontRegistry.GEIST.height(version, 4.4f);
            measuredW = 23f + brandWidth + 6f + 7f + verWidth + 10f;
        } else {
            measuredW = 23f + brandWidth + 10f;
        }
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return HEIGHT;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, measuredW, HEIGHT);
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        if (!enabled || bounds.isEmpty()) return;
        var mask = RenderUtil.glassMask(ctx.graphics(), bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), GlassStyle.CARD, 255);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        if (!enabled || bounds.isEmpty()) return;
        GuiGraphicsExtractor g = ctx.graphics();
        float left = bounds.x();
        float top = bounds.y();
        float right = bounds.right();
        float bottom = bounds.bottom();

        String brand = FloatClientNextgen.NAME;
        float brandX = left + 23f;

        RenderUtil.glass(g, left, top, right, bottom, GlassStyle.CARD, Colors.HUD);
        RenderUtil.drawImage(g, ICON, Math.round(left + 5f), Math.round(top + 5f), 14, 14);
        FontRegistry.GEIST_BOLD.drawString(g, brand, 5.6f, brandX, top + (HEIGHT - brandHeight) * 0.5f, Colors.PRIMARY, true);
        if (showVersion.getValue()) {
            String version = FloatClientNextgen.EDITION + FloatClientNextgen.VERSION;
            float dividerX = brandX + brandWidth + 6f;
            float verX = dividerX + 7f;
            int divInt = Math.round(dividerX);
            g.fill(divInt, Math.round(top + 6f), divInt + 1, Math.round(top + 18f), Colors.DIVIDER);
            FontRegistry.GEIST.drawString(g, version, 4.4f, verX, top + (HEIGHT - verHeight) * 0.5f, Colors.SECONDARY, true);
        }
    }
}
