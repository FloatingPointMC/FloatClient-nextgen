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
import io.github.floatingpointmc.client.nextgen.util.container.Easing;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;

public final class ModuleList {
    private static final int TOP = 6, EDGE = 4, PAD = 8;
    private static final float GAP = 4.5f;
    private static final float RAIL_RESERVE = 2f;
    private static final float SIZE = 4.8f;
    private static final float SUFFIX_SIZE = 4.4f;
    private static final float END_INSET = 2f;
    private static final float MIN_PAD_Y = 3f, PAD_Y = 3.2f;
    private static final float MIN_CUSHION = 1f;
    private static final int DURATION_MS = 300;
    private static final Color TITLE_BASE = new Color(Colors.PRIMARY, true);
    private static final Color TITLE_TINT = new Color(Colors.EXTREME_LIGHT_THEME, true);
    private static final Color RAIL_TOP = new Color(Colors.CLICK_ACTIVE, true);
    private static final Color RAIL_BOTTOM = new Color(Colors.MAIN_THEME, true);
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
            if (!entry.visible && entry.progress == 0) {
                active.remove(i);
                changed = true;
            }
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

    private static float ease(float t) {
        return Easing.bezierProgress(Math.clamp(t, 0f, 1f), 0.16f, 0.64f, 0.25f, 1f);
    }

    private void layout(int available, int sidebarHeight) {
        rows = null;
        if (active.isEmpty() || available <= 0) return;

        // The outer curves need their own space, outside the text rows.
        float textMinimum = 2 * END_INSET, bgMinimum = 2 * END_INSET;
        float textCount = 0, bgCount = 0;
        float lineHeight = 12;
        for (Entry entry : active) {
            if (!entry.stacked && !entry.title.multiline()) {
                lineHeight = Math.max(lineHeight, entry.textHeight);
            }
        }

        int firstEnter = -1, firstExit = -1;
        for (int i = 0; i < active.size(); i++) {
            Entry entry = active.get(i);
            float p = entry.progress;
            if (entry.visible) {
                // Enter: slice normalized time first, then apply cubic-bezier to every track.
                entry.expand = ease(p / 0.72f);
                entry.bgExpand = ease((p - 0.16f) / 0.84f);
                entry.bgStep = ease((p - 0.18f) / 0.82f);
                entry.reveal = ease(p / 0.68f);
                if (firstEnter < 0 && p < 1f) firstEnter = i;
            } else {
                // Exit: exact mirror in normalized time so background retracts first, then text follows.
                float u = 1f - p;
                entry.bgExpand = 1f - ease(u / 0.72f);
                entry.expand = 1f - ease((u - 0.16f) / 0.84f);
                entry.bgStep = 1f - ease((u - 0.18f) / 0.82f);
                entry.reveal = 1f - ease(u / 0.68f);
                if (firstExit < 0 && p > 0f) firstExit = i;
            }
            entry.minHeight = Math.max(lineHeight, entry.textHeight) + 2 * MIN_PAD_Y;
            textMinimum += entry.minHeight * entry.expand;
            bgMinimum += entry.minHeight * entry.bgExpand;
            textCount += entry.expand;
            bgCount += entry.bgExpand;
        }

        float refCount = Math.max(textCount, bgCount);
        float refMinimum = Math.max(textMinimum, bgMinimum);
        if (refCount <= 0) return;

        // Tighten vertical padding before scaling the right column.
        float extra = Math.clamp((available - sidebarHeight - refMinimum) / refCount, 0f, 2 * (PAD_Y - MIN_PAD_Y));
        boolean transitioning = firstEnter >= 0 || firstExit >= 0;

        int n = active.size();
        float[] textCenter = new float[n];
        float[] bgBottom = new float[n];
        float textCursor = END_INSET;
        float bgCursor = END_INSET;
        int lastVisible = -1;
        alpha = 0;

        for (int i = 0; i < n; i++) {
            Entry entry = active.get(i);
            float fullSlot = entry.minHeight + extra;
            float tSlot = fullSlot * entry.expand;
            float bSlot = fullSlot * entry.bgExpand;
            textCenter[i] = textCursor + tSlot / 2f;
            textCursor += tSlot;
            bgCursor += bSlot;
            bgBottom[i] = bgCursor;
            entry.alpha = Math.round(255 * entry.reveal);
            if (entry.alpha > 0) {
                lastVisible = i;
                alpha = Math.max(alpha, entry.alpha);
            }
        }
        // Don't show a blank panel or reserve sidebar space before the first
        // label fits, or after the last one has faded out.
        if (alpha == 0 || lastVisible < 0) return;

        float bgTotal = bgCursor + END_INSET;
        Entry lastEntry = active.get(lastVisible);
        float lastCenter = Math.max(END_INSET + lastEntry.textHeight / 2f, textCenter[lastVisible]);
        float lastTextBottom = lastCenter + lastEntry.textHeight / 2f;
        float deficit = (lastTextBottom + MIN_CUSHION) - bgTotal;

        // Only link the two rigid blocks once bottom cushion d drops to MIN_CUSHION,
        // so d visibly shrinks first and recovers afterward on both enter and exit.
        if (deficit > 0f) {
            if (firstEnter >= 0) {
                for (int j = firstEnter; j < n; j++) bgBottom[j] += deficit;
                bgTotal += deficit;
            } else if (firstExit >= 0) {
                if (lastVisible > firstExit) {
                    for (int j = firstExit + 1; j < n; j++) textCenter[j] -= deficit;
                } else {
                    textCenter[lastVisible] -= deficit;
                }
            } else {
                bgBottom[lastVisible] += deficit;
                bgTotal += deficit;
            }
        }

        for (int i = 0; i < n; i++) {
            Entry entry = active.get(i);
            entry.center = textCenter[i];
            entry.stepY(transitioning);
        }

        scale = Math.min(1f, available / (bgTotal + sidebarHeight));
        height = bgTotal * scale;
        if (height < 1f) return;

        rows = new Shader.Row[n];
        float below = active.getLast().width;
        if (n > 1 && !active.getLast().visible) {
            below = active.get(n - 2).width + (below - active.get(n - 2).width) * active.getLast().bgStep;
        }
        float nextRowBottom = bgTotal;
        for (int i = n - 1; i >= 0; i--) {
            Entry entry = active.get(i);
            below += (entry.width - below) * entry.bgStep;
            entry.rowWidth = below;
            float rowBottom = i == n - 1 ? bgTotal : Math.min(nextRowBottom, Math.min(bgTotal, bgBottom[i]));
            nextRowBottom = rowBottom;
            rows[i] = new Shader.Row(below * scale, rowBottom * scale);
        }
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
            double phase = Util.getMillis() / 900.0;
            float contentHeight = height / scale;
            float spineTop = END_INSET + 2f;
            float spineBottom = contentHeight - END_INSET - 2f;
            if (spineBottom > spineTop + 2f) {
                float shimmer = (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 1600.0));
                int topColor = MathUtil.reAlpha(MathUtil.interpolate(RAIL_BOTTOM, RAIL_TOP, 0.55f + 0.45f * shimmer).getRGB(),
                        Math.round(alpha * 0.90f));
                int bottomColor = MathUtil.reAlpha(MathUtil.interpolate(RAIL_BOTTOM, RAIL_TOP, 0.45f * (1f - shimmer)).getRGB(),
                        Math.round(alpha * 0.85f));
                RenderUtil.drawRoundedGradientRect(graphics, -2f, spineTop, -0.5f, spineBottom, 0.75f, topColor, bottomColor);
            }
            for (int i = 0; i < active.size(); i++) {
                Entry entry = active.get(i);
                if (entry.alpha > 0) entry.draw(graphics, i, phase, contentHeight);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static final class Entry {
        private final Module module;
        private Easing<Float> presence = Easing.done(0f);
        private Spring ySpring;
        private String name, suffix;
        private WrappedText title, value;
        private float width, rowWidth, textHeight, minHeight, center, currentY, progress, expand, bgExpand, bgStep, reveal;
        private int alpha;
        private boolean visible, stacked;

        private Entry(Module module) {
            this.module = module;
        }

        private void retarget(boolean show) {
            float target = show ? 1f : 0f;
            int remaining = Math.max(1, Math.round(DURATION_MS * Math.abs(target - progress)));
            presence = Easing.linear(progress, target, remaining);
        }

        private boolean animate() {
            boolean settlingY = ySpring != null && Math.abs(currentY - center) > 0.05f;
            float prev = progress;
            boolean done = presence.isDone();
            progress = done ? (visible ? 1f : 0f) : Math.clamp(presence.calculate(), 0f, 1f);
            if (!visible && progress == 0f) ySpring = null;
            return !done || progress != prev || settlingY;
        }
        private void stepY(boolean rigid) {
            if (ySpring == null || rigid) {
                // During enter/exit transitions, move the lower block rigidly so row spacing never drifts.
                currentY = center;
                ySpring = new Spring(center);
            } else {
                // Outside enter/exit (e.g. suffix width reordering), glide smoothly with Spring damping.
                currentY = ySpring.approach(center);
                if (Math.abs(currentY - center) < 0.05f) currentY = center;
            }
        }

        private void measure(float limit) {
            stacked = false;
            title = WrappedText.of(FontRegistry.GEIST_BOLD, name, SIZE, limit);
            value = suffix.isEmpty() ? null : WrappedText.of(FontRegistry.GEIST, suffix, SUFFIX_SIZE, limit);
            width = title.width();
            textHeight = title.height();
            if (value != null) {
                float inline = width + GAP + value.width();
                stacked = title.multiline() || value.multiline() || inline > limit;
                width = stacked ? Math.max(width, value.width()) : inline;
                textHeight = stacked ? textHeight + 1 + value.height() : Math.max(textHeight, value.height());
            }
            width += 2 * PAD + RAIL_RESERVE;
        }

        private void draw(GuiGraphicsExtractor graphics, int index, double phase, float contentHeight) {
            float minCenter = END_INSET + textHeight / 2f;
            float maxCenter = Math.max(minCenter, contentHeight - END_INSET - textHeight / 2f);
            float drawCenter = Math.clamp(currentY, minCenter, maxCenter);
            int clipLeft = (int) Math.floor(-Math.max(rowWidth, width) - 2f);
            int clipTop = (int) Math.floor(END_INSET);
            int clipBottom = (int) Math.ceil(contentHeight - END_INSET);
            if (clipLeft >= 0 || clipBottom <= clipTop) return;

            float top = drawCenter - textHeight / 2;
            float slide = (1f - reveal) * 6f;
            float wave = (float) (0.5 + 0.5 * Math.sin(phase - index * 0.45));
            float end = -PAD - RAIL_RESERVE + slide;
            graphics.enableScissor(clipLeft, clipTop, 0, clipBottom);
            try {
                if (value != null) {
                    float y = stacked ? top + title.height() + 1 : drawCenter - value.height() / 2;
                    value.drawRight(graphics, end, y, MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.88f)), true);
                    if (!stacked) end -= value.width() + GAP;
                }
                int titleColor = MathUtil.reAlpha(MathUtil.interpolate(TITLE_BASE, TITLE_TINT, wave * 0.22f).getRGB(), alpha);
                title.drawRight(graphics, end, stacked ? top : drawCenter - title.height() / 2, titleColor, true);
            } finally {
                graphics.disableScissor();
            }
        }

        private boolean update(boolean hideRenderModules) {
            boolean wasVisible = visible;
            visible = module.isEnabled() && !(hideRenderModules && module.getCategory() == Category.RENDER);
            if (visible != wasVisible) retarget(visible);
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
