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
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;

public class Notification extends Module {

    private static final float RADIUS = GlassStyle.CARD;
    private static final int MAX_ACTIVE = 3;
    private static final int EXIT_AT_MS = 1300;
    private static final int HEIGHT = 36;
    private static final int GAP = 4;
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
        visible.addLast(new Toast(title, content, type, width, now + EXIT_AT_MS));
        // Only the entry just displaced from the newest three needs an earlier exit.
        int displaced = visible.size() - MAX_ACTIVE - 1;
        if (displaced >= 0) visible.get(displaced).dismiss(now);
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
        for (int i = visible.size() - 1; i >= 0; i--) {
            Toast toast = visible.get(i);
            toast.stepPresence(now);
            if (toast.isFinished(now)) visible.remove(i);
        }
        if (visible.isEmpty()) return;

        int right = event.graphics.guiWidth();
        int bottom = event.graphics.guiHeight() - 24;
        OperationRenderState[] masks = new OperationRenderState[visible.size()];
        int idx = 0;
        for (Toast toast : visible) {
            toast.layout(right, bottom - HEIGHT);
            masks[idx++] = toast.mask(event.graphics);
            bottom -= HEIGHT + GAP;
        }
        BlurUtil.blurKawase(event.graphics, 1, 2, masks);
        for (Toast toast : visible) {
            toast.draw(event.graphics);
        }
    }

    private static final class Toast {
        private final String title;
        private final String content;
        private final Type type;
        private final int width;
        private long exitAt;
        private final Spring presence = new Spring(0);
        private Spring ySpring;
        private float progress;
        private float y;
        private int x;
        private int cardWidth;

        private Toast(String title, String content, Type type, int width, long exitAt) {
            this.title = title;
            this.content = content;
            this.type = type;
            this.width = width;
            this.exitAt = exitAt;
        }

        void dismiss(long now) {
            if (now < exitAt) exitAt = now;
        }

        void stepPresence(long now) {
            float target = now >= exitAt ? 0f : 1f;
            progress = Math.clamp(presence.approach(target), 0f, 1f);
        }

        boolean isFinished(long now) {
            return now >= exitAt && progress < 0.01f;
        }

        void layout(int right, int targetY) {
            if (ySpring == null) ySpring = new Spring(targetY);
            y = ySpring.approach(targetY);
            cardWidth = Math.min(width, right - 12);
            x = Math.max(6, right - Math.round((cardWidth + 6) * progress));
        }

        OperationRenderState mask(GuiGraphicsExtractor graphics) {
            int top = Math.round(y);
            int alpha = Math.round(255 * progress);
            if (x >= graphics.guiWidth() || top + HEIGHT < 0 || alpha <= 0) return null;
            return RenderUtil.glassMask(graphics, x, top, x + cardWidth, top + HEIGHT, RADIUS, alpha);
        }

        void draw(GuiGraphicsExtractor graphics) {
            int top = Math.round(y);
            int alpha = Math.round(255 * progress);
            if (x >= graphics.guiWidth() || top + HEIGHT < 0 || alpha <= 0) return;

            int bodyTint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
            RenderUtil.glass(graphics, x, top, x + cardWidth, top + HEIGHT, RADIUS, bodyTint);
            RenderUtil.drawRoundedRect(graphics, x + 7, top + 5, x + 33, top + 31, GlassStyle.CONTROL,
                    MathUtil.reAlpha(type.rgb, Math.round(0x65 * progress)));
            RenderUtil.drawImage(graphics, type.icon, x + 12, top + 10, 16, 16, MathUtil.reAlpha(0xFFFFFF, alpha));
            graphics.enableScissor(x + TEXT_X, top, x + cardWidth - 10, top + HEIGHT);
            try {
                FontRegistry.GEIST_BOLD.drawString(graphics, title, TITLE_SIZE, x + TEXT_X, top + 6,
                        MathUtil.reAlpha(Colors.PRIMARY, alpha), false);
                FontRegistry.GEIST.drawString(graphics, content, CONTENT_SIZE, x + TEXT_X, top + 20,
                        MathUtil.reAlpha(Colors.SECONDARY, alpha), false);
            } finally {
                graphics.disableScissor();
            }
        }
    }
}
