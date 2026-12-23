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

package io.github.floatingpointmc.client.nextgen.mixin.impl;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.MeshData;
import io.github.floatingpointmc.client.nextgen.module.impl.render.XRay.SectionFade;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {
    @Inject(method = "compile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"))
    private void floatclient$beginSection(CallbackInfoReturnable<SectionCompiler.Results> cir) {
        SectionFade.begin();
    }

    @Inject(method = "compile", at = @At("RETURN"))
    private void floatclient$finishSection(CallbackInfoReturnable<SectionCompiler.Results> cir) {
        SectionFade section = SectionFade.finish();
        // NeoForge also has a delegating compile overload.
        if (section == null || section.amount == 0) return;
        MeshData mesh = cir.getReturnValue().renderedLayers.get(ChunkSectionLayer.TRANSLUCENT);
        if (mesh == null) return;

        // Terrain positions use three bytes. The unused high byte stores the fade for terrain.vsh.
        ByteBuffer data = mesh.vertexBuffer();
        int stride = ChunkSectionLayer.TRANSLUCENT.vertexBufferFaceSize();
        int faces = mesh.drawState().vertexCount() / 4;
        for (int i = 0; i < faces; i++) {
            data.put(data.position() + i * stride + 3, (byte) section.amount);
        }
    }

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState floatclient$selectBlock(BlockState state) {
        SectionFade section = SectionFade.current();
        if (section.amount == 0 || state.isAir()) return state;
        section.select(state);
        return section.translucent() && section.amount == 255 ? Blocks.AIR.defaultBlockState() : state;
    }

    // Vanilla and Fabric Indigo both request layers through getOrBeginLayer.
    @ModifyVariable(method = "getOrBeginLayer", at = @At("HEAD"), argsOnly = true, name = "layer")
    private ChunkSectionLayer floatclient$selectLayer(ChunkSectionLayer layer) {
        return SectionFade.current().translucent() ? ChunkSectionLayer.TRANSLUCENT : layer;
    }

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"))
    private boolean floatclient$occludesSection(boolean solid) {
        return solid && SectionFade.current().amount == 0;
    }
}
