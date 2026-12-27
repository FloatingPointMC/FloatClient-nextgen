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

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapping horizontal container that moves children onto the next row when squeezed.
 */
public final class FlowLayout extends HudLayout {
    private static final class Line {
        final List<HudNode> items = new ArrayList<>();
        float width;
        float height;
    }

    public FlowLayout(String id) {
        super(id);
    }

    @Override
    public LayoutType type() {
        return LayoutType.FLOW;
    }

    private List<Line> buildLines(List<HudNode> vis, float maxLineW) {
        List<Line> lines = new ArrayList<>();
        Line current = new Line();
        for (HudNode child : vis) {
            float cw = child.measuredWidth();
            float ch = child.measuredHeight();
            float needed = current.items.isEmpty() ? cw : current.width + spacing + cw;
            if (!current.items.isEmpty() && needed > maxLineW) {
                lines.add(current);
                current = new Line();
            }
            current.width = current.items.isEmpty() ? cw : current.width + spacing + cw;
            current.height = Math.max(current.height, ch);
            current.items.add(child);
        }
        if (!current.items.isEmpty()) lines.add(current);
        return lines;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        List<HudNode> vis = visibleChildren(ctx);
        if (vis.isEmpty()) {
            measuredW = ctx.editMode() ? EMPTY_WIDTH : 0f;
            measuredH = ctx.editMode() ? EMPTY_HEIGHT : 0f;
            contentScale = 1f;
            return;
        }
        float availW = Math.max(1f, maxWidth - padding * 2f);
        float availH = Math.max(1f, maxHeight - padding * 2f);
        for (HudNode child : vis) {
            child.measure(ctx, availW, availH);
        }
        List<Line> lines = buildLines(vis, availW);
        float contentW = 0f;
        float contentH = 0f;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            contentW = Math.max(contentW, line.width);
            contentH += line.height;
            if (i < lines.size() - 1) contentH += spacing;
        }
        float scale = 1f;
        if (contentW > availW) scale = Math.min(scale, availW / Math.max(1f, contentW));
        if (contentH > availH) scale = Math.min(scale, availH / Math.max(1f, contentH));
        contentScale = Math.clamp(scale, MIN_SCALE, 1f);
        measuredW = Math.min(maxWidth, contentW * contentScale + padding * 2f);
        measuredH = Math.min(maxHeight, contentH * contentScale + padding * 2f);
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, width, height);
        List<HudNode> vis = visibleChildren(ctx);
        if (vis.isEmpty()) {
            contentScale = 1f;
            return;
        }
        float innerW = Math.max(1f, width - padding * 2f);
        float innerH = Math.max(1f, height - padding * 2f);
        List<Line> lines = buildLines(vis, innerW);
        float contentW = 0f;
        float contentH = 0f;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            contentW = Math.max(contentW, line.width);
            contentH += line.height;
            if (i < lines.size() - 1) contentH += spacing;
        }
        float scale = 1f;
        if (contentW > innerW + 0.5f) scale = Math.min(scale, innerW / Math.max(1f, contentW));
        if (contentH > innerH + 0.5f) scale = Math.min(scale, innerH / Math.max(1f, contentH));
        contentScale = Math.clamp(scale, MIN_SCALE, 1f);
        float localW = innerW / contentScale;

        float cursorY = y + padding;
        for (Line line : lines) {
            float cursorX = x + padding + alignOffset(localW, line.width);
            for (HudNode child : line.items) {
                float cw = child.measuredWidth();
                float ch = child.measuredHeight();
                child.layout(ctx, cursorX, cursorY + alignOffset(line.height, ch), cw, ch);
                cursorX += cw + spacing;
            }
            cursorY += line.height + spacing;
        }
    }

    @Override
    public int insertionIndex(double localX, double localY) {
        for (int i = 0; i < children.size(); i++) {
            HudNode child = children.get(i);
            if (!child.isEnabled() || child.bounds().isEmpty()) continue;
            Rect r = child.bounds();
            if (localY < r.y() - spacing * 0.5f) return i;
            if (localY <= r.bottom() + spacing * 0.5f && localX < r.centerX()) return i;
        }
        return children.size();
    }

    @Override
    public Rect insertionIndicator(int index) {
        if (children.isEmpty()) {
            return new Rect(bounds.centerX() - 1f, bounds.y() + 4f, 2f, Math.max(10f, bounds.height() - 8f));
        }
        int clamped = Math.clamp(index, 0, children.size());
        if (clamped >= children.size()) {
            Rect last = children.getLast().bounds();
            return new Rect(last.right() + spacing * 0.5f - 1f, last.y(), 2f, Math.max(10f, last.height()));
        }
        Rect r = children.get(clamped).bounds();
        return new Rect(r.x() - spacing * 0.5f - 1f, r.y(), 2f, Math.max(10f, r.height()));
    }
}
