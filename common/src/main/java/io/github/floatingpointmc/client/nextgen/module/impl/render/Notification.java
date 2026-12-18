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

package io.github.floatingpointmc.client.nextgen.module.impl.render;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.ModuleToggleEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.Shader;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;

public class Notification extends Module {
    private static final Shader SIDE = new Shader("rounded_rect_side");
    private static final float RADIUS = 5f;
    private static final int MAX_ACTIVE = 3;
    private static final int SLIDE_MS = 200;
    private static final int EXIT_AT_MS = 1300;
    private static final int HEIGHT = 36;
    private static final int GAP = 2;
    private static final int TEXT_X = 42;
    private static final float TITLE_SIZE = 4.5f;
    private static final float CONTENT_SIZE = 4f;
    private final ArrayList<Toast> visible = new ArrayList<>();

    public Notification() {
        super("notification", Category.RENDER);
        ModuleRegistry.enable(this);
    }

    public enum Type {
        OK("ok", 0x78C878),
        ERROR("error", 0xDC5A5A),
        INFO("info", 0x704ABD),
        WARNING("warning", 0xE6B450);

        private final Identifier icon;
        private final int rgb;

        Type(String icon, int rgb) {
            this.icon = Identifier.fromNamespaceAndPath(FloatClientNextgen.MOD_ID, "notification/" + icon + ".png");
            this.rgb = rgb;
        }
    }

    /** Returns false when notifications are disabled, so callers can provide a fallback. */
    public static boolean add(String title, String content, Type type) {
        if (!(ModuleRegistry.get("notification").orElse(null) instanceof Notification hud) || !hud.isEnabled()) return false;
        mc.execute(() -> {
            if (hud.isEnabled()) hud.enqueue(title, content, type);
        });
        return true;
    }

    private void enqueue(String title, String content, Type type) {
        float textWidth = Math.max(FontRegistry.GEIST_BOLD.width(title, TITLE_SIZE),
                FontRegistry.GEIST.width(content, CONTENT_SIZE));
        int width = Math.max(160, TEXT_X + (int) Math.ceil(textWidth) + 12);
        int capacity = Math.max(1, (mc.getWindow().getGuiScaledHeight() - 24) / (HEIGHT + GAP));
        while (visible.size() >= capacity) visible.removeFirst();
        long now = Util.getMillis();
        visible.addLast(new Toast(title, content, type, width, now, now + EXIT_AT_MS));
        // Only the entry just displaced from the newest three needs an earlier exit.
        int displaced = visible.size() - MAX_ACTIVE - 1;
        if (displaced >= 0) visible.set(displaced, visible.get(displaced).dismiss(now));
    }

    @Override
    protected void onDisable() {
        visible.clear();
    }

    @EventHandler
    public void onModuleToggle(ModuleToggleEvent event) {
        boolean enabled = event.module.isEnabled();
        enqueue(event.module.getName(), LanguageManager.get(enabled ? "notification.enabled" : "notification.disabled"),
                enabled ? Type.OK : Type.ERROR);
    }

    @EventHandler
    public void onRender2D(Render2DEvent event) {
        if (visible.isEmpty()) return;
        long now = Util.getMillis();
        while (!visible.isEmpty() && now - visible.getFirst().exitAt >= SLIDE_MS) {
            visible.removeFirst();
        }

        int bottom = event.graphics.guiHeight() - 24;
        for (Toast toast : visible) {
            float progress = toast.progress(now);
            toast.draw(event.graphics, bottom - HEIGHT, progress);
            bottom -= HEIGHT + GAP;
        }
    }

    private static void drawSide(GuiGraphicsExtractor graphics, int x, int y, int right, int color) {
        ScreenRectangle bounds = new ScreenRectangle(x, y, right - x, HEIGHT).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return;

        // rounded_rect_side expects physical pixels and a packed ARGB color.
        float scale = mc.getWindow().getGuiScale();
        SIDE.draw(graphics, x, y, right, y + HEIGHT, scissor, bounds,
                (right - x) * scale, HEIGHT * scale, color, RADIUS * scale, 1.5f * scale).submit(graphics);
    }

    private record Toast(String title, String content, Type type, int width, long start, long exitAt) {
        Toast dismiss(long now) {
            return now >= exitAt ? this : new Toast(title, content, type, width, start, now);
        }

        float progress(long now) {
            // If dismissed during entry, slide back from the current position.
            long age = Math.min(now, exitAt) - start;
            float entered = age >= SLIDE_MS ? 1 : FunctionUtil.bezierProgress((float) age / SLIDE_MS, 0.26f, 1.42f, 1, 1);
            return entered * (1 - Math.clamp((float) (now - exitAt) / SLIDE_MS, 0f, 1f));
        }

        void draw(GuiGraphicsExtractor graphics, int y, float progress) {
            int right = graphics.guiWidth();
            int x = Math.max(4, right - Math.round(Math.min(width, right - 4) * progress));
            if (x >= right || y < 0) return;

            RenderUtil.drawRoundedRect(graphics, x, y, right + 30, y + HEIGHT, RADIUS, 0xCE0F0F14);
            drawSide(graphics, x, y, right + 21, 0xFF000000 | type.rgb);
            RenderUtil.drawRoundedRect(graphics, x + 8, y + 4, x + 36, y + 32, 5, 0x29000000 | type.rgb);
            RenderUtil.drawImage(graphics, type.icon, x + 14, y + 10, 16, 16);
            FontRegistry.GEIST_BOLD.drawString(graphics, title, TITLE_SIZE, x + TEXT_X, y + 6, 0xFFF5F5FA, true);
            FontRegistry.GEIST.drawString(graphics, content, CONTENT_SIZE, x + TEXT_X, y + 20, 0xFFA5A5AF, true);
        }
    }
}
