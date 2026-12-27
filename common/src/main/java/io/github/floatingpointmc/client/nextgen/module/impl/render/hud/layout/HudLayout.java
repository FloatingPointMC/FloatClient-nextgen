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

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public abstract class HudLayout implements HudNode {
    public enum LayoutType {
        SCREEN("ScreenLayout", "hud.layout.screen"),
        LINEAR_VERTICAL("LinearLayout", "hud.layout.vertical"),
        LINEAR_HORIZONTAL("LinearLayout", "hud.layout.horizontal"),
        FLOW("FlowLayout", "hud.layout.flow"),
        GRID("GridLayout", "hud.layout.grid");

        public final String xmlTag;
        public final String langKey;

        LayoutType(String xmlTag, String langKey) {
            this.xmlTag = xmlTag;
            this.langKey = langKey;
        }

        public String label() {
            return LanguageManager.get(langKey);
        }

        public LayoutType nextEditable() {
            return switch (this) {
                case LINEAR_VERTICAL -> LINEAR_HORIZONTAL;
                case LINEAR_HORIZONTAL -> FLOW;
                case FLOW -> GRID;
                case GRID, SCREEN -> LINEAR_VERTICAL;
            };
        }
    }

    public enum CrossAlign {
        START, CENTER, END;

        public String xmlValue() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static CrossAlign parse(@Nullable String raw) {
            if (raw == null) return START;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "center" -> CENTER;
                case "end" -> END;
                default -> START;
            };
        }

        public CrossAlign next() {
            return switch (this) {
                case START -> CENTER;
                case CENTER -> END;
                case END -> START;
            };
        }

        public String label() {
            return LanguageManager.get("hud.align." + xmlValue());
        }
    }

    protected static final float EMPTY_WIDTH = 76f;
    protected static final float EMPTY_HEIGHT = 26f;
    protected static final float MIN_SPACING = 2f;
    protected static final float MIN_SCALE = 0.45f;

    private final String id;
    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    protected final List<HudNode> children = new ArrayList<>();
    protected float padding;
    protected float spacing = 8f;
    protected CrossAlign align = CrossAlign.START;
    protected int columns = 2;
    protected float measuredW;
    protected float measuredH;
    protected Rect bounds = Rect.EMPTY;
    protected float contentScale = 1f;

    protected HudLayout(String id) {
        this.id = id;
    }

    public abstract LayoutType type();

    public boolean isScreen() {
        return false;
    }

    @Override
    public boolean isContainer() {
        return true;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return type().label();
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

    public List<HudNode> children() {
        return Collections.unmodifiableList(children);
    }

    public void addChild(HudNode child) {
        addChild(children.size(), child);
    }

    public void addChild(int index, HudNode child) {
        if (child == this || (child instanceof HudLayout layout && layout.isAncestorOf(this))) {
            return;
        }
        HudLayout oldParent = child.parent();
        int adjustedIndex = index;
        if (oldParent == this) {
            int current = children.indexOf(child);
            if (current >= 0) {
                children.remove(current);
                if (current < adjustedIndex) {
                    adjustedIndex--;
                }
            }
        } else if (oldParent != null) {
            oldParent.removeChild(child);
        }
        adjustedIndex = Math.clamp(adjustedIndex, 0, children.size());
        children.add(adjustedIndex, child);
        child.setParent(this);
    }

    public boolean removeChild(HudNode child) {
        boolean removed = children.remove(child);
        if (removed && child.parent() == this) {
            child.setParent(null);
        }
        return removed;
    }

    public void clearChildren() {
        for (HudNode child : children) {
            if (child.parent() == this) {
                child.setParent(null);
            }
        }
        children.clear();
    }

    public boolean isAncestorOf(HudNode node) {
        HudLayout cursor = node.parent();
        while (cursor != null) {
            if (cursor == this) return true;
            cursor = cursor.parent();
        }
        return false;
    }

    public float padding() {
        return padding;
    }

    public void setPadding(float padding) {
        this.padding = Math.max(0f, padding);
    }

    public float spacing() {
        return spacing;
    }

    public void setSpacing(float spacing) {
        this.spacing = Math.clamp(spacing, 0f, 48f);
    }

    public CrossAlign align() {
        return align;
    }

    public void setAlign(CrossAlign align) {
        this.align = align == null ? CrossAlign.START : align;
    }

    public int columns() {
        return columns;
    }

    public void setColumns(int columns) {
        this.columns = Math.clamp(columns, 1, 8);
    }

    public float contentScale() {
        return contentScale;
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return measuredH;
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        if (!enabled) return false;
        if (ctx.editMode()) return true;
        for (HudNode child : children) {
            if (child.isVisibleNow(ctx)) return true;
        }
        return false;
    }

    protected List<HudNode> visibleChildren(HudContext ctx) {
        List<HudNode> result = new ArrayList<>(children.size());
        for (HudNode child : children) {
            if (ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx)) {
                result.add(child);
            }
        }
        return result;
    }

    protected float contentOriginX() {
        return bounds.x() + padding;
    }

    protected float contentOriginY() {
        return bounds.y() + padding;
    }

    protected float alignOffset(float available, float itemSize) {
        float free = Math.max(0f, available - itemSize);
        return switch (align) {
            case CENTER -> free * 0.5f;
            case END -> free;
            default -> 0f;
        };
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        if (!enabled) return;
        boolean scaled = !isScreen() && contentScale < 0.999f;
        if (scaled) {
            float ox = contentOriginX();
            float oy = contentOriginY();
            var pose = ctx.graphics().pose();
            pose.pushMatrix();
            try {
                pose.translate(ox, oy).scale(contentScale).translate(-ox, -oy);
                collectChildMasks(ctx, masks);
            } finally {
                pose.popMatrix();
            }
        } else {
            collectChildMasks(ctx, masks);
        }
    }

    private void collectChildMasks(HudContext ctx, List<OperationRenderState> masks) {
        for (HudNode child : children) {
            if (ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx)) {
                child.collectMasks(ctx, masks);
            }
        }
    }

    @Override
    public void render(HudContext ctx) {
        if (!enabled) return;
        boolean scaled = !isScreen() && contentScale < 0.999f;
        if (scaled) {
            float ox = contentOriginX();
            float oy = contentOriginY();
            var pose = ctx.graphics().pose();
            pose.pushMatrix();
            try {
                pose.translate(ox, oy).scale(contentScale).translate(-ox, -oy);
                renderChildren(ctx);
            } finally {
                pose.popMatrix();
            }
        } else {
            renderChildren(ctx);
        }
    }

    private void renderChildren(HudContext ctx) {
        for (HudNode child : children) {
            if (ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx)) {
                child.render(ctx);
            }
        }
    }

    @Override
    public boolean mouseClicked(HudContext ctx, double mouseX, double mouseY, int button) {
        if (!enabled) return false;
        double lx = mouseX;
        double ly = mouseY;
        if (!isScreen() && contentScale < 0.999f) {
            float ox = contentOriginX();
            float oy = contentOriginY();
            lx = ox + (mouseX - ox) / contentScale;
            ly = oy + (mouseY - oy) / contentScale;
        }
        for (int i = children.size() - 1; i >= 0; i--) {
            HudNode child = children.get(i);
            if ((ctx.editMode() ? child.isEnabled() : child.isVisibleNow(ctx))
                    && child.mouseClicked(ctx, lx, ly, button)) {
                return true;
            }
        }
        return false;
    }

    public Rect toScreenRect(Rect localRect) {
        float x = localRect.x();
        float y = localRect.y();
        float w = localRect.width();
        float h = localRect.height();
        HudLayout cursor = this;
        while (cursor != null) {
            if (!cursor.isScreen() && cursor.contentScale < 0.999f) {
                float ox = cursor.contentOriginX();
                float oy = cursor.contentOriginY();
                x = ox + (x - ox) * cursor.contentScale;
                y = oy + (y - oy) * cursor.contentScale;
                w *= cursor.contentScale;
                h *= cursor.contentScale;
            }
            cursor = cursor.parent();
        }
        return new Rect(x, y, w, h);
    }

    public double[] toLocalPoint(double screenX, double screenY) {
        if (parent == null) {
            if (!isScreen() && contentScale < 0.999f) {
                float ox = contentOriginX();
                float oy = contentOriginY();
                return new double[]{ox + (screenX - ox) / contentScale, oy + (screenY - oy) / contentScale};
            }
            return new double[]{screenX, screenY};
        }
        double[] p = parent.toLocalPoint(screenX, screenY);
        if (!isScreen() && contentScale < 0.999f) {
            float ox = contentOriginX();
            float oy = contentOriginY();
            p[0] = ox + (p[0] - ox) / contentScale;
            p[1] = oy + (p[1] - oy) / contentScale;
        }
        return p;
    }

    public Rect screenBoundsOf(HudNode node) {
        if (node.parent() == null) return node.bounds();
        return node.parent().toScreenRect(node.bounds());
    }

    public abstract int insertionIndex(double localX, double localY);

    public abstract Rect insertionIndicator(int index);
}
