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
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.TopLayer;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;

public class SelectionListComponent extends ArgumentComponent<SelectionList> {
    private static final Identifier SELECTED = Identifier.fromNamespaceAndPath("floatclient_nextgen", "clickui/selected.png");
    private static final int ROW = 18, PAD = 3, GAP = 3;
    private final Spring angle = new Spring(-90);
    private final Spring hoverSpring = new Spring(0);
    private final Spring openSpring = new Spring(0);
    private final Options layer = new Options();
    private WrappedText name, value;
    private int triggerOffset, triggerHeight;
    private boolean expanded;

    private static int rowHeight(WrappedText text) {
        return Math.max(ROW, (int) Math.ceil(text.height()) + 8);
    }

    private static int lerpColor(int a, int b, float t) {
        float c = Math.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * c) << 24)
                | (Math.round(ar + (br - ar) * c) << 16)
                | (Math.round(ag + (bg - ag) * c) << 8)
                | Math.round(ab + (bb - ab) * c);
    }

    private record Option(WrappedText text, int top, int height) {}

    private final class Options extends TopLayer {
        private final Spring reveal = new Spring(0);
        private Spring scrollSpring = new Spring(0);
        private Spring focusY;
        private Spring focusH;
        private final ArrayList<Option> options = new ArrayList<>();
        private int contentHeight, viewport, scroll, displayScroll, focus, offset;
        private boolean above;
        private int lastX, lastY;
        private float progress;

        @Override
        public void init(int x, int triggerY) {
            options.clear();
            contentHeight = 0;
            for (String mode : argument.getModes()) {
                var text = WrappedText.of(FontRegistry.GEIST, getValue(mode), SIZE, WIDTH - 26);
                int height = rowHeight(text);
                options.add(new Option(text, contentHeight, height));
                contentHeight += height;
            }
            position(x, triggerY);
            if (!options.isEmpty()) {
                focus = Math.max(0, argument.getModes().indexOf(argument.getValue()));
                Option current = options.get(focus);
                int maxScroll = Math.max(0, contentHeight - viewport);
                scroll = Math.clamp(current.top - Math.max(0, viewport - current.height) / 2, 0, maxScroll);
                displayScroll = scroll;
                scrollSpring = new Spring(scroll);
                focusY = new Spring(current.top);
                focusH = new Spring(current.height);
            }
            expanded = true;
        }

        private void position(int x, int triggerY) {
            int screen = ClickUI.viewportHeight();
            int upper = triggerY - GAP - 4;
            int lower = screen - triggerY - triggerHeight - GAP - 4;
            above = lower < contentHeight + 2 * PAD && upper > lower;
            int available = Math.max(upper, lower) - 2 * PAD;
            // A very long trigger can occupy the whole screen. Let the popup
            // overlap it in that case and keep the options scrollable.
            int limit = screen - 8 - 2 * PAD;
            viewport = Math.min(contentHeight, Math.clamp(available, Math.min(2 * ROW, limit), limit));
            int height = viewport + 2 * PAD;
            int anchor = above ? triggerY - GAP - height : triggerY + triggerHeight + GAP;
            super.init(x, Math.clamp(anchor, 4, screen - height - 4));
            scroll = Math.min(scroll, Math.max(0, contentHeight - viewport));
        }

        private int rowAt(double localY) {
            int low = 0, high = options.size() - 1;
            while (low < high) {
                int middle = (low + high) >>> 1;
                Option row = options.get(middle);
                if (localY < row.top + row.height) high = middle;
                else low = middle + 1;
            }
            return low;
        }

        private int indexAt(double mouseX, double mouseY) {
            double localY = mouseY - y - offset - PAD;
            if (mouseX < x + PAD || mouseX >= x + WIDTH - PAD || localY < 0 || localY >= viewport) return -1;
            return rowAt(localY + displayScroll);
        }

        @Override
        public void draw(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            progress = Math.clamp(reveal.approach(expanded ? 1f : 0f), 0f, 1f);
            int alpha = Math.round(progress * ClickUI.alpha);
            if (alpha <= 1 || options.isEmpty()) return;

            int maxScroll = Math.max(0, contentHeight - viewport);
            displayScroll = Math.clamp(Math.round(scrollSpring.approach(scroll)), 0, maxScroll);
            offset = Math.round((above ? 4f : -4f) * (1f - progress));
            int top = y + offset;
            int panelH = viewport + 2 * PAD;

            BlurUtil.liquidGlassPanel(graphics,
                    RenderUtil.glassMask(graphics, x, top, x + WIDTH, top + panelH, GlassStyle.CONTROL, alpha));
            RenderUtil.glass(graphics, x, top, x + WIDTH, top + panelH, GlassStyle.CONTROL,
                    MathUtil.reAlpha(Colors.PANEL, Math.round(255 * 0.78f)), alpha);

            if (mouseX != lastX || mouseY != lastY) {
                int hover = indexAt(mouseX, mouseY);
                if (hover >= 0) focus = hover;
                lastX = mouseX;
                lastY = mouseY;
            }
            graphics.enableScissor(x + PAD, top + PAD, x + WIDTH - PAD, top + PAD + viewport);
            try {
                drawRows(graphics, top + PAD, alpha);
            } finally {
                graphics.disableScissor();
            }
            if (maxScroll > 0) {
                float track = viewport;
                float thumb = Math.max(10f, track * track / contentHeight);
                float thumbTop = top + PAD + (track - thumb) * displayScroll / maxScroll;
                RenderUtil.drawRoundedRect(graphics, x + WIDTH - 2.5f, thumbTop, x + WIDTH - 1f, thumbTop + thumb,
                        0.75f, MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.45f)));
            }
        }

        private void drawRows(GuiGraphicsExtractor graphics, int startY, int alpha) {
            float itemRadius = GlassStyle.nested(GlassStyle.CONTROL, PAD);
            int safeFocus = Math.clamp(focus, 0, options.size() - 1);
            Option focusedRow = options.get(safeFocus);
            if (focusY == null) focusY = new Spring(focusedRow.top);
            if (focusH == null) focusH = new Spring(focusedRow.height);
            float glideTop = startY + focusY.approach(focusedRow.top) - displayScroll;
            float glideH = focusH.approach(focusedRow.height);
            RenderUtil.drawRoundedRect(graphics, x + PAD, glideTop, x + WIDTH - PAD, glideTop + glideH,
                    itemRadius, MathUtil.reAlpha(Colors.CLICK_HEADING, Math.round(alpha * 0.11f)));

            for (int i = rowAt(displayScroll); i < options.size(); i++) {
                Option row = options.get(i);
                if (row.top >= displayScroll + viewport) break;
                String mode = argument.getModes().get(i);
                int rowY = startY + row.top - displayScroll;
                boolean selected = argument.isCurrent(mode);
                boolean highlighted = i == safeFocus;
                if (selected) {
                    RenderUtil.drawRoundedRect(graphics, x + PAD, rowY, x + WIDTH - PAD, rowY + row.height,
                            itemRadius, MathUtil.reAlpha(Colors.ROW_CURRENT, Math.round(alpha * 0.42f)));
                    float barTop = rowY + 4f;
                    float barBottom = Math.max(barTop + 2f, rowY + row.height - 4f);
                    RenderUtil.drawRoundedRect(graphics, x + PAD + 2f, barTop, x + PAD + 3.5f, barBottom,
                            0.75f, MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
                }
                int textColor = selected ? Colors.PRIMARY : (highlighted ? Colors.CLICK_HEADING : Colors.CLICK_LABEL);
                row.text.draw(graphics, x + (selected ? 10 : 8), rowY + (row.height - row.text.height()) / 2,
                        MathUtil.reAlpha(textColor, alpha));
                if (selected) {
                    RenderUtil.drawImage(graphics, SELECTED, x + WIDTH - 14, rowY + (row.height - 8) / 2, 8, 8,
                            MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
                }
            }
        }

        private void choose(int index) {
            String mode = argument.getModes().get(index);
            if (!argument.isCurrent(mode)) argument.setValue(mode);
            finish();
        }

        @Override
        public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
            if (!expanded) return false;
            int index = indexAt(mouseX, mouseY);
            if (index >= 0 && mouseButton == 1) choose(index);
            else finish();
            return true;
        }

        @Override
        public void scroll(double delta) {
            int maxScroll = Math.max(0, contentHeight - viewport);
            scroll = Math.clamp(scroll - (int) Math.signum(delta) * ROW, 0, maxScroll);
            int hover = indexAt(lastX, lastY);
            focus = hover >= 0 ? hover : Math.clamp(focus, rowAt(scroll), rowAt(Math.max(0, scroll + viewport - 1)));
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!expanded) return false;
            if (event.isEscape()) finish();
            else if (event.isConfirmation()) choose(focus);
            else if (event.isUp() || event.isDown() || event.isCycleFocus()) {
                boolean reverse = event.isUp() || (event.isCycleFocus() && event.hasShiftDown());
                focus = Math.floorMod(focus + (reverse ? -1 : 1), argument.getModes().size());
                Option row = options.get(focus);
                scroll = Math.clamp(scroll, row.top + Math.min(row.height - viewport, 0), row.top);
            }
            return true;
        }

        @Override
        public void finish() {
            expanded = false;
        }

        @Override
        public boolean finished() {
            return !expanded && progress < .005f;
        }
    }

    public SelectionListComponent(@NotNull Module parent, @NonNull SelectionList argument) {
        super(parent, argument);
    }

    @Override
    public void measure() {
        name = WrappedText.of(FontRegistry.GEIST, getArgumentName(), SIZE, WIDTH);
        value = WrappedText.of(FontRegistry.GEIST, getValue(argument.getValue()), SIZE, WIDTH - 21);
        triggerOffset = Math.max(10, (int) Math.ceil(name.height())) + 2;
        triggerHeight = rowHeight(value);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alpha;
        int top = y + triggerOffset;
        if (expanded) layer.position(x, top);

        boolean hover = mouseY >= 0 && MathUtil.isHovered(x, top, x + WIDTH, top + triggerHeight, mouseX, mouseY);
        float hoverVal = Math.clamp(hoverSpring.approach(hover ? 1f : 0f), 0f, 1f);
        float openVal = Math.clamp(openSpring.approach(expanded ? 1f : 0f), 0f, 1f);
        float emphasis = Math.max(hoverVal, openVal);

        int labelColor = lerpColor(Colors.CLICK_LABEL, Colors.CLICK_HEADING, openVal * 0.65f);
        name.draw(graphics, x, y + (triggerOffset - 2 - name.height()) / 2, MathUtil.reAlpha(labelColor, alpha));

        int fill = lerpColor(Colors.CONTROL, Colors.CONTROL_HOVER, emphasis);
        RenderUtil.drawRoundedRect(graphics, x, top, x + WIDTH, top + triggerHeight, GlassStyle.CONTROL,
                MathUtil.reAlpha(fill, Math.round(((fill >>> 24) & 0xFF) * alpha / 255f)));

        int outline = lerpColor(0x22FFFFFF, Colors.CLICK_ACTIVE, openVal);
        RenderUtil.drawRoundedOutline(graphics, x, top, x + WIDTH, top + triggerHeight, GlassStyle.CONTROL,
                0.75f + 0.25f * openVal, MathUtil.reAlpha(outline, Math.round(((outline >>> 24) & 0xFF) * alpha / 255f)));

        int valueColor = lerpColor(Colors.CLICK_HEADING, Colors.PRIMARY, emphasis);
        value.draw(graphics, x + 7, top + (triggerHeight - value.height()) / 2, MathUtil.reAlpha(valueColor, alpha));
        RenderUtil.drawChevron(graphics, x + WIDTH - 8, top + triggerHeight / 2f, angle.approach(expanded ? 90 : -90),
                MathUtil.reAlpha(lerpColor(Colors.CLICK_ICON, Colors.CLICK_ACTIVE, openVal), alpha));
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        int top = y + triggerOffset;
        if (!argument.getModes().isEmpty() && MathUtil.isHovered(x, top, x + WIDTH, top + triggerHeight, mouseX, mouseY)) {
            layer.init(x, top);
            ClickUI.topLayer = layer;
        }
    }

    @Override
    public int getHeight() {
        return triggerOffset + triggerHeight + 5;
    }

    private String getValue(@NotNull String value) {
        return LanguageManager.get("module." + parent.getIdentity() + "." + argument.identity + ".entry." + value);
    }
}
