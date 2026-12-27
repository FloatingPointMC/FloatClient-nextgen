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

package io.github.floatingpointmc.client.nextgen.ui.hud;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.*;

public final class HudEditorScreen extends Screen {
    private static final float DOCK_H = 30f;
    private static final float DOCK_PAD_X = 8f;
    private static final float BTN_H = 20f;
    private static final float BTN_GAP = 4f;
    private static final float SNAP_DIST = 5f;
    private static final float EDGE_SNAP = 6f;
    private static final float PARAM_W = 190f;
    private static final float PARAM_HEADER_H = 24f;
    private static final long DOUBLE_CLICK_MS = 320L;
    private static final DecimalFormat PARAM_FORMAT = new DecimalFormat("0.##");

    private enum PopoverMode {
        NONE, WIDGETS, ADD_LAYOUT
    }

    private record ParamRow(Argument<?> arg, float x, float y, float w, float h, float trackX, float trackW) {}

    private record LayoutBadge(HudLayout layout, Rect rect) {}

    private record DockButton(String id, String label, float x, float y, float w, float h,
                              boolean accent, boolean active, boolean danger, Runnable action) {
        boolean contains(double mx, double my) {
            return MathUtil.isHovered(x, y, x + w, y + h, mx, my);
        }
    }

    private final @Nullable Screen parent;
    private final HUD hud;
    private final HudLayoutManager manager;

    private final Spring entrance = new Spring(0);
    private final Spring dockYSpring = new Spring(0);
    private final Map<String, Spring> switchSprings = new HashMap<>();
    private final Map<String, Spring> paramSwitchSprings = new HashMap<>();
    private final List<DockButton> dockButtons = new ArrayList<>();
    private final List<ParamRow> paramRows = new ArrayList<>();
    private final List<HudLayout> allLayouts = new ArrayList<>();
    private final List<LayoutBadge> layoutBadges = new ArrayList<>();

    private @Nullable HudNode selectedNode;
    private @Nullable HudNode hoveredNode;
    private @Nullable DraggableComponent paramTarget;
    private @Nullable DraggableComponent lastClickedComp;
    private long lastClickMs;
    private Rect paramRect = Rect.EMPTY;
    private Rect paramCloseRect = Rect.EMPTY;
    private Spring paramReveal = new Spring(0);
    private @Nullable Slider activeParamSlider;
    private float activeSliderX;
    private float activeSliderW;
    private PopoverMode popover = PopoverMode.NONE;
    private Rect dockRect = Rect.EMPTY;
    private Rect popoverRect = Rect.EMPTY;
    private boolean dockAtTop;
    private boolean dockInitialized;

    private @Nullable HudNode draggingNode;
    private float grabOffsetX;
    private float grabOffsetY;
    private float dragScreenX;
    private float dragScreenY;
    private float dragW;
    private float dragH;
    private boolean didDragMove;
    private @Nullable HudLayout dropLayout;
    private int dropIndex = -1;
    private float guideX = -1f;
    private float guideY = -1f;

    public HudEditorScreen(@Nullable Screen parent, HUD hud) {
        super(Component.literal(LanguageManager.get("hud.editor.title")));
        this.parent = parent;
        this.hud = hud;
        this.manager = hud.layoutManager();
    }

    @Override
    protected void init() {
        dockInitialized = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        manager.save();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor g) {
        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        int alpha = Math.round(255 * progress);
        double mouseX = g.mouseX();
        double mouseY = g.mouseY();

        g.fill(0, 0, width, height, MathUtil.reAlpha(0xFF080A12, Math.round(0x38 * progress)));

        // Subtle alignment grid dots
        int dotCol = MathUtil.reAlpha(0x16FFFFFF, Math.round(0x16 * progress));
        for (int gx = 32; gx < width; gx += 32) {
            for (int gy = 32; gy < height; gy += 32) {
                g.fill(gx, gy, gx + 1, gy + 1, dotCol);
            }
        }

        // Layout and render live HUD widgets
        HudContext ctx = new HudContext(g, minecraft, width, height, true, false, 0);
        manager.layout(ctx);
        List<OperationRenderState> masks = new ArrayList<>();
        manager.collectMasks(ctx, masks);
        if (!masks.isEmpty()) {
            BlurUtil.liquidGlass(g, masks.toArray(OperationRenderState[]::new));
        }
        manager.render(ctx);

        // Determine hover when not dragging or over dock/popover/param panel
        boolean overChrome = dockRect.contains(mouseX, mouseY)
                || popoverRect.contains(mouseX, mouseY)
                || paramRect.contains(mouseX, mouseY);
        hoveredNode = (!overChrome && draggingNode == null) ? manager.hitTest(mouseX, mouseY, true) : null;

        // Draw layout container chrome
        allLayouts.clear();
        layoutBadges.clear();
        manager.collectLayouts(allLayouts);
        for (HudLayout layout : allLayouts) {
            if (!layout.isEnabled() || layout.bounds().isEmpty()) continue;
            Rect sr = layout.screenBoundsOf(layout);
            float pad = 2f;

            // Corner badge for layout type (clickable & draggable handle)
            String tag = layout.type().label();
            float tw = FontRegistry.GEIST_BOLD.width(tag, 3.2f);
            float bw = tw + 8f;
            float bh = 10f;
            float bx = sr.x() - pad;
            float by = sr.y() - pad - bh - 2f;
            if (by < 2f) by = sr.y() + 2f;
            Rect badgeRect = new Rect(bx, by, bw, bh);
            layoutBadges.add(new LayoutBadge(layout, badgeRect));
            boolean badgeHovered = !overChrome && badgeRect.contains(mouseX, mouseY);

            boolean isSelected = layout == selectedNode;
            boolean isDrop = layout == dropLayout;
            boolean isHovered = layout == hoveredNode || badgeHovered;
            int outline = isDrop || isSelected
                    ? MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(alpha * (isDrop ? 0.95f : 0.85f)))
                    : isHovered
                        ? MathUtil.reAlpha(0x88FFFFFF, Math.round(0x88 * progress))
                        : MathUtil.reAlpha(0x3AFFFFFF, Math.round(0x3A * progress));
            RenderUtil.drawRoundedOutline(g, sr.x() - pad, sr.y() - pad, sr.right() + pad, sr.bottom() + pad,
                    GlassStyle.CARD, isDrop ? 1.4f : (isSelected ? 1.1f : 0.75f), outline);

            int badgeBg = isDrop || isSelected ? 0xD85C42A8 : (badgeHovered ? 0xD02A2E42 : 0xB8141620);
            RenderUtil.drawRoundedRect(g, bx, by, bx + bw, by + bh, 3.5f,
                    MathUtil.reAlpha(badgeBg, Math.round((badgeBg >>> 24) * progress)));
            FontRegistry.GEIST_BOLD.drawString(g, tag, 3.2f, bx + 4f,
                    by + (bh - FontRegistry.GEIST_BOLD.height(tag, 3.2f)) * 0.5f,
                    MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
        }

        // Draw hovered/selected outlines on draggable components
        if (hoveredNode != null && !hoveredNode.isContainer()) {
            Rect hr = hoveredNode.parent() != null ? hoveredNode.parent().screenBoundsOf(hoveredNode) : hoveredNode.bounds();
            RenderUtil.drawRoundedOutline(g, hr.x() - 1.5f, hr.y() - 1.5f, hr.right() + 1.5f, hr.bottom() + 1.5f,
                    GlassStyle.CARD, 0.9f, MathUtil.reAlpha(0x80FFFFFF, Math.round(0x80 * progress)));
        }
        if (selectedNode != null && !selectedNode.isContainer() && selectedNode.isEnabled()) {
            Rect sr = selectedNode.parent() != null ? selectedNode.parent().screenBoundsOf(selectedNode) : selectedNode.bounds();
            if (!sr.isEmpty()) {
                RenderUtil.drawRoundedOutline(g, sr.x() - 2f, sr.y() - 2f, sr.right() + 2f, sr.bottom() + 2f,
                        GlassStyle.CARD, 1.25f, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
            }
        }

        // Draw magnetic snap guides and drag ghost
        if (draggingNode != null && didDragMove) {
            updateDragState(mouseX, mouseY);
            if (guideX >= 0f) {
                g.fill(Math.round(guideX), 0, Math.round(guideX) + 1, height, 0x889F85F7);
            }
            if (guideY >= 0f) {
                g.fill(0, Math.round(guideY), width, Math.round(guideY) + 1, 0x889F85F7);
            }
            if (dropLayout != null && dropIndex >= 0) {
                Rect ind = dropLayout.toScreenRect(dropLayout.insertionIndicator(dropIndex));
                if (!ind.isEmpty()) {
                    RenderUtil.drawRoundedRect(g, ind.x(), ind.y(), ind.right(), ind.bottom(), 1f, Colors.CLICK_ACTIVE);
                }
            }
            // Translucent drag preview ghost
            RenderUtil.drawRoundedRect(g, dragScreenX, dragScreenY, dragScreenX + dragW, dragScreenY + dragH,
                    GlassStyle.CARD, 0x36141624);
            RenderUtil.drawRoundedOutline(g, dragScreenX, dragScreenY, dragScreenX + dragW, dragScreenY + dragH,
                    GlassStyle.CARD, 1.2f, Colors.CLICK_ACTIVE);
            String label = draggingNode.displayName();
            float lw = FontRegistry.GEIST_BOLD.width(label, 4.4f);
            float lh = FontRegistry.GEIST_BOLD.height(label, 4.4f);
            FontRegistry.GEIST_BOLD.drawString(g, label, 4.4f,
                    dragScreenX + (dragW - lw) * 0.5f, dragScreenY + (dragH - lh) * 0.5f, Colors.PRIMARY, true);
        }

        // Floating Liquid Glass Dock (auto-flips to top if dragging near bottom)
        boolean flipTop = draggingNode != null && didDragMove && mouseY > height - 76;
        if (draggingNode == null) flipTop = false;
        dockAtTop = flipTop;
        float targetDockY = dockAtTop ? 10f : height - DOCK_H - 12f;
        float resolvedDockY;
        if (!dockInitialized) {
            dockInitialized = true;
            resolvedDockY = targetDockY;
            dockYSpring.approach(targetDockY);
        } else {
            resolvedDockY = dockYSpring.approach(targetDockY);
        }
        drawDock(g, mouseX, mouseY, resolvedDockY, progress, alpha);
        drawPopover(g, mouseX, mouseY, progress, alpha);
        drawParamPanel(g, mouseX, mouseY, progress, alpha);
    }

    private void updateDragState(double mouseX, double mouseY) {
        guideX = -1f;
        guideY = -1f;
        dragScreenX = (float) mouseX - grabOffsetX;
        dragScreenY = (float) mouseY - grabOffsetY;

        dropLayout = manager.findDropTarget(draggingNode, mouseX, mouseY);
        if (dropLayout != null) {
            double[] local = dropLayout.toLocalPoint(mouseX, mouseY);
            dropIndex = dropLayout.insertionIndex(local[0], local[1]);
            return;
        }
        dropIndex = -1;

        // Magnetic snapping to Screen center and edges
        float cx = dragScreenX + dragW * 0.5f;
        float cy = dragScreenY + dragH * 0.5f;
        if (Math.abs(cx - width * 0.5f) <= SNAP_DIST) {
            dragScreenX = width * 0.5f - dragW * 0.5f;
            guideX = width * 0.5f;
        } else if (Math.abs(dragScreenX - EDGE_SNAP) <= SNAP_DIST) {
            dragScreenX = EDGE_SNAP;
            guideX = EDGE_SNAP;
        } else if (Math.abs(dragScreenX + dragW - (width - EDGE_SNAP)) <= SNAP_DIST) {
            dragScreenX = width - EDGE_SNAP - dragW;
            guideX = width - EDGE_SNAP;
        }

        if (Math.abs(cy - height * 0.5f) <= SNAP_DIST) {
            dragScreenY = height * 0.5f - dragH * 0.5f;
            guideY = height * 0.5f;
        } else if (Math.abs(dragScreenY - EDGE_SNAP) <= SNAP_DIST) {
            dragScreenY = EDGE_SNAP;
            guideY = EDGE_SNAP;
        } else if (Math.abs(dragScreenY + dragH - (height - EDGE_SNAP)) <= SNAP_DIST) {
            dragScreenY = height - EDGE_SNAP - dragH;
            guideY = height - EDGE_SNAP;
        }

        dragScreenX = Math.clamp(dragScreenX, 0f, Math.max(0f, width - dragW));
        dragScreenY = Math.clamp(dragScreenY, 0f, Math.max(0f, height - dragH));
    }

    private void drawDock(GuiGraphicsExtractor g, double mouseX, double mouseY, float dockY, float progress, int alpha) {
        dockButtons.clear();
        List<DockButton> spec = new ArrayList<>();

        addSpec(spec, "widgets", LanguageManager.get("hud.editor.widgets"), false, false,
                () -> popover = popover == PopoverMode.WIDGETS ? PopoverMode.NONE : PopoverMode.WIDGETS);
        addSpec(spec, "add_layout", LanguageManager.get("hud.editor.add_layout"), false, false,
                () -> popover = popover == PopoverMode.ADD_LAYOUT ? PopoverMode.NONE : PopoverMode.ADD_LAYOUT);

        if (selectedNode instanceof HudLayout sel && !sel.isScreen()) {
            addSpec(spec, "type", sel.type().label(), false, false, () -> {
                HudLayout replaced = manager.changeLayoutType(sel, sel.type().nextEditable());
                selectedNode = replaced;
                manager.save();
            });
            boolean verticalCross = sel.type() == HudLayout.LayoutType.LINEAR_HORIZONTAL;
            String startLabel = LanguageManager.get(verticalCross ? "hud.align.top" : "hud.align.left");
            String centerLabel = LanguageManager.get("hud.align.center");
            String endLabel = LanguageManager.get(verticalCross ? "hud.align.bottom" : "hud.align.right");
            addSpec(spec, "align_start", startLabel, false, sel.align() == HudLayout.CrossAlign.START, false, () -> {
                sel.setAlign(HudLayout.CrossAlign.START);
                manager.save();
            });
            addSpec(spec, "align_center", centerLabel, false, sel.align() == HudLayout.CrossAlign.CENTER, false, () -> {
                sel.setAlign(HudLayout.CrossAlign.CENTER);
                manager.save();
            });
            addSpec(spec, "align_end", endLabel, false, sel.align() == HudLayout.CrossAlign.END, false, () -> {
                sel.setAlign(HudLayout.CrossAlign.END);
                manager.save();
            });
            addSpec(spec, "gap_dec", "-", false, false, () -> {
                sel.setSpacing(sel.spacing() - 2f);
                manager.save();
            });
            addSpec(spec, "gap_val", Math.round(sel.spacing()) + "px", false, false, () -> {
            });
            addSpec(spec, "gap_inc", "+", false, false, () -> {
                sel.setSpacing(sel.spacing() + 2f);
                manager.save();
            });
            if (sel instanceof GridLayout grid) {
                addSpec(spec, "cols", grid.columns() + "×", false, false, () -> {
                    grid.setColumns((grid.columns() % 4) + 1);
                    manager.save();
                });
            }
            addSpec(spec, "delete", LanguageManager.get("hud.editor.remove"), false, true, () -> {
                manager.deleteLayout(sel);
                selectedNode = null;
                manager.save();
            });
        } else if (selectedNode instanceof DraggableComponent comp) {
            if (!comp.arguments().isEmpty()) {
                addSpec(spec, "params", LanguageManager.get("hud.editor.params"), false, false, () -> {
                    if (paramTarget == comp) {
                        paramTarget = null;
                    } else {
                        openParamPanel(comp);
                    }
                });
            }
            if (comp.parent() != null && !comp.parent().isScreen()) {
                HudLayout parentLayout = comp.parent();
                addSpec(spec, "select_parent", "↑ " + parentLayout.type().label(), false, false, () -> {
                    paramTarget = null;
                    selectedNode = parentLayout;
                });
                addSpec(spec, "detach", LanguageManager.get("hud.editor.detach"), false, false, () -> {
                    Rect sr = parentLayout.screenBoundsOf(comp);
                    manager.root().addChild(comp);
                    comp.layoutParams().margin(6f, 6f, 6f, 6f);
                    manager.root().updateBiasFromPosition(comp, sr.x(), sr.y());
                    manager.save();
                });
            }
            addSpec(spec, "hide", LanguageManager.get("hud.editor.hide"), false, true, () -> {
                if (paramTarget == comp) paramTarget = null;
                comp.setEnabled(false);
                selectedNode = null;
                manager.save();
            });
        }

        addSpec(spec, "reset", LanguageManager.get("hud.editor.reset"), false, false, () -> {
            manager.resetToDefault();
            selectedNode = null;
            popover = PopoverMode.NONE;
        });
        addSpec(spec, "done", LanguageManager.get("gui.done"), true, false, this::onClose);

        float totalW = DOCK_PAD_X * 2f;
        for (int i = 0; i < spec.size(); i++) {
            totalW += spec.get(i).w;
            if (i < spec.size() - 1) totalW += BTN_GAP;
        }
        float dockX = (width - totalW) * 0.5f;
        float btnY = dockY + (DOCK_H - BTN_H) * 0.5f;
        dockRect = new Rect(dockX, dockY, totalW, DOCK_H);

        BlurUtil.liquidGlassPanel(g, RenderUtil.glassMask(g, dockX, dockY, dockX + totalW, dockY + DOCK_H, 15f, alpha));
        RenderUtil.glass(g, dockX, dockY, dockX + totalW, dockY + DOCK_H, 15f,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        float cursorX = dockX + DOCK_PAD_X;
        for (DockButton s : spec) {
            DockButton placed = new DockButton(s.id, s.label, cursorX, btnY, s.w, s.h, s.accent, s.active, s.danger, s.action);
            dockButtons.add(placed);
            boolean hovered = placed.contains(mouseX, mouseY);
            boolean activePopover = (popover == PopoverMode.WIDGETS && "widgets".equals(s.id))
                    || (popover == PopoverMode.ADD_LAYOUT && "add_layout".equals(s.id));

            int bg = s.accent
                    ? (hovered ? 0xD88267E0 : 0xB87452CC)
                    : (activePopover || s.active)
                        ? 0x905C42A8
                        : s.danger && hovered
                            ? 0x80D94E62
                            : hovered
                                ? 0x622C3042
                                : 0x3A1A1D2A;
            RenderUtil.drawRoundedRect(g, cursorX, btnY, cursorX + s.w, btnY + s.h, 10f,
                    MathUtil.reAlpha(bg, Math.round((bg >>> 24) * progress)));
            int textCol = s.danger && !hovered ? 0xFFFF9CA8 : Colors.PRIMARY;
            float lw = FontRegistry.GEIST_BOLD.width(s.label, 4.0f);
            float lh = FontRegistry.GEIST_BOLD.height(s.label, 4.0f);
            FontRegistry.GEIST_BOLD.drawString(g, s.label, 4.0f,
                    cursorX + (s.w - lw) * 0.5f, btnY + (s.h - lh) * 0.5f,
                    MathUtil.reAlpha(textCol, alpha), true);
            cursorX += s.w + BTN_GAP;
        }
    }

    private void addSpec(List<DockButton> list, String id, String label, boolean accent, boolean danger, Runnable action) {
        addSpec(list, id, label, accent, false, danger, action);
    }

    private void addSpec(List<DockButton> list, String id, String label, boolean accent, boolean active, boolean danger, Runnable action) {
        float w = Math.max(20f, FontRegistry.GEIST_BOLD.width(label, 4.0f) + 14f);
        list.add(new DockButton(id, label, 0f, 0f, w, BTN_H, accent, active, danger, action));
    }

    private void drawPopover(GuiGraphicsExtractor g, double mouseX, double mouseY, float progress, int alpha) {
        if (popover == PopoverMode.NONE) {
            popoverRect = Rect.EMPTY;
            return;
        }
        float popW = 166f;
        float rowH = 22f;
        float pad = 8f;
        int itemCount = popover == PopoverMode.WIDGETS ? manager.components().size() : 4;
        float popH = pad * 2f + itemCount * rowH;
        float popX = Math.clamp(dockRect.x(), 6f, Math.max(6f, width - popW - 6f));
        float popY = dockAtTop ? dockRect.bottom() + 6f : dockRect.y() - popH - 6f;
        popoverRect = new Rect(popX, popY, popW, popH);

        BlurUtil.liquidGlassPanel(g, RenderUtil.glassMask(g, popX, popY, popX + popW, popY + popH, GlassStyle.CARD, alpha));
        RenderUtil.glass(g, popX, popY, popX + popW, popY + popH, GlassStyle.CARD,
                MathUtil.reAlpha(Colors.POPOVER, Math.round((Colors.POPOVER >>> 24) * progress)));

        float ry = popY + pad;
        if (popover == PopoverMode.WIDGETS) {
            for (DraggableComponent comp : manager.components()) {
                boolean hovered = MathUtil.isHovered(popX + 5f, ry, popX + popW - 5f, ry + rowH, mouseX, mouseY);
                if (hovered) {
                    RenderUtil.drawRoundedRect(g, popX + 5f, ry, popX + popW - 5f, ry + rowH, GlassStyle.SMALL,
                            MathUtil.reAlpha(Colors.ROW_HOVER, Math.round((Colors.ROW_HOVER >>> 24) * progress)));
                }
                String name = comp.displayName();
                float nh = FontRegistry.GEIST.height(name, 4.4f);
                FontRegistry.GEIST.drawString(g, name, 4.4f, popX + 12f, ry + (rowH - nh) * 0.5f,
                        MathUtil.reAlpha(comp.isEnabled() ? Colors.PRIMARY : Colors.SECONDARY, alpha), true);

                // Micro-switch
                Spring sw = switchSprings.computeIfAbsent(comp.id(), _ -> new Spring(comp.isEnabled() ? 1f : 0f));
                float t = Math.clamp(sw.approach(comp.isEnabled() ? 1f : 0f), 0f, 1f);
                float sx = popX + popW - 32f;
                float sy = ry + (rowH - 11f) * 0.5f;
                int trackCol = MathUtil.interpolate(new Color(Colors.CONTROL_OFF, true),
                        new Color(Colors.CLICK_ACTIVE, true), t).getRGB();
                RenderUtil.drawRoundedRect(g, sx, sy, sx + 20f, sy + 11f, 5.5f,
                        MathUtil.reAlpha(trackCol, alpha));
                float knobX = sx + 2f + 9f * t;
                RenderUtil.drawRoundedRect(g, knobX, sy + 2f, knobX + 7f, sy + 9f, 3.5f,
                        MathUtil.reAlpha(Colors.PRIMARY, alpha));
                ry += rowH;
            }
        } else {
            HudLayout.LayoutType[] types = {
                    HudLayout.LayoutType.LINEAR_VERTICAL,
                    HudLayout.LayoutType.LINEAR_HORIZONTAL,
                    HudLayout.LayoutType.FLOW,
                    HudLayout.LayoutType.GRID
            };
            for (HudLayout.LayoutType type : types) {
                boolean hovered = MathUtil.isHovered(popX + 5f, ry, popX + popW - 5f, ry + rowH, mouseX, mouseY);
                if (hovered) {
                    RenderUtil.drawRoundedRect(g, popX + 5f, ry, popX + popW - 5f, ry + rowH, GlassStyle.SMALL,
                            MathUtil.reAlpha(Colors.ROW_HOVER, Math.round((Colors.ROW_HOVER >>> 24) * progress)));
                }
                String label = type.label();
                float lh = FontRegistry.GEIST_BOLD.height(label, 4.3f);
                FontRegistry.GEIST_BOLD.drawString(g, label, 4.3f, popX + 12f, ry + (rowH - lh) * 0.5f,
                        MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
                ry += rowH;
            }
        }
    }

    private void openParamPanel(DraggableComponent comp) {
        paramTarget = comp;
        selectedNode = comp;
        draggingNode = null;
        didDragMove = false;
        popover = PopoverMode.NONE;
        activeParamSlider = null;
        paramReveal = new Spring(0);
    }

    private void drawParamPanel(GuiGraphicsExtractor g, double mouseX, double mouseY, float screenProgress, int screenAlpha) {
        paramRows.clear();
        if (paramTarget == null || !paramTarget.isEnabled()) {
            paramTarget = null;
            paramRect = Rect.EMPTY;
            paramCloseRect = Rect.EMPTY;
            return;
        }
        float reveal = Math.clamp(paramReveal.approach(1f), 0f, 1f);
        float eff = screenProgress * reveal;
        int alpha = Math.round(255 * eff);
        if (alpha <= 1) {
            paramRect = Rect.EMPTY;
            return;
        }

        List<Argument<?>> visibleArgs = new ArrayList<>();
        for (Argument<?> arg : paramTarget.arguments()) {
            if (arg.isDisplayable()) visibleArgs.add(arg);
        }

        float bodyH = 0f;
        if (visibleArgs.isEmpty()) {
            bodyH = 28f;
        } else {
            for (Argument<?> arg : visibleArgs) {
                bodyH += switch (arg) {
                    case Slider _ -> 30f;
                    case SelectionList _ -> 24f;
                    default -> 22f;
                };
            }
        }
        float padBottom = 8f;
        float panelH = PARAM_HEADER_H + 6f + bodyH + padBottom;
        Rect anchor = paramTarget.parent() != null ? paramTarget.parent().screenBoundsOf(paramTarget) : paramTarget.bounds();
        float panelX = anchor.right() + 8f;
        if (panelX + PARAM_W > width - 8f) {
            panelX = anchor.x() - PARAM_W - 8f;
        }
        panelX = Math.clamp(panelX, 8f, Math.max(8f, width - PARAM_W - 8f));
        float panelY = Math.clamp(anchor.y(), 8f, Math.max(8f, height - panelH - 48f));
        panelY += (1f - reveal) * 4f;
        paramRect = new Rect(panelX, panelY, PARAM_W, panelH);

        BlurUtil.liquidGlassPanel(g, RenderUtil.glassMask(g, panelX, panelY, panelX + PARAM_W, panelY + panelH, GlassStyle.CARD, alpha));
        RenderUtil.glass(g, panelX, panelY, panelX + PARAM_W, panelY + panelH, GlassStyle.CARD,
                MathUtil.reAlpha(Colors.POPOVER, Math.round((Colors.POPOVER >>> 24) * eff)));

        // Header
        String title = paramTarget.displayName();
        float titleH = FontRegistry.GEIST_BOLD.height(title, 4.8f);
        FontRegistry.GEIST_BOLD.drawString(g, title, 4.8f, panelX + 12f,
                panelY + (PARAM_HEADER_H - titleH) * 0.5f, MathUtil.reAlpha(Colors.PRIMARY, alpha), true);

        float closeSize = 14f;
        float closeX = panelX + PARAM_W - closeSize - 8f;
        float closeY = panelY + (PARAM_HEADER_H - closeSize) * 0.5f;
        paramCloseRect = new Rect(closeX, closeY, closeSize, closeSize);
        boolean closeHover = paramCloseRect.contains(mouseX, mouseY);
        if (closeHover) {
            RenderUtil.drawRoundedRect(g, closeX, closeY, closeX + closeSize, closeY + closeSize, 4f,
                    MathUtil.reAlpha(0x40FFFFFF, Math.round(0x40 * eff)));
        }
        float xW = FontRegistry.GEIST_BOLD.width("×", 5.2f);
        float xH = FontRegistry.GEIST_BOLD.height("×", 5.2f);
        FontRegistry.GEIST_BOLD.drawString(g, "×", 5.2f, closeX + (closeSize - xW) * 0.5f,
                closeY + (closeSize - xH) * 0.5f - 0.5f,
                MathUtil.reAlpha(closeHover ? Colors.PRIMARY : Colors.SECONDARY, alpha), true);

        int divY = Math.round(panelY + PARAM_HEADER_H);
        g.fill(Math.round(panelX + 10f), divY, Math.round(panelX + PARAM_W - 10f), divY + 1,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * eff)));

        float ry = panelY + PARAM_HEADER_H + 6f;
        float rowX = panelX + 10f;
        float rowW = PARAM_W - 20f;

        if (visibleArgs.isEmpty()) {
            String empty = LanguageManager.get("hud.editor.no_params");
            float eh = FontRegistry.GEIST.height(empty, 4.1f);
            FontRegistry.GEIST.drawString(g, empty, 4.1f, rowX, ry + (28f - eh) * 0.5f,
                    MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.75f)), true);
            return;
        }

        for (Argument<?> arg : visibleArgs) {
            String label = LanguageManager.get("module.hud." + arg.identity);
            switch (arg) {
                case CheckBox cb -> {
                    float rh = 22f;
                    boolean hovered = MathUtil.isHovered(rowX - 4f, ry, rowX + rowW + 4f, ry + rh, mouseX, mouseY);
                    if (hovered) {
                        RenderUtil.drawRoundedRect(g, rowX - 4f, ry, rowX + rowW + 4f, ry + rh, GlassStyle.SMALL,
                                MathUtil.reAlpha(Colors.ROW_HOVER, Math.round((Colors.ROW_HOVER >>> 24) * eff * 0.7f)));
                    }
                    float lh = FontRegistry.GEIST.height(label, 4.3f);
                    FontRegistry.GEIST.drawString(g, label, 4.3f, rowX, ry + (rh - lh) * 0.5f,
                            MathUtil.reAlpha(cb.getValue() ? Colors.PRIMARY : Colors.SECONDARY, alpha), true);

                    String key = paramTarget.id() + ":" + cb.identity;
                    Spring sw = paramSwitchSprings.computeIfAbsent(key, _ -> new Spring(cb.getValue() ? 1f : 0f));
                    float t = Math.clamp(sw.approach(cb.getValue() ? 1f : 0f), 0f, 1f);
                    float sx = rowX + rowW - 20f;
                    float sy = ry + (rh - 11f) * 0.5f;
                    int trackCol = MathUtil.interpolate(new Color(Colors.CONTROL_OFF, true),
                            new Color(Colors.CLICK_ACTIVE, true), t).getRGB();
                    RenderUtil.drawRoundedRect(g, sx, sy, sx + 20f, sy + 11f, 5.5f, MathUtil.reAlpha(trackCol, alpha));
                    float knobX = sx + 2f + 9f * t;
                    RenderUtil.drawRoundedRect(g, knobX, sy + 2f, knobX + 7f, sy + 9f, 3.5f, MathUtil.reAlpha(Colors.PRIMARY, alpha));
                    paramRows.add(new ParamRow(cb, rowX - 4f, ry, rowW + 8f, rh, 0f, 0f));
                    ry += rh;
                }
                case Slider sl -> {
                    float rh = 30f;
                    String valStr = PARAM_FORMAT.format(sl.getValue());
                    float vw = FontRegistry.GEIST_BOLD.width(valStr, 4.1f);
                    FontRegistry.GEIST.drawString(g, label, 4.1f, rowX, ry + 3f,
                            MathUtil.reAlpha(Colors.SECONDARY, alpha), true);
                    FontRegistry.GEIST_BOLD.drawString(g, valStr, 4.1f, rowX + rowW - vw, ry + 3f,
                            MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha), true);

                    float trackX = rowX;
                    float trackW = rowW;
                    float trackY = ry + 19f;
                    double span = Math.max(1e-6, sl.getMaximum() - sl.getMinimum());
                    float frac = Math.clamp((float) ((sl.getValue() - sl.getMinimum()) / span), 0f, 1f);
                    RenderUtil.drawRoundedRect(g, trackX, trackY - 1.25f, trackX + trackW, trackY + 1.25f, 1.25f,
                            MathUtil.reAlpha(Colors.CLICK_HEADING, Math.round(alpha * 0.22f)));
                    float thumbX = trackX + trackW * frac;
                    if (frac > 0.01f) {
                        RenderUtil.drawRoundedGradientHorizontal(g, trackX, trackY - 1.25f, thumbX,
                                Math.round(trackY + 1.25f), 1,
                                MathUtil.reAlpha(Colors.MAIN_THEME, alpha), MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
                    }
                    float r = activeParamSlider == sl ? 4.2f : 3.5f;
                    RenderUtil.drawRoundedRect(g, thumbX - r, trackY - r, thumbX + r, trackY + r, r,
                            MathUtil.reAlpha(Colors.PRIMARY, alpha));
                    paramRows.add(new ParamRow(sl, rowX, ry, rowW, rh, trackX, trackW));
                    ry += rh;
                }
                case SelectionList sel -> {
                    float rh = 24f;
                    float lh = FontRegistry.GEIST.height(label, 4.1f);
                    FontRegistry.GEIST.drawString(g, label, 4.1f, rowX, ry + (rh - lh) * 0.5f,
                            MathUtil.reAlpha(Colors.SECONDARY, alpha), true);
                    String modeText = LanguageManager.get("module.hud." + sel.identity + ".entry." + sel.getValue());
                    float mw = FontRegistry.GEIST_BOLD.width(modeText, 3.9f);
                    float pillW = mw + 12f;
                    float pillH = 14f;
                    float px = rowX + rowW - pillW;
                    float py = ry + (rh - pillH) * 0.5f;
                    boolean hovered = MathUtil.isHovered(px, py, px + pillW, py + pillH, mouseX, mouseY);
                    RenderUtil.drawRoundedRect(g, px, py, px + pillW, py + pillH, 5f,
                            MathUtil.reAlpha(hovered ? Colors.CONTROL_HOVER : Colors.CONTROL, Math.round(alpha * 0.85f)));
                    FontRegistry.GEIST_BOLD.drawString(g, modeText, 3.9f, px + 6f,
                            py + (pillH - FontRegistry.GEIST_BOLD.height(modeText, 3.9f)) * 0.5f,
                            MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
                    paramRows.add(new ParamRow(sel, px, py, pillW, pillH, 0f, 0f));
                    ry += rh;
                }
                default -> {
                }
            }
        }
    }

    private static void updateSliderValue(Slider sl, float trackX, float trackW, double mouseX) {
        double frac = Math.clamp((mouseX - trackX) / Math.max(1f, trackW), 0.0, 1.0);
        sl.setValue(sl.getMinimum() + frac * (sl.getMaximum() - sl.getMinimum()));
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        if (!event.isLeftMouse()) return false;

        // 0. Parameter panel clicks
        if (paramTarget != null && !paramRect.isEmpty()) {
            if (paramCloseRect.contains(mx, my)) {
                paramTarget = null;
                activeParamSlider = null;
                return true;
            }
            if (paramRect.contains(mx, my)) {
                for (ParamRow row : paramRows) {
                    if (MathUtil.isHovered(row.x, row.y, row.x + row.w, row.y + row.h, mx, my)) {
                        switch (row.arg) {
                            case CheckBox cb -> {
                                cb.setValue(!cb.getValue());
                                manager.save();
                            }
                            case Slider sl -> {
                                activeParamSlider = sl;
                                activeSliderX = row.trackX;
                                activeSliderW = row.trackW;
                                updateSliderValue(sl, activeSliderX, activeSliderW, mx);
                            }
                            case SelectionList sel -> {
                                var modes = sel.getModes();
                                if (!modes.isEmpty()) {
                                    int idx = modes.indexOf(sel.getValue());
                                    sel.setValue(modes.get((idx + 1) % modes.size()));
                                    manager.save();
                                }
                            }
                            default -> {
                            }
                        }
                        return true;
                    }
                }
                return true;
            }
            paramTarget = null;
            activeParamSlider = null;
        }

        // 1. Popover clicks
        if (popover != PopoverMode.NONE && popoverRect.contains(mx, my)) {
            float ry = popoverRect.y() + 8f;
            float rowH = 22f;
            if (popover == PopoverMode.WIDGETS) {
                for (DraggableComponent comp : manager.components()) {
                    if (my >= ry && my < ry + rowH) {
                        comp.setEnabled(!comp.isEnabled());
                        if (comp.isEnabled() && comp.parent() == null) {
                            manager.root().addChild(comp);
                        }
                        manager.save();
                        return true;
                    }
                    ry += rowH;
                }
            } else {
                HudLayout.LayoutType[] types = {
                        HudLayout.LayoutType.LINEAR_VERTICAL,
                        HudLayout.LayoutType.LINEAR_HORIZONTAL,
                        HudLayout.LayoutType.FLOW,
                        HudLayout.LayoutType.GRID
                };
                for (HudLayout.LayoutType type : types) {
                    if (my >= ry && my < ry + rowH) {
                        HudLayout targetParent = selectedNode instanceof HudLayout sel ? sel : manager.root();
                        selectedNode = manager.createLayout(type, targetParent);
                        popover = PopoverMode.NONE;
                        manager.save();
                        return true;
                    }
                    ry += rowH;
                }
            }
            return true;
        }

        // 2. Dock button clicks
        if (dockRect.contains(mx, my)) {
            for (DockButton btn : dockButtons) {
                if (btn.contains(mx, my)) {
                    btn.action.run();
                    return true;
                }
            }
            return true;
        }

        popover = PopoverMode.NONE;

        // 2.5. Layout corner badge clicks (select & drag the enclosing layout directly)
        for (int i = layoutBadges.size() - 1; i >= 0; i--) {
            LayoutBadge badge = layoutBadges.get(i);
            if (badge.rect.contains(mx, my)) {
                HudLayout layout = badge.layout;
                paramTarget = null;
                lastClickedComp = null;
                lastClickMs = 0L;
                selectedNode = layout;
                Rect sr = layout.screenBoundsOf(layout);
                draggingNode = layout;
                grabOffsetX = (float) mx - sr.x();
                grabOffsetY = (float) my - sr.y();
                dragScreenX = sr.x();
                dragScreenY = sr.y();
                dragW = Math.max(12f, sr.width());
                dragH = Math.max(12f, sr.height());
                didDragMove = false;
                dropLayout = null;
                dropIndex = -1;
                return true;
            }
        }

        // 3. Node selection / double-click param panel / drag start
        HudNode hit = manager.hitTest(mx, my, true);
        if (hit instanceof DraggableComponent comp) {
            long now = Util.getMillis();
            if (doubleClick || (comp == lastClickedComp && (now - lastClickMs) <= DOUBLE_CLICK_MS)) {
                lastClickedComp = null;
                lastClickMs = 0L;
                openParamPanel(comp);
                return true;
            }
            lastClickedComp = comp;
            lastClickMs = now;
        } else {
            lastClickedComp = null;
            lastClickMs = 0L;
        }
        selectedNode = hit;
        if (hit != null) {
            Rect sr = hit.parent() != null ? hit.parent().screenBoundsOf(hit) : hit.bounds();
            draggingNode = hit;
            grabOffsetX = (float) mx - sr.x();
            grabOffsetY = (float) my - sr.y();
            dragScreenX = sr.x();
            dragScreenY = sr.y();
            dragW = Math.max(12f, sr.width());
            dragH = Math.max(12f, sr.height());
            didDragMove = false;
            dropLayout = null;
            dropIndex = -1;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dragX, double dragY) {
        if (activeParamSlider != null) {
            updateSliderValue(activeParamSlider, activeSliderX, activeSliderW, event.x());
            return true;
        }
        if (draggingNode != null) {
            didDragMove = true;
            updateDragState(event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NotNull MouseButtonEvent event) {
        if (activeParamSlider != null) {
            activeParamSlider = null;
            manager.save();
            return true;
        }
        if (draggingNode != null) {
            if (didDragMove) {
                if (dropLayout != null && dropIndex >= 0) {
                    manager.reparent(draggingNode, dropLayout, dropIndex);
                } else {
                    manager.reparent(draggingNode, manager.root(), manager.root().children().size());
                    draggingNode.layoutParams().margin(6f, 6f, 6f, 6f);
                    manager.root().updateBiasFromPosition(draggingNode, dragScreenX, dragScreenY);
                }
                manager.save();
            }
            draggingNode = null;
            didDragMove = false;
            dropLayout = null;
            dropIndex = -1;
            guideX = -1f;
            guideY = -1f;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isEscape()) {
            if (paramTarget != null) {
                paramTarget = null;
                activeParamSlider = null;
                return true;
            }
            if (popover != PopoverMode.NONE) {
                popover = PopoverMode.NONE;
                return true;
            }
            onClose();
            return true;
        }
        if (selectedNode != null && (event.key() == InputConstants.KEY_DELETE || event.key() == InputConstants.KEY_BACKSPACE)) {
            if (selectedNode instanceof HudLayout layout && !layout.isScreen()) {
                manager.deleteLayout(layout);
                selectedNode = null;
                manager.save();
                return true;
            } else if (selectedNode instanceof DraggableComponent comp) {
                comp.setEnabled(false);
                selectedNode = null;
                manager.save();
                return true;
            }
        }
        if (selectedNode != null) {
            float step = event.hasShiftDown() ? 0.04f : 0.01f;
            if (selectedNode.parent() == manager.root()) {
                LayoutParams p = selectedNode.layoutParams();
                if (event.isLeft()) {
                    p.setBiasX(p.biasX() - step);
                    manager.save();
                    return true;
                }
                if (event.isRight()) {
                    p.setBiasX(p.biasX() + step);
                    manager.save();
                    return true;
                }
                if (event.isUp()) {
                    p.setBiasY(p.biasY() - step);
                    manager.save();
                    return true;
                }
                if (event.isDown()) {
                    p.setBiasY(p.biasY() + step);
                    manager.save();
                    return true;
                }
            } else if (selectedNode.parent() != null) {
                HudLayout p = selectedNode.parent();
                int idx = p.children().indexOf(selectedNode);
                if (idx >= 0 && (event.isLeft() || event.isUp()) && idx > 0) {
                    p.addChild(idx - 1, selectedNode);
                    manager.save();
                    return true;
                }
                if (idx >= 0 && (event.isRight() || event.isDown()) && idx < p.children().size() - 1) {
                    p.addChild(idx + 2, selectedNode);
                    manager.save();
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }
}
