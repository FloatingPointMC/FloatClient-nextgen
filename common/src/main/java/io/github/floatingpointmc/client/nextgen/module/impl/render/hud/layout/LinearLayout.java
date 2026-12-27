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
 * Android-style LinearLayout supporting VERTICAL and HORIZONTAL orientations.
 * Strictly prevents child overlap by compressing spacing, re-measuring children,
 * and applying uniform contentScale when natural minimums exceed the parent budget.
 */
public final class LinearLayout extends HudLayout {
    private boolean vertical;

    public LinearLayout(String id, boolean vertical) {
        super(id);
        this.vertical = vertical;
    }

    public boolean isVertical() {
        return vertical;
    }

    public void setVertical(boolean vertical) {
        this.vertical = vertical;
    }

    @Override
    public LayoutType type() {
        return vertical ? LayoutType.LINEAR_VERTICAL : LayoutType.LINEAR_HORIZONTAL;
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
        float availMain = vertical ? availH : availW;
        float usedMain = 0f;
        float maxCross = 0f;

        for (int i = 0; i < vis.size(); i++) {
            HudNode child = vis.get(i);
            float remMain = Math.max(20f, availMain - usedMain);
            if (vertical) {
                child.measure(ctx, availW, remMain);
                usedMain += child.measuredHeight();
                maxCross = Math.max(maxCross, child.measuredWidth());
            } else {
                child.measure(ctx, remMain, availH);
                usedMain += child.measuredWidth();
                maxCross = Math.max(maxCross, child.measuredHeight());
            }
            if (i < vis.size() - 1) usedMain += spacing;
        }

        float gap = effectiveSpacing(vis.size(), sumMain(vis), availMain);
        float totalMain = sumMain(vis) + gap * Math.max(0, vis.size() - 1);
        float scale = totalMain > availMain ? Math.clamp(availMain / Math.max(1f, totalMain), MIN_SCALE, 1f) : 1f;
        if (maxCross > (vertical ? availW : availH)) {
            scale = Math.min(scale, Math.clamp((vertical ? availW : availH) / Math.max(1f, maxCross), MIN_SCALE, 1f));
        }

        float outMain = totalMain * scale + padding * 2f;
        float outCross = maxCross * scale + padding * 2f;
        measuredW = vertical ? Math.min(maxWidth, outCross) : Math.min(maxWidth, outMain);
        measuredH = vertical ? Math.min(maxHeight, outMain) : Math.min(maxHeight, outCross);
        contentScale = scale;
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
        float availMain = vertical ? innerH : innerW;
        float availCross = vertical ? innerW : innerH;

        float rawMain = sumMain(vis);
        float gap = effectiveSpacing(vis.size(), rawMain, availMain);
        float totalGaps = gap * Math.max(0, vis.size() - 1);

        // If still over budget after spacing compression, re-measure proportionally.
        if (rawMain + totalGaps > availMain + 0.5f && rawMain > 0.5f) {
            float targetSum = Math.max(20f, availMain - totalGaps);
            float ratio = targetSum / rawMain;
            for (HudNode child : vis) {
                float childMain = vertical ? child.measuredHeight() : child.measuredWidth();
                float budget = Math.max(16f, childMain * ratio);
                if (vertical) child.measure(ctx, innerW, budget);
                else child.measure(ctx, budget, innerH);
            }
            rawMain = sumMain(vis);
        }

        float maxCross = maxCross(vis);
        float totalMain = rawMain + totalGaps;
        float scale = 1f;
        if (totalMain > availMain + 0.5f) {
            scale = Math.min(scale, availMain / Math.max(1f, totalMain));
        }
        if (maxCross > availCross + 0.5f) {
            scale = Math.min(scale, availCross / Math.max(1f, maxCross));
        }
        contentScale = Math.clamp(scale, MIN_SCALE, 1f);
        float localCross = availCross / contentScale;

        float cursor = (vertical ? y : x) + padding;
        for (int i = 0; i < vis.size(); i++) {
            HudNode child = vis.get(i);
            float cw = child.measuredWidth();
            float ch = child.measuredHeight();
            if (vertical) {
                float cx = x + padding + alignOffset(localCross, cw);
                child.layout(ctx, cx, cursor, cw, ch);
                cursor += ch + gap;
            } else {
                float cy = y + padding + alignOffset(localCross, ch);
                child.layout(ctx, cursor, cy, cw, ch);
                cursor += cw + gap;
            }
        }
    }

    private float effectiveSpacing(int count, float rawMain, float availMain) {
        if (count <= 1) return 0f;
        float natural = rawMain + spacing * (count - 1);
        if (natural <= availMain) return spacing;
        float squeezed = (availMain - rawMain) / (count - 1);
        return Math.clamp(squeezed, Math.min(spacing, MIN_SPACING), spacing);
    }

    private float sumMain(List<HudNode> vis) {
        float sum = 0f;
        for (HudNode child : vis) {
            sum += vertical ? child.measuredHeight() : child.measuredWidth();
        }
        return sum;
    }

    private float maxCross(List<HudNode> vis) {
        float max = 0f;
        for (HudNode child : vis) {
            max = Math.max(max, vertical ? child.measuredWidth() : child.measuredHeight());
        }
        return max;
    }

    @Override
    public int insertionIndex(double localX, double localY) {
        for (int i = 0; i < children.size(); i++) {
            HudNode child = children.get(i);
            if (!child.isEnabled() || child.bounds().isEmpty()) continue;
            if (vertical) {
                if (localY < child.bounds().centerY()) return i;
            } else {
                if (localX < child.bounds().centerX()) return i;
            }
        }
        return children.size();
    }

    @Override
    public Rect insertionIndicator(int index) {
        if (children.isEmpty()) {
            return vertical
                    ? new Rect(bounds.x() + 6f, bounds.centerY() - 1f, Math.max(12f, bounds.width() - 12f), 2f)
                    : new Rect(bounds.centerX() - 1f, bounds.y() + 4f, 2f, Math.max(10f, bounds.height() - 8f));
        }
        int clamped = Math.clamp(index, 0, children.size());
        float gapHalf = Math.max(1f, spacing * 0.5f);
        if (vertical) {
            float yPos;
            if (clamped == 0) yPos = children.getFirst().bounds().y() - gapHalf;
            else if (clamped >= children.size()) yPos = children.getLast().bounds().bottom() + gapHalf;
            else yPos = (children.get(clamped - 1).bounds().bottom() + children.get(clamped).bounds().y()) * 0.5f;
            return new Rect(bounds.x() + padding, yPos - 1f, Math.max(16f, bounds.width() - padding * 2f), 2f);
        } else {
            float xPos;
            if (clamped == 0) xPos = children.getFirst().bounds().x() - gapHalf;
            else if (clamped >= children.size()) xPos = children.getLast().bounds().right() + gapHalf;
            else xPos = (children.get(clamped - 1).bounds().right() + children.get(clamped).bounds().x()) * 0.5f;
            return new Rect(xPos - 1f, bounds.y() + padding, 2f, Math.max(16f, bounds.height() - padding * 2f));
        }
    }
}
