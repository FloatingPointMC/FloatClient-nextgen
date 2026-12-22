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

package io.github.floatingpointmc.client.nextgen.ui.shader;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.*;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.impl.ShaderRenderState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.Optional;

/**
 * One sampled image and four float parameters. Use on the render thread between render passes.
 */
public final class Shader {
    private final RenderPipeline pipeline;

    public Shader(@NotNull String name) {
        pipeline = positionUvPipeline(name, transforms()
                        .withUniform("Parameters", UniformType.UNIFORM_BUFFER).build(),
                new ColorTargetState(BlendFunction.TRANSLUCENT));
    }

    public static BindGroupLayout.Builder transforms() {
        return BindGroupLayout.builder()
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER);
    }

    public static RenderPipeline positionUvPipeline(String name, BindGroupLayout bindings, ColorTargetState color) {
        return positionUvPipeline(name, name, bindings, color);
    }

    public static RenderPipeline positionUvPipeline(String name, String fragment, BindGroupLayout bindings, ColorTargetState color) {
        return RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("floatclient_nextgen", name))
                .withVertexShader(Identifier.fromNamespaceAndPath("floatclient_nextgen", "position_uv"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("floatclient_nextgen", fragment))
                .withBindGroupLayout(bindings)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withDepthStencilState(Optional.empty())
                .withCull(false)
                .withColorTargetState(color)
                .build();
    }

    public <T extends Number> @NotNull ShaderRenderState draw(@NotNull GuiGraphicsExtractor graphics,
                                                              float x, float y, float x2, float y2,
                                                              @Nullable ScreenRectangle scissor, @NotNull ScreenRectangle bounds,
                                                              @NotNull T @NotNull ... uniforms) {
        Matrix3x2fc snapshot = new Matrix3x2f(graphics.pose());
        return new ShaderRenderState(pipeline, TextureSetup.noTexture(), scissor, bounds, out -> {
            vertex(out, snapshot, x, y, 0, 0);
            vertex(out, snapshot, x, y2, 0, 1);
            vertex(out, snapshot, x2, y2, 1, 1);
            vertex(out, snapshot, x, y, 0, 0);
            vertex(out, snapshot, x2, y2, 1, 1);
            vertex(out, snapshot, x2, y, 1, 0);
        }, bundle(uniforms));
    }

    public record Row(float width, float bottom) {}

    // Reuse the unit quarter circle across rows, frames and the mask pass.
    private static final int ARC_SEGMENTS = 10;
    private static final float[] ARC = new float[ARC_SEGMENTS + 1];
    static {
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            ARC[i] = (float) Math.sin(i * Math.PI / (2 * ARC_SEGMENTS));
        }
    }

    public ShaderRenderState drawStepped(GuiGraphicsExtractor graphics, float right, float top, float height,
                                         Row[] rows, float radius, @Nullable ScreenRectangle scissor,
                                         ScreenRectangle bounds, Number... uniforms) {
        Matrix3x2fc pose = new Matrix3x2f(graphics.pose());
        return new ShaderRenderState(pipeline, TextureSetup.noTexture(), scissor, bounds, out -> {
            float y = 0;
            for (int i = 0; i < rows.length; i++) {
                Row row = rows[i];
                // The shader already rounds the last row. Interior arcs stop where
                // they meet the next row so narrow steps never cut into it.
                float drop = i + 1 < rows.length ? row.width - rows[i + 1].width : 0;
                float r = drop > 0 ? Math.min(radius, row.bottom - y) : 0;
                float straight = row.bottom - r;
                if (straight > y) {
                    glassBand(out, pose, right, top, height, rows[0].width, y, straight, row.width, row.width);
                }
                y = straight;
                if (r <= 0) continue;
                float width = row.width;
                for (int j = 1; j <= ARC_SEGMENTS; j++) {
                    float inset = r * (1 - ARC[ARC_SEGMENTS - j]);
                    boolean end = j == ARC_SEGMENTS;
                    float nextY = end ? row.bottom : straight + r * ARC[j];
                    float nextWidth = row.width - Math.min(drop, inset);
                    glassBand(out, pose, right, top, height, rows[0].width, y, nextY, width, nextWidth);
                    y = nextY;
                    width = nextWidth;
                    if (inset >= drop) {
                        if (!end) glassBand(out, pose, right, top, height, rows[0].width, y, row.bottom, width, width);
                        y = row.bottom;
                        break;
                    }
                }
            }
        }, bundle(uniforms));
    }

    // Preserve distance to both outer edges and share vertical UVs across rows.
    private static void glassBand(VertexConsumer out, Matrix3x2fc pose, float right, float top, float height,
                                  float maxWidth, float y0, float y1, float w0, float w1) {
        float v0 = y0 / height, v1 = y1 / height;
        float mid0 = right - w0 / 2, mid1 = right - w1 / 2;
        for (int side = 0; side <= 1; side++) {
            float x0 = side == 0 ? right - w0 : right, x1 = side == 0 ? right - w1 : right;
            float u0 = side + (0.5f - side) * w0 / maxWidth;
            float u1 = side + (0.5f - side) * w1 / maxWidth;
            vertex(out, pose, x0, top + y0, side, v0);
            vertex(out, pose, x1, top + y1, side, v1);
            vertex(out, pose, mid1, top + y1, u1, v1);
            vertex(out, pose, x0, top + y0, side, v0);
            vertex(out, pose, mid1, top + y1, u1, v1);
            vertex(out, pose, mid0, top + y0, u0, v0);
        }
    }

    private <T extends Number> @NotNull ShaderRenderState.Uniforms bundle(T[] uniforms) {
        ShaderRenderState.Uniform[] res = new ShaderRenderState.Uniform[uniforms.length];
        for (int i = 0; i < uniforms.length; i++) {
            T uniform = uniforms[i];
            if (uniform instanceof Integer) {
                res[i] = new ShaderRenderState.UniformI(uniform.intValue());
            } else  if (uniform instanceof Float) {
                res[i] = new ShaderRenderState.UniformF(uniform.floatValue());
            } else throw new RuntimeException("Unsupported uniform type: " + uniform.getClass().getName());
        }
        return new ShaderRenderState.Uniforms(res);
    }

    private static void vertex(VertexConsumer out, Matrix3x2fc pose, float x, float y,
                               float u, float v) {
        out.addVertexWith2DPose(pose, x, y).setUv(u, v);
    }
}
