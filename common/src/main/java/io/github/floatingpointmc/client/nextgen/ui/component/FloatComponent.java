package io.github.floatingpointmc.client.nextgen.ui.component;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

public interface FloatComponent {
    void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY);

    void click(float x, float y, double mouseX, double mouseY);
}
