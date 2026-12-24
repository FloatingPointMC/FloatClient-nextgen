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

package io.github.floatingpointmc.client.nextgen.module.impl.combat;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.AttackEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.misc.Target;
import io.github.floatingpointmc.client.nextgen.util.container.Attackable;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.math.LocationUtil;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.world.RayTraceUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

public class KillAura extends Module {
    public static @Nullable Entity focusedEntity = null;
    public static boolean enabled;
    private final SelectionList mode = new SelectionList("mode", "single", "switch", "single", "multi");
    private final SelectionList priority = new SelectionList("priority", "distance", () -> !mode.isCurrent("multi"), "distance", "fov", "health");
    private final Slider range = new Slider("range", 4.2, 3, 8, 0.01);
    private final CheckBox cooldown = new CheckBox("cooldown", true);
    private final RangeSlider aps = new RangeSlider("aps", 10, 10, () -> !cooldown.getValue(), 0.5, 20, 0.1);
    private final SelectionList autoBlocking = new SelectionList("autoblocking", "off", "off", "vanilla", "full", "simulation");
    private final Slider blockingRange = new Slider("blockingrange", 0, () -> !autoBlocking.isCurrent("off"), 0, 3, 0.01);
    private final CheckBox rotation = new CheckBox("rotation", true, () -> !mode.isCurrent("multi"));
    private final RangeSlider rotationSpeed = new RangeSlider("rotationspeed", 180, 180, rotation::getValue, 10, 180, 10);
    private final CheckBox raytrace = new CheckBox("raytrace", true, rotation::getValue);
    private final @NotNull LinkedList<@NotNull Attackable> targets = new LinkedList<>();
    private final Timer attackTimer = new Timer();
    private boolean suspendedAttack;
    private Rotation targetRotation;

    public KillAura() {
        super("killaura", Category.COMBAT);
        addArguments(mode, priority, range, cooldown, aps, autoBlocking, blockingRange, rotation, rotationSpeed, raytrace);
    }

    @Override
    protected void onEnable() {
        enabled = true;
    }

    @Override
    protected void onDisable() {
        enabled = false;
        targets.clear();
        suspendedAttack = false;
        targetRotation = null;
        focusedEntity = null;
    }

    @Override
    protected boolean failedPrecheck() {
        return TPAura.enabled;
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent e) {
        if (targetRotation != null) {
            RotationUtil.setCurrentRotation(targetRotation, 1);
            targetRotation = null;
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.level == null || mc.player == null || mc.player.isSpectator() || mc.player.isHandsBusy() || mc.gameMode == null) {
            targets.clear();
            suspendedAttack = false;
            focusedEntity = null;
            return;
        }
        Vec3 selfEye = mc.player.getEyePosition(1.0F); // We need latest position
        ArrayList<Attackable> targets = new ArrayList<>();
        double searchRange = range.getValue() + blockingRange.getValue();
        searchRange *= searchRange;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (Target.notQualified(entity)) continue;
            Vec3 closestVec = LocationUtil.closestVecTo(entity, selfEye);
            if (closestVec.distanceToSqr(selfEye) > searchRange) continue;
            if (entity instanceof LivingEntity living) {
                targets.add(new Attackable(living, living.getHealth(), closestVec));
            } else {
                targets.add(new Attackable(entity, 0, LocationUtil.closestVecTo(entity, closestVec)));
            }
        }
        if (targets.isEmpty()) {
            this.targets.clear();
            focusedEntity = null;
            return;
        }
        switch (mode.getValue()) {
            case "switch" -> {
                if (!this.targets.isEmpty()) {
                    this.targets.removeIf(target -> !targets.contains(target));
                    targets.removeIf(this.targets::contains);
                    this.targets.addAll(targets);
                } else {
                    sort(mc.player, targets);
                    this.targets.addAll(targets);
                }
            }
            case "single" -> {
                sort(mc.player, targets);
                this.targets.clear();
                this.targets.add(targets.getFirst());
            }
            case "multi" -> {
                this.targets.clear();
                this.targets.addAll(targets);
            }
        }
        if (this.targets.isEmpty()) {
            focusedEntity = null;
            return;
        }

        InteractionHand blockingHand = mc.player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.OFF_HAND : mc.player.getMainHandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.MAIN_HAND : null;

        double attackRange = range.getValue();
        if (rotation.getValue()) {
            if (RotationUtil.getActive() > 1) return;
            while (!this.targets.isEmpty()) {
                Attackable target = this.targets.peek();
                Entity entity = target.target();
                focusedEntity = entity;
                Rotation r = RotationUtil.getRotationWithOffset(RotationUtil.wrap(RotationUtil.getRotationOffsetToVec(target.hitVec()), rotationSpeed.getValue().floatValue()));
                if (raytrace.getValue()) {
                    HitResult hitResult = RayTraceUtil.rayTrace(r, attackRange, 1.0F);
                    this.targets.pop();
                    if (hitResult instanceof EntityHitResult result) {
                        if (result.getEntity().getId() == entity.getId()) {
                            this.targets.addFirst(target.reVec(hitResult.getLocation()));
                        } else if (blockingHand != null) {
                            tryBlocking(new Attackable(result.getEntity(), 0, result.getLocation()), blockingHand);
                            continue;
                        }
                    } else if (!(hitResult instanceof BlockHitResult) && blockingHand != null) {
                        tryBlocking(null, blockingHand);
                        continue;
                    }
                }
                targetRotation = r;
                break;
            }
        }

        if (this.targets.isEmpty()) {
            if (!autoBlocking.isCurrent("off") && blockingHand != null) {
                tryBlocking(null, blockingHand);
            }
            return;
        }

        attackRange *= attackRange;

        if (suspendedAttack || (cooldown.getValue() && mc.player.getAttackStrengthScale(0.5f) > 0.9f) || (!cooldown.getValue() && attackTimer.isComplete((long) (1000 / aps.getValue())))) {
            while (!this.targets.isEmpty()) {
                Attackable target = this.targets.poll();
                Entity entity = target.target();

                if (!raytrace.getValue() && target.hitVec().distanceToSqr(selfEye) > attackRange) continue;
                if (mc.player.isBlocking() && !suspendedAttack && !autoBlocking.isCurrent("full")) {
                    InteractionUtil.requestUsingItem(mc.player.getUsedItemHand());
                    mc.player.connection.send(new ServerboundPlayerActionPacket(
                            ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM,
                            BlockPos.ZERO,
                            Direction.DOWN
                    ));
                    if (!autoBlocking.isCurrent("vanilla")) {
                        suspendedAttack = true;
                        return;
                    }
                }
                suspendedAttack = false;
                AttackEvent ev = new AttackEvent(entity);
                StandaloneEventAPI.getApi().call(ev);
                if (ev.canceled) return;
                mc.player.connection.send(new ServerboundAttackPacket(entity.getId()));
                InteractionHand hand = getHand();
                if (FloatClientNextgen.client.getViaVersionAccessor().isLegacySwing()) {
                    mc.player.swing(hand, mc.player.getItemInHand(hand).getAttackAnimation(), false);
                    mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
                }
                mc.player.attack(entity);
                if (!FloatClientNextgen.client.getViaVersionAccessor().isLegacySwing()) {
                    mc.player.swing(hand, mc.player.getItemInHand(hand).getAttackAnimation(), false);
                    mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
                }
                if (!autoBlocking.isCurrent("off") || mc.player.isUsingItem()) {
                    if (blockingHand != null) {
                        tryBlocking(target, blockingHand);
                    }
                }
                if (!mode.isCurrent("multi")) break;
            }
            attackTimer.reset();
        }

        if (!autoBlocking.isCurrent("off")) {
            InteractionHand hand = mc.player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.OFF_HAND : mc.player.getMainHandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.MAIN_HAND : null;
            if (hand == null) return;
            if (!mc.player.isUsingItem()) tryBlocking(null, hand);
            InteractionUtil.requestUsingItem(hand);
        }
    }

    private InteractionHand getHand() {
        assert mc.player != null;
        return !mc.player.getMainHandItem().isEmpty() || mc.player.getOffhandItem().isEmpty() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    private void tryBlocking(@Nullable Attackable target, @NotNull InteractionHand hand) {
        assert mc.player != null;
        if (target != null) {
            Entity entity = target.target();
            Vec3 location = target.hitVec().subtract(entity.getX(), entity.getY(), entity.getZ());
            mc.player.connection.send(new ServerboundInteractPacket(entity.getId(), hand, location, mc.player.isShiftKeyDown()));
            if (mc.player.interactOn(entity, hand, location) instanceof InteractionResult.Success success) {
                if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                    mc.player.swing(hand, mc.player.getItemInHand(hand).getInteractAnimation(), false);
                }
                return;
            }
        }
        InteractionUtil.useItem(RotationUtil.getCurrentRotation(), hand);
        InteractionUtil.requestUsingItem(hand);
    }

    private void sort(@NotNull LocalPlayer self, ArrayList<@NotNull Attackable> targets) {
        assert mc.player != null;
        int n = targets.size();
        if (n <= 1) {
            return;
        }

        record Entry(Attackable target, boolean inRange, double distSq, float fovScore, float health) {
        }

        Vec3 eye3 = self.getEyePosition();
        Vec2 eyeXz = new Vec2((float) eye3.x, (float) eye3.z);

        double maxRangeSq = range.getValue();
        maxRangeSq *= maxRangeSq;
        String mode = priority.getValue();
        boolean isDistance = "distance".equals(mode);
        boolean isFov = "fov".equals(mode);

        Vec2 lookXz = isFov ? new Vec2(0, 1).rotate(self.getYRot() * Mth.DEG_TO_RAD) : Vec2.ZERO;

        List<Entry> entries = new ArrayList<>(n);
        for (Attackable target : targets) {
            Vec3 hit3 = target.hitVec();

            double dx3 = hit3.x - eye3.x;
            double dy3 = hit3.y - eye3.y;
            double dz3 = hit3.z - eye3.z;
            double dSq3 = dx3 * dx3 + dy3 * dy3 + dz3 * dz3;
            boolean inRange = dSq3 <= maxRangeSq;

            float fovScore = 0.0f;
            float health = 0.0f;

            if (isFov) {
                Vec2 hitXz = new Vec2((float) hit3.x, (float) hit3.z);
                Vec2 deltaXz = hitXz.add(eyeXz.scale(-1));
                float horizLenSq = deltaXz.lengthSquared();

                if (horizLenSq > 1e-12) {
                    float dot = lookXz.dot(deltaXz);
                    fovScore = Math.copySign((dot * dot) / horizLenSq, dot);
                }
            } else if (!isDistance) {
                health = target.health();
            }

            entries.add(new Entry(target, inRange, dSq3, fovScore, health));
        }

        entries.sort((a, b) -> {
            if (a.inRange != b.inRange) {
                return a.inRange ? -1 : 1;
            }
            if (isDistance) {
                return Double.compare(a.distSq, b.distSq);
            }
            if (isFov) {
                return Float.compare(b.fovScore, a.fovScore);
            }
            return Float.compare(a.health, b.health);
        });

        targets.clear();
        for (Entry entry : entries) {
            targets.add(entry.target);
        }
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }
}
