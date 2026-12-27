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

import java.util.List;

/**
 * Android-style GridLayout that enforces non-overlapping cell sizes with spacing compression and scaling.
 */
public final class GridLayout extends HudLayout {
    public GridLayout(String id) {
        super(id);
    }

    @Override
    public LayoutType type() {
        return LayoutType.GRID;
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
        int cols = Math.min(Math.max(1, columns), vis.size());
        int rows = (vis.size() + cols - 1) / cols;
        float availW = Math.max(1f, maxWidth - padding * 2f);
        float availH = Math.max(1f, maxHeight - padding * 2f);
        float cellBudgetW = Math.max(20f, (availW - spacing * (cols - 1)) / cols);
        float cellBudgetH = Math.max(16f, (availH - spacing * (rows - 1)) / rows);

        float[] colW = new float[cols];
        float[] rowH = new float[rows];
        for (int i = 0; i < vis.size(); i++) {
            HudNode child = vis.get(i);
            child.measure(ctx, cellBudgetW, cellBudgetH);
            int c = i % cols;
            int r = i / cols;
            colW[c] = Math.max(colW[c], child.measuredWidth());
            rowH[r] = Math.max(rowH[r], child.measuredHeight());
        }

        float sumW = sum(colW);
        float sumH = sum(rowH);
        float gapX = compressGap(cols, sumW, availW);
        float gapY = compressGap(rows, sumH, availH);
        float totalW = sumW + gapX * Math.max(0, cols - 1);
        float totalH = sumH + gapY * Math.max(0, rows - 1);

        float scale = 1f;
        if (totalW > availW) scale = Math.min(scale, availW / Math.max(1f, totalW));
        if (totalH > availH) scale = Math.min(scale, availH / Math.max(1f, totalH));
        contentScale = Math.clamp(scale, MIN_SCALE, 1f);
        measuredW = Math.min(maxWidth, totalW * contentScale + padding * 2f);
        measuredH = Math.min(maxHeight, totalH * contentScale + padding * 2f);
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, width, height);
        List<HudNode> vis = visibleChildren(ctx);
        if (vis.isEmpty()) {
            contentScale = 1f;
            return;
        }
        int cols = Math.min(Math.max(1, columns), vis.size());
        int rows = (vis.size() + cols - 1) / cols;
        float innerW = Math.max(1f, width - padding * 2f);
        float innerH = Math.max(1f, height - padding * 2f);

        float[] colW = new float[cols];
        float[] rowH = new float[rows];
        for (int i = 0; i < vis.size(); i++) {
            HudNode child = vis.get(i);
            int c = i % cols;
            int r = i / cols;
            colW[c] = Math.max(colW[c], child.measuredWidth());
            rowH[r] = Math.max(rowH[r], child.measuredHeight());
        }

        float sumW = sum(colW);
        float sumH = sum(rowH);
        float gapX = compressGap(cols, sumW, innerW);
        float gapY = compressGap(rows, sumH, innerH);
        float totalW = sumW + gapX * Math.max(0, cols - 1);
        float totalH = sumH + gapY * Math.max(0, rows - 1);

        float scale = 1f;
        if (totalW > innerW + 0.5f) scale = Math.min(scale, innerW / Math.max(1f, totalW));
        if (totalH > innerH + 0.5f) scale = Math.min(scale, innerH / Math.max(1f, totalH));
        contentScale = Math.clamp(scale, MIN_SCALE, 1f);

        float[] colX = new float[cols];
        float cx = x + padding;
        for (int c = 0; c < cols; c++) {
            colX[c] = cx;
            cx += colW[c] + gapX;
        }
        float[] rowY = new float[rows];
        float ry = y + padding;
        for (int r = 0; r < rows; r++) {
            rowY[r] = ry;
            ry += rowH[r] + gapY;
        }

        for (int i = 0; i < vis.size(); i++) {
            HudNode child = vis.get(i);
            int c = i % cols;
            int r = i / cols;
            float cw = child.measuredWidth();
            float ch = child.measuredHeight();
            child.layout(ctx, colX[c] + alignOffset(colW[c], cw), rowY[r] + alignOffset(rowH[r], ch), cw, ch);
        }
    }

    private float compressGap(int count, float sum, float avail) {
        if (count <= 1) return 0f;
        if (sum + spacing * (count - 1) <= avail) return spacing;
        return Math.clamp((avail - sum) / (count - 1), Math.min(spacing, MIN_SPACING), spacing);
    }

    private static float sum(float[] arr) {
        float s = 0f;
        for (float v : arr) s += v;
        return s;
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
