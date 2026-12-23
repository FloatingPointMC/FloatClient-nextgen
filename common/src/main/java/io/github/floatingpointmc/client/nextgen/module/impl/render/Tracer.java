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

import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.impl.misc.Target;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public class Tracer extends Module {
    public Tracer() {
        super("tracer", Category.RENDER);
    }

    @EventHandler
    public void onRender2D(Render2DEvent event) {
        if (mc.player == null || mc.level == null) return;

        GuiGraphicsExtractor graphics = event.graphics;
        var camera = mc.gameRenderer.mainCamera();
        Matrix4f projection = camera.getViewRotationProjectionMatrix(new Matrix4f());
        Vector4f projected = new Vector4f();
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float centerX = graphics.guiWidth() * 0.5f;
        float centerY = graphics.guiHeight() * 0.5f;
        float thickness = 1f / mc.getWindow().getGuiScale();
        double range = mc.options.renderDistance().get() * 2.5;
        double rangeSquared = range * range;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (Target.notQualified(entity)) continue;
            Vec3 offset = entity.getPosition(partialTick).subtract(camera.position());
            projection.transform((float) offset.x, (float) offset.y, (float) offset.z, 1f, projected);
            float edge = Math.max(Math.abs(projected.x), Math.abs(projected.y));
            if (projected.w <= 0f && edge <= -projected.w * 1.0e-5f) {
                projected.x = 0f;
                projected.y = -1f;
                edge = 1f;
            }
            float divisor = Math.max(projected.w, edge);
            float deltaX = centerX * projected.x / divisor;
            float deltaY = -centerY * projected.y / divisor;
            float length = (float) Math.hypot(deltaX, deltaY);
            if (length < thickness || !Float.isFinite(length)) continue;

            int color = distanceColor(mc.player.distanceToSqr(entity), rangeSquared);
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(centerX, centerY).rotate((float) Math.atan2(deltaY, deltaX));
            pose.translate(0f, -thickness * 0.5f).scale(length, thickness);
            graphics.fill(0, 0, 1, 1, color);
            pose.popMatrix();
        }
    }

    private static int distanceColor(double distanceSquared, double rangeSquared) {
        int red = (int) Math.round(255.0 * Math.clamp(1.0 - distanceSquared / rangeSquared, 0.0, 1.0));
        return 0xFF000000 | (red << 16) | ((255 - red) << 8);
    }
}
