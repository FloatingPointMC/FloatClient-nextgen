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

package io.github.floatingpointmc.client.nextgen.util.render;

import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.shader.Shader;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.impl.ShaderRenderState;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.joml.Vector3fc;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Log4j2
@UtilityClass
public class RenderUtil {
    private final Shader ROUNDED_RECT;
    private final Shader ROUNDED_OUTLINE;
    private final Shader ROUNDED_RECT_GRADIENT;
    private final Shader ROUNDED_RECT_GRADIENT_HORIZONTAL;
    private final Shader CHEVRON;
    private final ConcurrentLinkedQueue<WorldOperation> WORLD_OPERATIONS = new ConcurrentLinkedQueue<>();

    private final Shader GLASS = new Shader("pure_liquid_glass");

    static {
        ROUNDED_RECT = new Shader("rounded_rect");
        ROUNDED_OUTLINE = new Shader("rounded_outline");
        ROUNDED_RECT_GRADIENT = new Shader("rounded_rect_gradient");
        ROUNDED_RECT_GRADIENT_HORIZONTAL = new Shader("rounded_rect_gradient_horizontal");
        CHEVRON = new Shader("chevron");
    }

    public void init() {
        log.info("Loaded render utilities.");
    }

    public void glass(GuiGraphicsExtractor graphics, float x, float y, float right, float bottom,
                             float radius, int tint) {
        int tintAlpha = tint >>> 24;
        if (tintAlpha == 0) return;
        int masterAlpha = Math.min(255, Math.round(Math.min(1f, tintAlpha / 38f) * 255f));
        glass(graphics, x, y, right, bottom, radius, tint, masterAlpha);
    }

    public void glass(GuiGraphicsExtractor graphics, float x, float y, float right, float bottom,
                      float radius, int tint, int alpha) {
        var surface = glassState(GLASS, graphics, x, y, right, bottom, radius, tint, Math.clamp(alpha, 0, 255), false, null);
        if (surface != null) surface.submit(graphics);
    }

    public @Nullable ShaderRenderState glassMask(GuiGraphicsExtractor graphics, float x, float y,
                                                        float right, float bottom, float radius, int alpha) {
        int clamped = Math.clamp(alpha, 0, 255);
        return glassState(GLASS, graphics, x, y, right, bottom, radius, clamped << 24, clamped, true, null);
    }

    public void pureLiquidGlass(GuiGraphicsExtractor graphics, float x, float y, float right, float bottom,
                                float radius, int tint) {
        glass(graphics, x, y, right, bottom, radius, tint);
    }

    public @Nullable ShaderRenderState pureLiquidGlassMask(GuiGraphicsExtractor graphics, float x, float y,
                                                           float right, float bottom, float radius, int alpha) {
        return glassMask(graphics, x, y, right, bottom, radius, alpha);
    }

    public @Nullable ShaderRenderState steppedGlass(GuiGraphicsExtractor graphics, float right, float top,
                                                    float height, Shader.Row[] rows, float radius, int tint, boolean mask) {
        int tintAlpha = tint >>> 24;
        int masterAlpha = mask ? tintAlpha : Math.min(255, Math.round(Math.min(1f, tintAlpha / 38f) * 255f));
        return glassState(GLASS, graphics, right - rows[0].width(), top, right, top + height, radius, tint, masterAlpha, mask, rows);
    }

    private @Nullable ShaderRenderState glassState(Shader shader, GuiGraphicsExtractor graphics, float x, float y,
                                                   float right, float bottom, float radius, int tint, int alpha, boolean mask,
                                                   Shader.Row @Nullable [] rows) {
        float w = right - x, h = bottom - y;
        if (w <= 0 || h <= 0 || alpha <= 0) return null;
        int left = (int) Math.floor(x), top = (int) Math.floor(y);
        var bounds = new ScreenRectangle(left, top, (int) Math.ceil(right) - left,
                (int) Math.ceil(bottom) - top).transformMaxBounds(graphics.pose());
        var scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return null;
        float r = GlassStyle.radius(radius, w, h);
        // The final three floats fit the existing 32-byte Parameters block.
        float sweep = -1, pointerX = 0, pointerY = 0;
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() != null && !mc.options.highContrast().get()) {
            // Convert the pointer back through panel translations, GUI scale and entrance motion.
            var pose = graphics.pose();
            float det = pose.determinant();
            if (Math.abs(det) > 1e-6f) {
                float dx = graphics.mouseX() - pose.m20(), dy = graphics.mouseY() - pose.m21();
                pointerX = (dx * pose.m11() - dy * pose.m10()) / det - x;
                pointerY = (dy * pose.m00() - dx * pose.m01()) / det - y;
                sweep = 0f;
            }
        }
        int flags = (rows != null ? (mask ? 3 : 2) : (mask ? 1 : 0)) | ((alpha & 0xFF) << 8);
        if (rows != null) {
            // Bit 1 selects the continuous vertical UV of the stepped contour.
            return shader.drawStepped(graphics, right, y, h, rows, r, scissor, bounds,
                    w, h, r, tint, flags, sweep, pointerX, pointerY);
        }
        return shader.draw(graphics, x, y, right, bottom, scissor, bounds,
                w, h, r, tint, flags, sweep, pointerX, pointerY);
    }

    public void drawRoundedRect(@NotNull GuiGraphicsExtractor graphics, float x, float y, float x1, float y1, float radius, int color) {
        var state = roundedRect(graphics, x, y, x1, y1, radius, color);
        if (state != null) state.submit(graphics);
    }

    public @Nullable ShaderRenderState roundedRect(GuiGraphicsExtractor graphics, float x, float y, float x1, float y1, float radius, int color) {
        return roundedRows(graphics, x, y, x1, y1, radius, radius, color);
    }

    // Independently round the first and last groups of a stack of fading rows.
    public @Nullable ShaderRenderState roundedRows(GuiGraphicsExtractor graphics, float x, float y, float x1, float y1,
                                                   float topRadius, float bottomRadius, int color) {
        float width = x1 - x;
        float height = y1 - y;
        if (width <= 0 || height <= 0) return null;
        float size = Math.min(width, height);
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        ScreenRectangle bounds = new ScreenRectangle(left, top,
                (int) Math.ceil(x + width) - left, (int) Math.ceil(y + height) - top).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return null;
        return ROUNDED_RECT.draw(graphics, x, y, x1, y1, scissor, bounds,
                (color >>> 16 & 0xFF) / 255f,
                (color >>> 8 & 0xFF) / 255f,
                (color & 0xFF) / 255f,
                (color >>> 24 & 0xFF) / 255f,
                GlassStyle.radius(topRadius, width, height) / size,
                GlassStyle.radius(bottomRadius, width, height) / size);
    }

    public void drawRoundedOutline(@NotNull GuiGraphicsExtractor graphics, float x, float y, float x2, float y2, float radius, float thickness, int c) {
        float width = x2 - x;
        float height = y2 - y;
        if (width <= 0 || height <= 0 || thickness <= 0) return;
        float scale = Math.min(width, height);
        float radiusFraction = GlassStyle.radius(radius, width, height) / scale;
        float thicknessFraction = Math.clamp(thickness / scale, 0f, 1f);
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        ScreenRectangle bounds = new ScreenRectangle(left, top,
                (int) Math.ceil(x + width) - left, (int) Math.ceil(y + height) - top).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return;
        ROUNDED_OUTLINE.draw(graphics, x, y, x2, y2, scissor, bounds,
                (c >>> 16 & 0xFF) / 255f,
                (c >>> 8 & 0xFF) / 255f,
                (c & 0xFF) / 255f,
                (c >>> 24 & 0xFF) / 255f,
                radiusFraction, thicknessFraction).submit(graphics);
    }

    public void drawRoundedGradientRect(@NotNull GuiGraphicsExtractor graphics, float x, float y, float x1, float y1, float radius, int topColor, int bottomColor) {
        drawRoundedGradientRect(graphics, x, y, x1, y1, radius, y1 - y, topColor, bottomColor);
    }

    public void drawRoundedGradientRect(@NotNull GuiGraphicsExtractor graphics, float x, float y, float x1, float y1, float radius, float y2, int topColor, int bottomColor) {
        float width = x1 - x;
        float height = y1 - y;
        if (width <= 0 || height <= 0) return;
        float cornerRadius = GlassStyle.radius(radius, width, height);
        ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(x), (int) Math.floor(y),
                (int) (Math.ceil(x1) - Math.floor(x)), (int) (Math.ceil(y1) - Math.floor(y))).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return;
        ROUNDED_RECT_GRADIENT.draw(graphics, x, y, x1, y1, scissor, bounds,
                width, height, cornerRadius, y2, topColor, bottomColor).submit(graphics);
    }

    public void drawRoundedGradientHorizontal(@NotNull GuiGraphicsExtractor graphics, float x, float y, float x1, int y1, int radius, int leftColor, int rightColor) {
        float width = x1 - x;
        float height = y1 - y;
        if (width <= 0 || height <= 0) return;
        float cornerRadius = GlassStyle.radius(radius, width, height);
        ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(x), (int) Math.floor(y),
                (int) (Math.ceil(x1) - Math.floor(x)), (int) (Math.ceil(y1) - Math.floor(y))).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return;
        ROUNDED_RECT_GRADIENT_HORIZONTAL.draw(graphics, x, y, x1, y1, scissor, bounds,
                width, height, cornerRadius, leftColor, rightColor).submit(graphics);
    }

    public void drawImage(@NotNull GuiGraphicsExtractor graphics, @NotNull Identifier location, int x, int y, int width, int height) {
        drawImage(graphics, location, x, y, width, height, -1);
    }

    public void drawImage(@NotNull GuiGraphicsExtractor graphics, @NotNull Identifier location, int x, int y, int width, int height, int color) {
        graphics.blit(GuiPipeline.TEXTURED, location, x, y, 0, 0, width, height, width, height, color);
    }

    public void drawChevron(@NotNull GuiGraphicsExtractor graphics, float centerX, float centerY,
                                   float angle, int color) {
        final float size = 5f;
        final float half = size * 0.5f;
        final float left = centerX - half;
        final float top = centerY - half;
        ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(left), (int) Math.floor(top),
                (int) Math.ceil(size), (int) Math.ceil(size)).transformMaxBounds(graphics.pose());
        ScreenRectangle scissor = graphics.scissorStack.peek();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0 || (color >>> 24) == 0) return;
        CHEVRON.draw(graphics, left, top, left + size, top + size, scissor, bounds,
                (color >>> 16 & 0xFF) / 255f,
                (color >>> 8 & 0xFF) / 255f,
                (color & 0xFF) / 255f,
                (color >>> 24 & 0xFF) / 255f,
                angle, 0.5f, size, size).submit(graphics);
    }

    public void drawBlock(@NotNull BlockPos blockPos, int lineColor, int fillColor) {
        drawESPBox(new AABB(blockPos), lineColor, fillColor);
    }

    public void drawESPBox(@NotNull AABB box, int lineColor, int fillColor) {
        WORLD_OPERATIONS.add(() -> Gizmos.cuboid(box, GizmoStyle.strokeAndFill(lineColor, 3.0F, fillColor)).setAlwaysOnTop());
    }

    public void draw2DESPOnEntity(@NotNull Entity entity, int lineColor, int fillColor, boolean followCamera) {
        AABB box = entity.getBoundingBox();
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 interpolatedPosition = entity.getPosition(partialTick);
        Vec3 currentPosition = entity.position();

        double centerX = interpolatedPosition.x + (box.minX - currentPosition.x) + box.getXsize() * 0.5D;
        double centerY = interpolatedPosition.y + (box.minY - currentPosition.y) + box.getYsize() * 0.5D;
        double centerZ = interpolatedPosition.z + (box.minZ - currentPosition.z) + box.getZsize() * 0.5D;
        double halfHeight = box.getYsize() * 0.5D;
        Vec3 center = new Vec3(centerX, centerY, centerZ);
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        double halfWidth = Math.max(box.getXsize(), box.getZsize()) * 0.5D;
        Vector3fc left = camera.leftVector();
        Vector3fc up = camera.upVector();
        Vec3 halfHorizontal = new Vec3(left.x(), followCamera ? left.y() : 0, left.z()).normalize().scale(halfWidth);
        Vec3 vertical = followCamera
                ? new Vec3(up.x(), up.y(), up.z()).normalize().scale(halfHeight)
                : new Vec3(0, halfHeight, 0);

        Vec3 a = center.subtract(halfHorizontal).subtract(vertical);
        Vec3 b = center.add(halfHorizontal).subtract(vertical);
        Vec3 c = center.add(halfHorizontal).add(vertical);
        Vec3 d = center.subtract(halfHorizontal).add(vertical);
        WORLD_OPERATIONS.add(() -> Gizmos.rect(a, b, c, d, GizmoStyle.strokeAndFill(lineColor, 3.0F, fillColor)).setAlwaysOnTop());
    }

    /** Called from LevelRenderer while its render-thread GizmoCollector is active. */
    public void flushWorldOperations(@NotNull LevelRenderer levelRenderer) {
        if (WORLD_OPERATIONS.isEmpty()) return;
        try (var ignored = levelRenderer.collectPerFrameRenderThreadGizmos()) {
            WorldOperation operation;
            while ((operation = WORLD_OPERATIONS.poll()) != null) operation.submit();
        }
    }

    private interface WorldOperation {
        void submit();
    }
}
