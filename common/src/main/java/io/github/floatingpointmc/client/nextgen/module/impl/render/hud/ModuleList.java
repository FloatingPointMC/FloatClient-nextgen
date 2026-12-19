package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;

public final class ModuleList {
    private static final float FONT_SIZE = 4.8f;
    private static final DecimalFormat formatter = new DecimalFormat("#.####");
    private final ArrayList<RenderEntry> renderModules = new ArrayList<>();

    public void reset() {
        renderModules.clear();
    }

    public void update(boolean hideRenderModules) {
        // The registry is still being built when HUD is constructed.
        if (renderModules.isEmpty()) {
            for (Module module : ModuleRegistry.all()) renderModules.add(new RenderEntry(module));
        }
        for (RenderEntry entry : renderModules) entry.update(hideRenderModules);
        renderModules.sort(Comparator.comparingDouble(entry -> -entry.width));
    }

    public void draw(GuiGraphicsExtractor graphics) {
        int currentY = 5;
        for (RenderEntry entry : renderModules) {
            float progress = entry.opacity.calculate() / 255.0f;
            if (progress <= 0) continue;
            int bgHeight = 18;
            int slideOffset = (int) ((1 - progress) * 15);

            int x2 = graphics.guiWidth() - 4 + slideOffset;
            float x1 = x2 - entry.width;
            int y1 = currentY + 1;
            float y2 = y1 + bgHeight;
            int expectedAlpha = Math.max(10, entry.opacity.calculate());
            int bgAlpha = (int) (191 * progress);

            int bgColor = MathUtil.reAlpha(0x0F0F14, bgAlpha);
            int accentColor = MathUtil.reAlpha(Colors.MAIN_THEME, expectedAlpha);
            int nameColor = MathUtil.reAlpha(Colors.PINK, expectedAlpha);
            int modeColor = MathUtil.reAlpha(0x9696A0, expectedAlpha);
            BlurUtil.bloomKawase(graphics, 3, 1, RenderUtil.roundedRect(graphics, x1, y1, x2, y2, 2, 0xFF000000));
            RenderUtil.drawRoundedRect(graphics, x1, y1, x2, y2, 2, bgColor);
            if (x2 > 2) {
                graphics.enableScissor(x2 - 2, y1, Math.min(graphics.guiWidth(), x2), y1 + bgHeight);
                RenderUtil.drawRoundedRect(graphics, x2 - 4, y1, x2, y2, 2, accentColor);
                graphics.disableScissor();
            }

            float textX = x1 + 8;
            float textY = y1 + (bgHeight - FontRegistry.GEIST_BOLD.height(entry.name, FONT_SIZE)) / 2;
            FontRegistry.GEIST_BOLD.drawString(graphics, entry.name, FONT_SIZE, textX, textY, nameColor);
            if (entry.suffix != null && !entry.suffix.isEmpty()) {
                FontRegistry.GEIST_BOLD.drawString(graphics, entry.suffix, FONT_SIZE, textX + entry.suffixWidth, textY, modeColor);
            }
            currentY += (int) ((bgHeight + 2) * progress);
        }
    }

    @RequiredArgsConstructor
    private static class RenderEntry {
        private final Module module;
        private String name;
        private String suffix;
        private float width;
        private float suffixWidth;
        private boolean enabled = false;
        private FunctionUtil<Integer> opacity = FunctionUtil.done(0);

        private void update(boolean hideRenderModules) {
            boolean visible = module.isEnabled() && !(hideRenderModules && module.getCategory() == Category.RENDER);
            if (enabled != visible) {
                opacity = FunctionUtil.linear(opacity.calculate(), visible ? 255 : 0, 200);
                enabled = visible;
            }
            if (!visible) return;
            name = module.getName();
            float moduleWidth = FontRegistry.GEIST_BOLD.width(name, FONT_SIZE) + 16;
            this.suffix = null;
            Argument<?> suffix = module.getSuffix();
            if (suffix != null) {
                switch (suffix) {
                    case SelectionList selectionList ->
                            this.suffix = LanguageManager.get("module.%s.%s.entry.%s".formatted(module.getIdentity(), selectionList.identity, selectionList.getValue()));
                    case CheckBox checkBox -> this.suffix = checkBox.getValue() ? "Enabled" : "Disabled";
                    case Slider slider -> this.suffix = formatter.format(slider.getValue());
                    case RangeSlider rangeSlider -> this.suffix = formatter.format(rangeSlider.getMinValue()) + "-" + formatter.format(rangeSlider.getMaxValue());
                    default -> {
                    }
                }
                suffixWidth = moduleWidth - 11;
                moduleWidth += FontRegistry.GEIST_BOLD.width(this.suffix, FONT_SIZE) + 6;
            } else suffixWidth = 0;
            width = moduleWidth;
        }
    }
}