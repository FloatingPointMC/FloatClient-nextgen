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

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.floatingpointmc.client.nextgen.module.impl.render.Animation;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class FirstPersonHandsAndItemsRendererMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V", ordinal = 1, shift = At.Shift.AFTER))
    private void transformBlockAnimation(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
        if (itemStack.has(DataComponents.BLOCKS_ATTACKS) && !itemStack.is(Items.SHIELD) && Animation.oldBlocking.getValue()) {
            assert playerState.avatarRenderState != null;
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? playerState.avatarRenderState.mainArm : playerState.avatarRenderState.mainArm.getOpposite();
            poseStack.translate((arm == HumanoidArm.RIGHT) ? -0.1f : 0.1f, 0.1f, 0.0f);
            float armSide = (arm == HumanoidArm.RIGHT) ? 1 : -1;
            float f = Mth.sin(attack * attack * (float) Math.PI);
            float f1 = Mth.sin(Mth.sqrt(attack) * (float) Math.PI);
            poseStack.rotate(Axis.YP.rotationDegrees(armSide * 45));
            poseStack.rotate(Axis.YP.rotationDegrees(f * -20.0f));
            poseStack.rotate(Axis.ZP.rotationDegrees(f1 * -20.0f));
            poseStack.rotate(Axis.XP.rotationDegrees(f1 * -80.0f));
            poseStack.rotate(Axis.YP.rotationDegrees(armSide * -45));
        }
    }
}
