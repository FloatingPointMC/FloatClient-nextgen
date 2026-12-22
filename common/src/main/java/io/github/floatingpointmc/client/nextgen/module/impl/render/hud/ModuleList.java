package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.shader.Shader;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.impl.ShaderRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;

public final class ModuleList {
    private static final int TOP = 6, EDGE = 4, PAD = 7, GAP = 4;
    private static final float SIZE = 4.8f;
    private static final float END_INSET = 2f;
    private static final float MIN_PAD_Y = 1.5f, PAD_Y = 3f;
    private static final float REVEAL = .65f;
    private static final DecimalFormat FORMAT = new DecimalFormat("#.####");
    private final ArrayList<Entry> registry = new ArrayList<>();
    private final ArrayList<Entry> active = new ArrayList<>();
    private boolean dirty;
    private int lastWidth, lastAvailable, lastSidebar;
    private float right, height, scale;
    private Shader.Row[] rows;
    private int alpha;

    public void reset() {
        registry.clear();
        active.clear();
        rows = null;
        dirty = true;
    }

    public void update(boolean hideRenderModules) {
        // The registry is still being built when HUD is constructed.
        if (registry.isEmpty()) {
            for (Module module : ModuleRegistry.all()) registry.add(new Entry(module));
        }
        for (Entry entry : registry) dirty |= entry.update(hideRenderModules);
    }

    public @Nullable ShaderRenderState prepare(GuiGraphicsExtractor graphics, int sidebarHeight) {
        int width = graphics.guiWidth();
        int available = graphics.guiHeight() - TOP - (sidebarHeight > 0 ? Sidebar.BOTTOM_MARGIN + Sidebar.GAP : TOP);
        boolean changed = dirty || width != lastWidth;
        if (changed) {
            // Leave the center of the viewport free, even for long translations.
            float limit = Math.clamp(width * .4f - 2 * PAD, 72f, 200f);
            active.clear();
            for (Entry entry : registry) {
                if (!entry.visible && entry.progress == 0) continue;
                entry.measure(limit);
                active.add(entry);
            }
            active.sort(Comparator.comparingDouble(entry -> -entry.width));
            right = width - EDGE;
            lastWidth = width;
            dirty = false;
        }
        for (int i = active.size() - 1; i >= 0; i--) {
            Entry entry = active.get(i);
            changed |= entry.animate();
            if (!entry.visible && entry.progress == 0) active.remove(i);
        }
        // A settled list reuses its immutable geometry for both passes. Never
        // overwrite rows already submitted to the deferred GUI renderer.
        if (changed || available != lastAvailable || sidebarHeight != lastSidebar) {
            layout(available, sidebarHeight);
            lastAvailable = available;
            lastSidebar = sidebarHeight;
        }
        return rows == null ? null : surface(graphics, true);
    }

    private void layout(int available, int sidebarHeight) {
        rows = null;
        // The outer curves need their own space, outside the text rows.
        float minimum = 2 * END_INSET, count = 0;
        float lineHeight = 12;
        for (Entry entry : active) {
            if (!entry.stacked && !entry.title.multiline()) {
                lineHeight = Math.max(lineHeight, entry.textHeight);
            }
        }
        for (Entry entry : active) {
            // Expand the slot before fading in its label. On reversal the
            // label fades out before the same slot begins to collapse.
            entry.expand = Math.min(1, entry.progress / REVEAL);
            entry.minHeight = Math.max(lineHeight, entry.textHeight) + 2 * MIN_PAD_Y;
            minimum += entry.minHeight * entry.expand;
            count += entry.expand;
        }
        if (count == 0 || available <= 0) return;
        // Tighten the vertical padding before scaling the right column.
        float extra = Math.clamp((available - sidebarHeight - minimum) / count, 0f, 2 * (PAD_Y - MIN_PAD_Y));
        float total = minimum + count * extra;
        scale = Math.min(1, available / (total + sidebarHeight));
        height = total * scale;
        if (height < 1) return;
        alpha = 0;

        rows = new Shader.Row[active.size()];
        float below = active.getLast().width, bottom = total - END_INSET;
        for (int i = active.size() - 1; i >= 0; i--) {
            Entry entry = active.get(i);
            float slot = (entry.minHeight + extra) * entry.expand;
            // New steps grow from the next narrower step before text appears.
            below += (entry.width - below) * Math.min(1, entry.progress * 2);
            rows[i] = new Shader.Row(below * scale, i == rows.length - 1 ? height : bottom * scale);
            entry.center = bottom - slot / 2;
            entry.alpha = Math.round(255 * Math.max(0, (entry.progress - REVEAL) / (1 - REVEAL)));
            alpha = Math.max(alpha, entry.alpha);
            bottom -= slot;
        }
        // Don't show a blank panel or reserve sidebar space before the first
        // label fits, or after the last one has faded out.
        if (alpha == 0) rows = null;
    }

    private @Nullable ShaderRenderState surface(GuiGraphicsExtractor graphics, boolean mask) {
        int tint = mask ? alpha << 24 : MathUtil.reAlpha(Colors.HUD, (Colors.HUD >>> 24) * alpha / 255);
        return RenderUtil.steppedGlass(graphics, right, TOP, height, rows, GlassStyle.SMALL * scale, tint, mask);
    }

    public void draw(GuiGraphicsExtractor graphics) {
        if (rows == null) return;
        var glass = surface(graphics, false);
        if (glass == null) return;
        glass.submit(graphics);
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(right, TOP).scale(scale);
            for (Entry entry : active) {
                if (entry.alpha > 0) entry.draw(graphics);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static final class Entry {
        private final Module module;
        private final Spring presence = new Spring(0);
        private String name, suffix;
        private WrappedText title, value;
        private float width, textHeight, minHeight, center, progress, expand;
        private int alpha;
        private boolean visible, stacked;

        private Entry(Module module) {
            this.module = module;
        }

        private boolean animate() {
            if (visible && progress == 1) return false;
            float next = presence.approach(visible ? 1 : 0);
            progress = next < .001f ? 0 : next > .999f ? 1 : next;
            return true;
        }

        private void measure(float limit) {
            stacked = false;
            title = WrappedText.of(FontRegistry.GEIST_BOLD, name, SIZE, limit);
            value = suffix.isEmpty() ? null : WrappedText.of(FontRegistry.GEIST_BOLD, suffix, SIZE, limit);
            width = title.width();
            textHeight = title.height();
            if (value != null) {
                float inline = width + GAP + value.width();
                stacked = title.multiline() || value.multiline() || inline > limit;
                width = stacked ? Math.max(width, value.width()) : inline;
                textHeight = stacked ? textHeight + 1 + value.height() : Math.max(textHeight, value.height());
            }
            width += 2 * PAD;
        }

        private void draw(GuiGraphicsExtractor graphics) {
            float top = center - textHeight / 2;
            float end = -PAD;
            if (value != null) {
                float y = stacked ? top + title.height() + 1 : center - value.height() / 2;
                value.drawRight(graphics, end, y, MathUtil.reAlpha(Colors.PINK, alpha));
                if (!stacked) end -= value.width() + GAP;
            }
            title.drawRight(graphics, end, stacked ? top : center - title.height() / 2,
                    MathUtil.reAlpha(Colors.SECONDARY, alpha));
        }

        private boolean update(boolean hideRenderModules) {
            boolean wasVisible = visible;
            visible = module.isEnabled() && !(hideRenderModules && module.getCategory() == Category.RENDER);
            if (!visible) return wasVisible;
            String oldName = name, oldSuffix = suffix;
            name = module.getName();
            suffix = switch (module.getSuffix()) {
                case SelectionList list -> LanguageManager.get("module.%s.%s.entry.%s".formatted(
                        module.getIdentity(), list.identity, list.getValue()));
                case CheckBox toggle -> toggle.getValue() ? "Enabled" : "Disabled";
                case Slider slider -> FORMAT.format(slider.getValue());
                case RangeSlider range -> FORMAT.format(range.getMinValue()) + "–" + FORMAT.format(range.getMaxValue());
                case null, default -> "";
            };
            return !wasVisible || !name.equals(oldName) || !suffix.equals(oldSuffix);
        }
    }
}
