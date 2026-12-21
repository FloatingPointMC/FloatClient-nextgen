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
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.shader.Shader;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;

public final class ModuleList {
    private static final int TOP = 6, EDGE = 4, ROW = 20, PAD = 8, RADIUS = 5;
    private static final float SIZE = 4.8f;
    private static final DecimalFormat FORMAT = new DecimalFormat("#.####");
    private final ArrayList<RenderEntry> renderModules = new ArrayList<>();
    private float right, height, scale;
    private Shader.Row[] rows;
    private int alpha;

    public void reset() {
        renderModules.clear();
        alpha = 0;
    }

    public void update(boolean hideRenderModules) {
        // The registry is still being built when HUD is constructed.
        if (renderModules.isEmpty()) {
            for (Module module : ModuleRegistry.all()) renderModules.add(new RenderEntry(module));
        }
        for (RenderEntry entry : renderModules) entry.update(hideRenderModules);
        renderModules.sort(Comparator.comparingDouble(entry -> -entry.width));
    }

    // Sample each spring once so the glass mask and the foreground share the same bounds.
    public @Nullable OperationRenderState prepare(GuiGraphicsExtractor graphics) {
        float opacity = 0, y = 0;
        int count = 0;
        for (RenderEntry entry : renderModules) {
            if (!entry.visible && entry.progress == 0) continue;
            float progress = entry.presence.approach(entry.visible ? 1 : 0);
            entry.progress = progress < .001f ? 0 : progress > .999f ? 1 : progress;
            if (entry.progress == 0) continue;
            count++;
            opacity = Math.max(opacity, entry.progress);
            float slot = ROW * entry.progress;
            entry.center = y + slot / 2 - 1;
            y += slot;
        }
        height = Math.max(0, y - 2);
        alpha = height > 0 ? Math.round(opacity * 255) : 0;
        if (alpha == 0) return null;

        right = graphics.guiWidth() - EDGE;
        scale = Math.min(1, (graphics.guiHeight() - 2f * TOP) / height);
        height *= scale;
        rows = new Shader.Row[count];
        float below = 0;
        for (RenderEntry entry : renderModules.reversed()) {
            if (entry.progress == 0) continue;
            // Grow a new step from the width of the row directly below it.
            below += (entry.width - below) * Math.min(1, entry.progress * 2);
            float bottom = (entry.center + ROW * entry.progress / 2) * scale;
            rows[--count] = new Shader.Row(below * scale, Math.clamp(bottom, 0f, height));
        }
        return RenderUtil.steppedGlass(graphics, right, TOP, height, rows, RADIUS * scale, alpha << 24, true);
    }

    public void draw(GuiGraphicsExtractor graphics) {
        if (alpha == 0) return;
        int tint = MathUtil.reAlpha(Colors.HUD, (Colors.HUD >>> 24) * alpha / 255);
        var glass = RenderUtil.steppedGlass(graphics, right, TOP, height, rows, RADIUS * scale, tint, false);
        if (glass != null) glass.submit(graphics);
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(right, TOP).scale(scale);
            for (RenderEntry entry : renderModules) {
                if (entry.progress > 0) entry.draw(graphics);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static final class RenderEntry {
        private final Module module;
        private final Spring presence = new Spring(0);
        private String name, suffix;
        private float width, nameWidth, suffixWidth, progress, center;
        private boolean visible;

        private RenderEntry(Module module) {
            this.module = module;
        }

        private void draw(GuiGraphicsExtractor graphics) {
            int opacity = Math.round(255 * Math.max(0, progress * 2 - 1));
            if (opacity == 0) return;
            float x = PAD - width;
            float y = center - FontRegistry.GEIST_BOLD.height(name, SIZE) / 2;
            FontRegistry.GEIST_BOLD.drawString(graphics, name, SIZE, x, y, MathUtil.reAlpha(Colors.SECONDARY, opacity));
            if (suffixWidth > 0) {
                float modeY = center - FontRegistry.GEIST_BOLD.height(suffix, SIZE) / 2;
                FontRegistry.GEIST_BOLD.drawString(graphics, suffix, SIZE, x + nameWidth + 5, modeY,
                        MathUtil.reAlpha(Colors.PINK, opacity));
            }
        }

        private void update(boolean hideRenderModules) {
            visible = module.isEnabled() && !(hideRenderModules && module.getCategory() == Category.RENDER);
            if (!visible) return;
            name = module.getName();
            nameWidth = FontRegistry.GEIST_BOLD.width(name, SIZE);
            suffix = switch (module.getSuffix()) {
                case SelectionList list -> LanguageManager.get("module.%s.%s.entry.%s".formatted(
                        module.getIdentity(), list.identity, list.getValue()));
                case CheckBox toggle -> toggle.getValue() ? "Enabled" : "Disabled";
                case Slider slider -> FORMAT.format(slider.getValue());
                case RangeSlider range -> FORMAT.format(range.getMinValue()) + "–" + FORMAT.format(range.getMaxValue());
                case null, default -> "";
            };
            suffixWidth = suffix.isEmpty() ? 0 : FontRegistry.GEIST_BOLD.width(suffix, SIZE);
            width = PAD * 2 + nameWidth + (suffixWidth > 0 ? 6 + suffixWidth : 0);
        }
    }
}
