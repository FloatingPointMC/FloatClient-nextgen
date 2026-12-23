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

package io.github.floatingpointmc.client.nextgen.module.impl.player;

import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.render.Notification;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.io.KeyboardUtil;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.floatingpointmc.client.nextgen.util.world.RayTraceUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class NoFall extends Module {
    private final SelectionList mode = new SelectionList("mode", "vanilla", "vanilla", "vulcan", "mlg");
    private final Slider threshold = new Slider("threshold", 2.85, 1.5, 3, 0.01);
    private final CheckBox rotation = new CheckBox("rotation", true, () -> mode.isCurrent("mlg"));
    private @Nullable BlockPos placedWater = null;
    private int oldSlot;
    private boolean canMlg;
    private boolean warned;

    public NoFall() {
        super("nofall", Category.PLAYER);
        addArguments(mode, threshold);
    }

    @Override
    protected void onDisable() {
        placedWater = null;
        canMlg = false;
        warned = false;
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onEntityTicked(PlayerTickedEvent e) {
        assert mc.player != null && mc.gameMode != null;
        if (mode.isCurrent("mlg")) {
            if (mc.player.onGround()) warned = false;
            if (placedWater != null) {
                int slot = InventoryUtil.findInHotbar(Items.BUCKET);
                if (slot == -1) {
                    // Bucket disappeared!
                    placedWater = null;
                    mc.player.fallDistance = 0;
                    return;
                }
                KeyboardUtil.tickDown(mc.options.keyShift.key.getValue());
                if (mc.player.isInWater()) {
                    if (rotation.getValue() && RotationUtil.getActive() > 1) return;

                    ItemStack heldItem = mc.player.getInventory().getItem(slot);
                    Rotation rotation = new Rotation(RotationUtil.getCurrentRotation().yaw(), 90);
                    HitResult result = RayTraceUtil.rayTrace(rotation, 4.5);
                    if (!(result instanceof BlockHitResult blockHit) || !blockHit.getBlockPos().equals(placedWater)) {
                        Vec3 hitVec = new Vec3(placedWater.above());
                        hitVec = new Vec3(Math.clamp(mc.player.getX(), hitVec.x + 0.1, hitVec.x + 0.9), hitVec.y, Math.clamp(mc.player.getZ(), hitVec.z + 0.1, hitVec.z + 0.9));
                        rotation = RotationUtil.getRotationWithOffset(RotationUtil.wrap(RotationUtil.getRotationOffsetToVec(hitVec), 180));
                        result = RayTraceUtil.rayTrace(rotation, 4.5);
                    }

                    if (this.rotation.getValue()) RotationUtil.setCurrentRotation(rotation, 1);

                    InteractionHand hand = slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                    int oldCount = heldItem.getCount();
                    mc.player.getInventory().setSelectedSlot(slot);
                    if (mc.gameMode.useItemOn(mc.player, hand, (BlockHitResult) result) instanceof InteractionResult.Success success) {
                        if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                            mc.player.swing(InteractionHand.MAIN_HAND, heldItem.getInteractAnimation(), false);
                            if (!heldItem.isEmpty() && (heldItem.getCount() != oldCount || mc.player.hasInfiniteMaterials())) {
                                mc.player.itemUsed(hand);
                            }
                        }
                    } else {
                        InteractionUtil.useItem(rotation, hand);
                        mc.player.swing(hand, heldItem.getInteractAnimation(), false);
                        mc.player.itemUsed(hand);
                    }
                    placedWater = null;
                    mc.player.fallDistance = 0;
                    mc.schedule(() -> {
                        if (mc.player == null) return;
                        mc.player.getInventory().setSelectedSlot(oldSlot);
                    });
                } else if (BlockUtil.getBlock(placedWater) != Blocks.WATER) {
                    // Water disappeared!
                    placedWater = null;
                }
            }
        }
        if (mc.player.fallDistance >= threshold.getValue()) {
            switch (mode.getValue()) {
                case "vulcan" -> mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
                case "mlg" -> {
                    int slot = InventoryUtil.findInHotbar(Items.WATER_BUCKET);
                    canMlg = slot != -1;
                    if (canMlg) {
                        Rotation rotation = new Rotation(RotationUtil.getCurrentRotation().yaw(), 90);
                        if (this.rotation.getValue()) {
                            if (RotationUtil.getActive() > 2) break;
                            RotationUtil.setCurrentRotation(rotation, 2);
                        }

                        KeyboardUtil.tickDown(mc.options.keyShift.key.getValue());
                        ItemStack heldItem = mc.player.getInventory().getItem(slot);
                        HitResult result = RayTraceUtil.rayTrace(rotation, 4.5);
                        if (result instanceof BlockHitResult blockHit) {
                            InteractionHand hand = slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                            int oldCount = heldItem.getCount();
                            oldSlot = mc.player.getInventory().getSelectedSlot();
                            mc.player.getInventory().setSelectedSlot(slot);
                            if (mc.gameMode.useItemOn(mc.player, hand, blockHit) instanceof InteractionResult.Success success) {
                                if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                                    mc.player.swing(InteractionHand.MAIN_HAND, heldItem.getInteractAnimation(), false);
                                    if (!heldItem.isEmpty() && (heldItem.getCount() != oldCount || mc.player.hasInfiniteMaterials())) {
                                        mc.player.itemUsed(hand);
                                    }
                                }
                            } else {
                                InteractionUtil.useItem(rotation, hand);
                                mc.player.swing(hand, heldItem.getInteractAnimation(), false);
                                mc.player.itemUsed(hand);
                            }
                            this.placedWater = blockHit.getBlockPos().above();
                        } else {
                            oldSlot = mc.player.getInventory().getSelectedSlot();
                        }
                    } else if (!warned) {
                        warned = true;
                        String warning = LanguageManager.get("notification.nofall.nowater");
                        if (!Notification.add(getName(), warning, Notification.Type.WARNING)) {
                            PlayerUtil.addMessage(Component.literal(warning));
                        }
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPreMotion(PreMotionEvent e) {
        assert mc.player != null;
        if (mc.player.fallDistance >= threshold.getValue()) {
            switch (mode.getValue()) {
                case "vanilla", "vulcan" -> {
                    e.onGround = true;
                    mc.player.fallDistance = 0;
                }
            }
        }
    }
}
