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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.I18nReorderableList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.ReorderableList;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.Font;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.container.I18nString;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public class ReorderableListComponent extends ArgumentComponent<ReorderableList<?>> {
    private static final int PAD = 3;
    private static final int ROW_H = 15;
    private static final int ROW_GAP = 2;
    private static final int STRIDE = ROW_H + ROW_GAP;
    private static final int ADD_H = 14;
    private static final float LABEL_SIZE = 3.8f;
    private static final float INDEX_SIZE = 3.4f;
    private static final float COUNT_SIZE = 3.5f;
    private static final float DRAG_THRESHOLD = 2.5f;

    private final IdentityHashMap<ReorderableList.Element<?>, Spring> rowSprings = new IdentityHashMap<>();
    private final IdentityHashMap<ReorderableList.Element<?>, Spring> toggleSprings = new IdentityHashMap<>();
    private WrappedText name;
    private int headerHeight;
    private int listHeight;

    private @Nullable ReorderableList.Element<?> draggingElem;
    private int dragIndex = -1;
    private double pressY;
    private double grabOffsetY;
    private boolean dragActive;
    private float lastValidDragY;

    public ReorderableListComponent(@NotNull Module parent, @NotNull ReorderableList<?> argument) {
        super(parent, argument);
    }

    @Override
    public void measure() {
        name = WrappedText.of(FontRegistry.GEIST, getArgumentName(), SIZE, WIDTH - 20);
        headerHeight = Math.max(10, (int) Math.ceil(name.height())) + 2;
        int count = argument.getValue().size();
        boolean resizable = argument.isResizable();
        if (count == 0) {
            listHeight = PAD * 2 + (resizable ? ADD_H : ROW_H);
        } else {
            listHeight = PAD * 2 + count * ROW_H + (count - 1) * ROW_GAP + (resizable ? ROW_GAP + ADD_H : 0);
        }
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alpha;
        List<? extends ReorderableList.Element<?>> items = argument.getValue();
        int count = items.size();

        int enabledCount = 0;
        for (var item : items) {
            if (item.isEnabled()) enabledCount++;
        }

        // Header: argument name + enabled/total ratio.
        name.draw(graphics, x, y + (headerHeight - 2 - name.height()) / 2f, MathUtil.reAlpha(Colors.CLICK_LABEL, alpha));
        String ratio = enabledCount + "/" + count;
        float ratioW = FontRegistry.GEIST.width(ratio, COUNT_SIZE);
        float ratioH = FontRegistry.GEIST.height(ratio, COUNT_SIZE);
        FontRegistry.GEIST.drawString(graphics, ratio, COUNT_SIZE, x + WIDTH - ratioW,
                y + (headerHeight - 2 - ratioH) / 2f, MathUtil.reAlpha(Colors.CLICK_ICON, alpha), false);

        int listTop = y + headerHeight;
        int innerTop = listTop + PAD;
        int rowLeft = x + PAD;
        int rowRight = x + WIDTH - PAD;
        float rowRadius = GlassStyle.nested(GlassStyle.CONTROL, PAD);

        RenderUtil.drawRoundedRect(graphics, x, listTop, x + WIDTH, listTop + listHeight,
                GlassStyle.CONTROL, MathUtil.reAlpha(0x400A0B12, Math.round(0x40 * alpha / 255f)));
        RenderUtil.drawRoundedOutline(graphics, x, listTop, x + WIDTH, listTop + listHeight,
                GlassStyle.CONTROL, 0.75f, MathUtil.reAlpha(0x22FFFFFF, Math.round(0x22 * alpha / 255f)));

        pruneSprings(items);

        // Update 1:1 drag state and step swaps smoothly one slot at a time.
        if (draggingElem != null) {
            if (dragIndex < 0 || dragIndex >= count || items.get(dragIndex) != draggingElem) {
                dragIndex = indexOfIdentity(items, draggingElem);
                if (dragIndex < 0) {
                    clearDrag();
                }
            }
            if (draggingElem != null && mouseY >= 0) {
                if (!dragActive && Math.abs(mouseY - pressY) >= DRAG_THRESHOLD) {
                    dragActive = true;
                }
                if (dragActive) {
                    float maxOffset = Math.max(0f, (count - 1) * STRIDE);
                    lastValidDragY = Math.clamp((float) (mouseY - grabOffsetY - innerTop), 0f, maxOffset);
                    int target = Math.clamp(Math.round(lastValidDragY / STRIDE), 0, Math.max(0, count - 1));
                    while (dragIndex != target) {
                        int next = dragIndex < target ? dragIndex + 1 : dragIndex - 1;
                        swap(argument, dragIndex, next);
                        dragIndex = next;
                        items = argument.getValue();
                    }
                }
            }
        }

        boolean showSlots = argument instanceof I18nReorderableList;
        boolean resizable = argument.isResizable();

        // Draw non-dragged rows first so the active dragged row floats cleanly above siblings.
        ReorderableList.Element<?> floatingElem = null;
        int floatingIndex = -1;
        for (int i = 0; i < count; i++) {
            ReorderableList.Element<?> elem = items.get(i);
            float targetOffset = i * STRIDE;
            Spring ySpring = rowSprings.computeIfAbsent(elem, _ -> new Spring(targetOffset));
            if (elem == draggingElem && dragActive) {
                floatingElem = elem;
                floatingIndex = i;
                continue;
            }
            float rowTop = innerTop + ySpring.approach(targetOffset);
            boolean hovered = !dragActive && mouseY >= 0
                    && MathUtil.isHovered(rowLeft, rowTop, rowRight, rowTop + ROW_H, mouseX, mouseY);
            drawRow(graphics, elem, i, rowLeft, rowTop, rowRight, rowRadius,
                    hovered, false, showSlots, resizable, mouseX, mouseY, alpha);
        }

        if (floatingElem != null) {
            float floatTop = innerTop + lastValidDragY;
            drawRow(graphics, floatingElem, floatingIndex, rowLeft, floatTop, rowRight, rowRadius,
                    true, true, showSlots, resizable, mouseX, mouseY, alpha);
        }

        if (resizable) {
            float addTop = innerTop + (count == 0 ? 0 : count * STRIDE);
            boolean addHover = !dragActive && mouseY >= 0
                    && MathUtil.isHovered(rowLeft, addTop, rowRight, addTop + ADD_H, mouseX, mouseY);
            int addBg = addHover ? Colors.CONTROL_HOVER : Colors.CONTROL;
            RenderUtil.drawRoundedRect(graphics, rowLeft, addTop, rowRight, addTop + ADD_H,
                    rowRadius, MathUtil.reAlpha(addBg, Math.round(((addBg >>> 24) & 0xFF) * alpha / 255f)));
            RenderUtil.drawRoundedOutline(graphics, rowLeft, addTop, rowRight, addTop + ADD_H,
                    rowRadius, 0.75f, MathUtil.reAlpha(0x1EFFFFFF, Math.round(0x1E * alpha / 255f)));
            String addLabel = "+ Add";
            float lw = FontRegistry.GEIST.width(addLabel, LABEL_SIZE);
            float lh = FontRegistry.GEIST.height(addLabel, LABEL_SIZE);
            FontRegistry.GEIST.drawString(graphics, addLabel, LABEL_SIZE,
                    (rowLeft + rowRight - lw) * 0.5f, addTop + (ADD_H - lh) * 0.5f,
                    MathUtil.reAlpha(addHover ? Colors.CLICK_HEADING : Colors.CLICK_LABEL, alpha), false);
        }
    }

    private void drawRow(GuiGraphicsExtractor graphics, ReorderableList.Element<?> elem, int slotIndex,
                         int rowLeft, float rowTop, int rowRight, float rowRadius,
                         boolean hovered, boolean dragging, boolean showSlots, boolean resizable,
                         int mouseX, int mouseY, int alpha) {
        float rowBottom = rowTop + ROW_H;
        boolean enabled = elem.isEnabled();

        int bgColor = dragging ? Colors.CONTROL_HOVER : (hovered ? Colors.ROW_HOVER : Colors.CONTROL);
        float bgScale = dragging ? 0.96f : (hovered ? 0.85f : (enabled ? 0.52f : 0.28f));
        RenderUtil.drawRoundedRect(graphics, rowLeft, rowTop, rowRight, rowBottom, rowRadius,
                MathUtil.reAlpha(bgColor, Math.round(((bgColor >>> 24) & 0xFF) * bgScale * alpha / 255f)));
        if (dragging) {
            RenderUtil.drawRoundedOutline(graphics, rowLeft, rowTop, rowRight, rowBottom, rowRadius,
                    1f, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        } else if (hovered) {
            RenderUtil.drawRoundedOutline(graphics, rowLeft, rowTop, rowRight, rowBottom, rowRadius,
                    0.75f, MathUtil.reAlpha(0x28FFFFFF, Math.round(0x28 * alpha / 255f)));
        }

        // Minimal 2×3 drag grip dots on the left.
        int gripColor = dragging ? Colors.CLICK_ACTIVE : (hovered ? Colors.CLICK_HEADING : Colors.CLICK_ICON);
        int gripAlpha = Math.round(alpha * (enabled || dragging || hovered ? 0.9f : 0.45f));
        float gx = rowLeft + 3.5f;
        float gyBase = rowTop + (ROW_H - 7f) * 0.5f;
        for (int col = 0; col < 2; col++) {
            float dx = gx + col * 2.5f;
            for (int r = 0; r < 3; r++) {
                float dy = gyBase + r * 2.75f;
                RenderUtil.drawRoundedRect(graphics, dx, dy, dx + 1.15f, dy + 1.15f, 0.5f,
                        MathUtil.reAlpha(gripColor, gripAlpha));
            }
        }

        float textX = gx + 6.5f;
        if (showSlots) {
            String idx = Integer.toString(slotIndex + 1);
            float idxH = FontRegistry.GEIST.height(idx, INDEX_SIZE);
            FontRegistry.GEIST.drawString(graphics, idx, INDEX_SIZE, textX, rowTop + (ROW_H - idxH) * 0.5f,
                    MathUtil.reAlpha(dragging ? Colors.CLICK_ACTIVE : Colors.CLICK_ICON,
                            Math.round(alpha * (enabled || dragging ? 0.95f : 0.5f))), false);
            textX += 7f;
        }

        // Right-side micro-switch (10 × 6).
        float swRight = rowRight - 3f;
        float swLeft = swRight - 10f;
        float swTop = rowTop + (ROW_H - 6f) * 0.5f;
        Spring toggle = toggleSprings.computeIfAbsent(elem, _ -> new Spring(enabled ? 1f : 0f));
        float tPos = Math.clamp(toggle.approach(enabled ? 1f : 0f), 0f, 1f);
        RenderUtil.drawRoundedRect(graphics, swLeft, swTop, swRight, swTop + 6f, 3f,
                MathUtil.reAlpha(enabled ? Colors.LIGHT_THEME : Colors.CONTROL_OFF, alpha));
        float thumbX = swLeft + 1f + tPos * 4f;
        RenderUtil.drawRoundedRect(graphics, thumbX, swTop + 1f, thumbX + 4f, swTop + 5f, 2f,
                MathUtil.reAlpha(Colors.PRIMARY, alpha));

        float labelRight = swLeft - 3f;
        if (resizable && (hovered || dragging)) {
            float rmLeft = rowRight - 24f;
            float rmRight = rowRight - 16f;
            boolean rmHover = !dragging && MathUtil.isHovered(rmLeft, rowTop, rmRight, rowBottom, mouseX, mouseY);
            String xGlyph = "×";
            float xw = FontRegistry.GEIST.width(xGlyph, 4.4f);
            float xh = FontRegistry.GEIST.height(xGlyph, 4.4f);
            FontRegistry.GEIST.drawString(graphics, xGlyph, 4.4f,
                    (rmLeft + rmRight - xw) * 0.5f, rowTop + (ROW_H - xh) * 0.5f,
                    MathUtil.reAlpha(rmHover ? Colors.PRIMARY : Colors.CLICK_ICON, alpha), false);
            labelRight = rmLeft - 1.5f;
        }

        String label = resolveLabel(elem);
        float maxW = Math.max(8f, labelRight - textX);
        String fitted = fitLabel(FontRegistry.GEIST, label, LABEL_SIZE, maxW);
        int textColor = dragging ? Colors.PRIMARY
                : (enabled ? (hovered ? Colors.CLICK_HEADING : Colors.SECONDARY) : Colors.CLICK_ICON);
        int textAlpha = enabled || dragging ? alpha : Math.round(alpha * 0.55f);
        float lh = FontRegistry.GEIST.height(fitted, LABEL_SIZE);
        FontRegistry.GEIST.drawString(graphics, fitted, LABEL_SIZE, textX, rowTop + (ROW_H - lh) * 0.5f,
                MathUtil.reAlpha(textColor, textAlpha), false);
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        int listTop = y + headerHeight;
        int innerTop = listTop + PAD;
        int rowLeft = x + PAD;
        int rowRight = x + WIDTH - PAD;
        List<? extends ReorderableList.Element<?>> items = argument.getValue();
        int count = items.size();

        if (argument.isResizable()) {
            float addTop = innerTop + (count == 0 ? 0 : count * STRIDE);
            if (MathUtil.isHovered(rowLeft, addTop, rowRight, addTop + ADD_H, mouseX, mouseY)) {
                addElement(argument);
                return;
            }
        }

        for (int i = 0; i < count; i++) {
            float rowTop = innerTop + i * STRIDE;
            if (!MathUtil.isHovered(rowLeft, rowTop, rowRight, rowTop + ROW_H, mouseX, mouseY)) continue;

            ReorderableList.Element<?> elem = items.get(i);
            // Toggle switch hit area on the right.
            if (mouseX >= rowRight - 15f) {
                elem.setEnabled(!elem.isEnabled());
                return;
            }
            // Remove button hit area when resizable.
            if (argument.isResizable() && mouseX >= rowRight - 24f && mouseX < rowRight - 16f) {
                removeElement(argument, i);
                return;
            }

            draggingElem = elem;
            dragIndex = i;
            pressY = mouseY;
            grabOffsetY = mouseY - rowTop;
            dragActive = false;
            lastValidDragY = rowTop - innerTop;
            return;
        }
    }

    @Override
    public void onMouseReleased(int mouseButton) {
        if (mouseButton != 1 || draggingElem == null) return;
        if (dragActive) {
            // Seed the spring from the live dragged position so release settles seamlessly.
            rowSprings.put(draggingElem, new Spring(lastValidDragY));
        }
        clearDrag();
    }

    private void clearDrag() {
        draggingElem = null;
        dragIndex = -1;
        dragActive = false;
    }

    @Override
    public int getHeight() {
        return headerHeight + listHeight + 5;
    }

    private String resolveLabel(ReorderableList.Element<?> elem) {
        if (argument instanceof I18nReorderableList i18n && elem.getValue() instanceof Integer idx) {
            if (idx >= 0 && idx < i18n.values.size()) {
                return LanguageManager.get(i18n.get(idx).getValue().val());
            }
        }
        if (elem.getValue() instanceof I18nString i18nString) {
            return LanguageManager.get(i18nString.val());
        }
        String raw = elem.getRaw();
        return (raw != null && !raw.isEmpty()) ? raw : elem.getValue().toString();
    }

    private void pruneSprings(List<? extends ReorderableList.Element<?>> items) {
        if (rowSprings.size() <= items.size() && toggleSprings.size() <= items.size()) return;
        Set<ReorderableList.Element<?>> live = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        live.addAll(items);
        rowSprings.keySet().retainAll(live);
        toggleSprings.keySet().retainAll(live);
    }

    private static int indexOfIdentity(List<? extends ReorderableList.Element<?>> items, ReorderableList.Element<?> target) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) == target) return i;
        }
        return -1;
    }

    private static String fitLabel(Font font, String text, float size, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) return "";
        if (font.width(text, size) <= maxWidth) return text;
        String ellipsis = "...";
        float ellW = font.width(ellipsis, size);
        if (ellW >= maxWidth) return ellipsis;
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end), size) + ellW > maxWidth) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
    }

    private static <T> void swap(ReorderableList<T> arg, int a, int b) {
        List<ReorderableList.Element<T>> list = arg.getValue();
        try {
            ReorderableList.Element<T> tmp = list.get(a);
            list.set(a, list.get(b));
            list.set(b, tmp);
        } catch (UnsupportedOperationException _) {
            List<ReorderableList.Element<T>> copy = new ArrayList<>(list);
            ReorderableList.Element<T> tmp = copy.get(a);
            copy.set(a, copy.get(b));
            copy.set(b, tmp);
            arg.setValue(copy);
        }
    }

    private static <T> void addElement(ReorderableList<T> arg) {
        ReorderableList.Element<T> added = ReorderableList.Element.newElement(arg.getElementClass());
        List<ReorderableList.Element<T>> list = arg.getValue();
        try {
            list.add(added);
        } catch (UnsupportedOperationException _) {
            List<ReorderableList.Element<T>> copy = new ArrayList<>(list);
            copy.add(added);
            arg.setValue(copy);
        }
    }

    private static <T> void removeElement(ReorderableList<T> arg, int index) {
        List<ReorderableList.Element<T>> list = arg.getValue();
        try {
            list.remove(index);
        } catch (UnsupportedOperationException _) {
            List<ReorderableList.Element<T>> copy = new ArrayList<>(list);
            copy.remove(index);
            arg.setValue(copy);
        }
    }
}
