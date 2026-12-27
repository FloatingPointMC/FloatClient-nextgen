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

/**
 * Root container representing the whole viewport.
 * Overlap between direct children of ScreenLayout is intentionally allowed.
 */
public final class ScreenLayout extends HudLayout {
    public ScreenLayout() {
        super("screen");
    }

    @Override
    public LayoutType type() {
        return LayoutType.SCREEN;
    }

    @Override
    public boolean isScreen() {
        return true;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        measuredW = maxWidth;
        measuredH = maxHeight;
        for (HudNode child : children) {
            if (!(ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx))) continue;
            LayoutParams p = child.layoutParams();
            float cw = Math.max(1f, maxWidth - p.marginHorizontal());
            float ch = Math.max(1f, maxHeight - p.marginVertical());
            child.measure(ctx, cw, ch);
        }
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, width, height);
        contentScale = 1f;
        for (HudNode child : children) {
            if (!(ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx))) continue;
            LayoutParams p = child.layoutParams();
            float cw = Math.min(child.measuredWidth(), Math.max(0f, width - p.marginHorizontal()));
            float ch = Math.min(child.measuredHeight(), Math.max(0f, height - p.marginVertical()));
            float availW = Math.max(0f, width - p.marginHorizontal() - cw);
            float availH = Math.max(0f, height - p.marginVertical() - ch);
            float cx = x + p.marginLeft() + p.biasX() * availW;
            float cy = y + p.marginTop() + p.biasY() * availH;
            child.layout(ctx, cx, cy, cw, ch);
        }
    }

    public void updateBiasFromPosition(HudNode child, float targetX, float targetY) {
        LayoutParams p = child.layoutParams();
        float cw = child.bounds().width() > 0f ? child.bounds().width() : child.measuredWidth();
        float ch = child.bounds().height() > 0f ? child.bounds().height() : child.measuredHeight();
        float availW = bounds.width() - p.marginHorizontal() - cw;
        float availH = bounds.height() - p.marginVertical() - ch;
        float bx = availW > 0.5f ? (targetX - (bounds.x() + p.marginLeft())) / availW : 0f;
        float by = availH > 0.5f ? (targetY - (bounds.y() + p.marginTop())) / availH : 0f;
        p.bias(bx, by);
    }

    @Override
    public int insertionIndex(double localX, double localY) {
        return children.size();
    }

    @Override
    public Rect insertionIndicator(int index) {
        return Rect.EMPTY;
    }
}
