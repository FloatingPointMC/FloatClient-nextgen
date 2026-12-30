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

package io.github.floatingpointmc.client.nextgen.module.impl.world;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyboardInputEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.client.nextgen.util.player.SprintUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.floatingpointmc.client.nextgen.util.world.RayTraceUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class Scaffold extends Module {
    private static final double[] FACE_OFFSETS = {0.5, 0.4, 0.6, 0.3, 0.7, 0.2, 0.8, 0.1, 0.9};
    private static final int MAX_RAY_TRACES_PER_BUILD = 100;
    private final SelectionList rotation = new SelectionList("rotation", "direct", "off", "direct", "rounded"/*, "reversed"*/);
    private final CheckBox keepRotation = new CheckBox("keeprotation", false, () -> !rotation.isCurrent("off"));
    private final CheckBox raytrace = new CheckBox("raytrace", false, () -> !rotation.isCurrent("off"));
    private final CheckBox down = new CheckBox("down", false, () -> !raytrace.getValue());
    private final CheckBox slow = new CheckBox("slow", false, down::getValue);
    private final CheckBox tower = new CheckBox("tower", false);
    private final CheckBox towerMove = new CheckBox("towermove", false, tower::getValue);
    private final SelectionList picker = new SelectionList("picker", "spoof", "off", "spoof", "switch");
    private final SelectionList pickFromInventory = new SelectionList("pickfrominventory", "silent", () -> !picker.isCurrent("off"), "off", "silent", "invonly");
    private final CheckBox swing = new CheckBox("swing", true);
    private final ArrayList<Target> placements = new ArrayList<>();
    private int oldSlot;
    private Rotation targetRotation;
    private boolean shouldDown;

    public Scaffold() {
        super("scaffold", Category.WORLD);
        addArguments(rotation, keepRotation, raytrace, down, slow, tower, towerMove, picker, pickFromInventory, swing);
    }

    @Override
    protected void onEnable() {
        assert mc.player != null;
        targetRotation = null;
        oldSlot = mc.player.getInventory().getSelectedSlot();
        if (keepRotation.getValue()) {
            if (mc.player.onGround()) {
                targetRotation = new Rotation(RotationUtil.getCurrentRotation().yaw(), 90);
            }
        }
    }


    @Override
    protected void onDisable() {
        assert mc.player != null;
        placements.clear();
        mc.player.getInventory().setSelectedSlot(oldSlot);
    }

    @EventHandler
    public void onKeyboardInput(KeyboardInputEvent e) {
        if (down.getValue()) {
            shouldDown = e.keyPresses.shift();
            e.keyPresses = new Input(e.keyPresses.forward(), e.keyPresses.backward(), e.keyPresses.left(), e.keyPresses.right(), e.keyPresses.jump(), false, e.keyPresses.sprint());
        } else shouldDown = false;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.options.keyShift.isDown() && down.getValue() && slow.getValue()) SprintUtil.requestStopSprinting();
    }

    @EventHandler
    public void onEntityTicked(PlayerTickedEvent e) {
        if (mc.player == null || mc.level == null) return;
        if (keepRotation.getValue() && targetRotation != null) {
            RotationUtil.setCurrentRotation(targetRotation, 4);
        }
        if (mc.gameMode == null || mc.player.isSpectator()
                || mc.player.isHandsBusy()) {
            placements.clear();
            return;
        }
        int slot = InventoryUtil.isInvalidBlock(mc.player.getInventory().getSelectedItem()) ? InventoryUtil.findBlockSlot() : mc.player.getInventory().getSelectedSlot();
        if (slot == -1) return;
        switch (picker.getValue()) {
            case "off" -> {
                if (slot != mc.player.getInventory().getSelectedSlot() && slot != 40) return;
            }
            case "spoof", "switch" -> {
                if (slot >= 9 && slot != 40) {
                    if (pickFromInventory.isCurrent("silent")) {
                        int freeSlot = InventoryUtil.findFreeHotbarSlot();
                        mc.player.sendOpenInventory();
                        InventoryUtil.click(0, slot, freeSlot, ContainerInput.SWAP);
                        mc.player.connection.send(new ServerboundContainerClosePacket(0));
                        slot = freeSlot;
                    } else if (pickFromInventory.isCurrent("invonly") && mc.gui.screen() instanceof AbstractContainerScreen<?>) {
                        int freeSlot = InventoryUtil.findFreeHotbarSlot();
                        mc.gameMode.handleContainerInput(0, slot, freeSlot, ContainerInput.SWAP, mc.player);
                        slot = freeSlot;
                    } else return;
                }
            }
        }
        if (mc.player.input.keyPresses.jump() && tower.getValue()) {
            if (towerMove.getValue() || !PlayerUtil.isMoving()) {
                if (PlayerUtil.touchGround(0.76) && !PlayerUtil.touchGround(0.75) && mc.player.getDeltaMovement().get(Direction.Axis.Y) > 0.23 && mc.player.getDeltaMovement().get(Direction.Axis.Y) < 0.25) {
                    mc.player.setDeltaMovement(mc.player.getDeltaMovement().with(Direction.Axis.Y, Math.round(mc.player.getY()) - mc.player.getY()));
                }
                if (PlayerUtil.touchGround(1e-4)) {
                    mc.player.setDeltaMovement(mc.player.getDeltaMovement().with(Direction.Axis.Y, PlayerUtil.getJumpPower(1)));
                } else if (Math.round(mc.player.getY()) - mc.player.getY() <= 1e-4 && mc.player.getY() - Math.round(mc.player.getY()) <= 1.0E-4) {
                    mc.player.setDeltaMovement(mc.player.getDeltaMovement().with(Direction.Axis.Y, 0));
                }
            }
        }
        BlockPos under = mc.player.blockPosition().below();
        if (shouldDown) {
            if (mc.player.onGround()) under = under.below();
        }
        if (!BlockUtil.isBlockReplaceable(under)) {
            placements.clear();
            return;
        }
        int oldSlot = mc.player.getInventory().getSelectedSlot();
        ItemStack heldItem = mc.player.getInventory().getItem(slot);
        InteractionHand hand = slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (!(heldItem.getItem() instanceof BlockItem item)) {
            placements.clear();
            return;
        }
        SearchContext ctx = new SearchContext(heldItem, hand, item, under);
        buildPath(under, ctx);
        if (placements.isEmpty()) {
            return;
        }
        targetRotation = RotationUtil.getRotationWithOffset(RotationUtil.wrap(RotationUtil.getRotationOffsetToVec(placements.getFirst().hitVec), 180));
        switch (rotation.getValue()) {
            case "rounded" ->
                    targetRotation = new Rotation(Math.round(targetRotation.yaw() / 45) * 45, targetRotation.pitch());
            case "reversed" ->
                    targetRotation = RotationUtil.wrap(new Rotation(mc.player.getYRot() - 180 - RotationUtil.getCurrentRotation().yaw(), targetRotation.pitch()), 180);
        }
        if (!rotation.isCurrent("off")) {
            RotationUtil.setCurrentRotation(targetRotation, 4);
        }
        switch (picker.getValue()) {
            case "spoof" -> {
                if (slot != oldSlot && slot != 40) {
                    mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
                }
            }
            case "switch" -> mc.player.getInventory().setSelectedSlot(slot);
        }
        for (Target target : placements) {
            if (!rotation.isCurrent("off") && raytrace.getValue()) {
                HitResult result = RayTraceUtil.rayTrace(targetRotation, 4.5);
                if (!(result instanceof BlockHitResult blockHit)) {
                    break;
                }
                if (!blockHit.getBlockPos().equals(target.pos) || !blockHit.getDirection().equals(target.direction)) {
                    break;
                }
                target = target.reVec(blockHit.getLocation());
            }
            BlockPos destination = target.pos.relative(target.direction);
            if (!BlockUtil.isBlockReplaceable(destination) || !ctx.canPlaceAt(destination, target.generateBlockHitResult())) break;
            int oldCount = heldItem.getCount();
            mc.gameMode.useItemOn(mc.player, hand, target.generateBlockHitResult());
            if (!heldItem.isEmpty() && !mc.player.getCooldowns().isOnCooldown(heldItem)) {
                UseOnContext context = new UseOnContext(mc.level, mc.player, hand, heldItem, target.generateBlockHitResult());
                InteractionResult result;
                if (mc.player.hasInfiniteMaterials()) {
                    int count = heldItem.getCount();
                    heldItem.useOn(context);
                    heldItem.setCount(count);
                } else {
                    result = heldItem.useOn(context);
                    if (result instanceof InteractionResult.Success success) {
                        int finalSlot = slot;
                        ItemStack resultItemStack = Objects.requireNonNullElseGet(success.heldItemTransformedTo(), () -> {
                            assert mc.player != null;
                            return mc.player.getInventory().getItem(finalSlot);
                        });
                        if (resultItemStack != heldItem) {
                            mc.player.getInventory().setItem(slot, resultItemStack);
                        }
                    }
                }
            }
            if (swing.getValue()) {
                mc.player.swing(InteractionHand.MAIN_HAND, heldItem.getInteractAnimation(), false);
                if (!heldItem.isEmpty() && (heldItem.getCount() != oldCount || mc.player.hasInfiniteMaterials())) {
                    mc.player.itemUsed(hand);
                }
            }
            FloatClientNextgen.client.getViaVersionAccessor().sendUsingSwingPacket();
        }
        if (picker.isCurrent("spoof")) {
            if (slot != oldSlot && slot != 40) {
                mc.player.connection.send(new ServerboundSetCarriedItemPacket(oldSlot));
            }
        }
    }

    private void buildPath(BlockPos start, SearchContext ctx) {
        assert mc.player != null;
        placements.clear();
        if (!ctx.canVisit(start)) return;

        ArrayList<Direction> searchDirections = new ArrayList<>(List.of(
                Direction.NORTH, Direction.EAST, Direction.SOUTH,
                Direction.WEST, Direction.DOWN
        ));
        ArrayList<Direction> placeDirections = new ArrayList<>(List.of(
                Direction.NORTH, Direction.EAST, Direction.SOUTH,
                Direction.WEST, Direction.UP
        ));
        if (down.getValue()) {
            searchDirections.addFirst(Direction.UP);
            placeDirections.addFirst(Direction.DOWN);
        }
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        HashSet<BlockPos> visited = new HashSet<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            if (ctx.bestWeight == 0 || ctx.rayTraceCount >= MAX_RAY_TRACES_PER_BUILD) {
                break;
            }
            BlockPos current = queue.poll();
            if (!BlockUtil.isBlockReplaceable(current)) {
                List<List<PlacementStep>> chains = new ArrayList<>();
                Set<BlockPos> pathVisited = new HashSet<>();
                pathVisited.add(current);
                int minDepth = Math.max(1, current.distManhattan(start));
                for (int depth = minDepth; depth <= 5 && chains.size() < 5; depth += 2) {
                    collectChainsToStart(current, start, placeDirections, depth, pathVisited, new ArrayList<>(), chains, ctx);
                }

                for (List<PlacementStep> chain : chains) {
                    if (ctx.bestWeight == 0 || ctx.rayTraceCount >= MAX_RAY_TRACES_PER_BUILD) {
                        break;
                    }
                    evaluateChain(chain, ctx.stack.getCount(), ctx);
                }
            } else if (ctx.canVisit(current)) {
                for (Direction dir : searchDirections) {
                    BlockPos pos = current.relative(dir);
                    if (pos.distManhattan(start) > 5) continue;
                    if (visited.contains(pos)) continue;
                    queue.add(pos);
                    visited.add(pos);
                }
            }
        }

        if (ctx.bestTargets != null) {
            placements.addAll(ctx.bestTargets);
        }
    }

    private void collectChainsToStart(
            BlockPos currentPos,
            BlockPos start,
            List<Direction> dirs,
            int targetDepth,
            Set<BlockPos> pathVisited,
            List<PlacementStep> currentChain,
            List<List<PlacementStep>> outChains,
            SearchContext ctx
    ) {
        int remaining = targetDepth - currentChain.size();
        if (outChains.size() >= 5 || remaining <= 0) {
            return;
        }
        boolean allowDown = down.getValue();

        for (Direction dir : dirs) {
            BlockPos nextPos = currentPos.relative(dir);
            if (!allowDown && nextPos.getY() > start.getY()) {
                continue;
            }
            int dist = nextPos.distManhattan(start);
            if (dist > remaining - 1 || (dist == 0 && remaining > 1)) {
                continue;
            }
            if (pathVisited.contains(nextPos) || !BlockUtil.isBlockReplaceable(nextPos) || !ctx.canVisit(nextPos)) {
                continue;
            }

            if (!ctx.fullCube && (rotation.isCurrent("off") || !raytrace.getValue())
                    && !ctx.canPlace(nextPos, getFaceCenter(currentPos, dir), dir)) continue;
            currentChain.add(new PlacementStep(nextPos, currentPos, dir));
            pathVisited.add(nextPos);

            if (dist == 0) {
                outChains.add(new ArrayList<>(currentChain));
            } else {
                collectChainsToStart(nextPos, start, dirs, targetDepth, pathVisited, currentChain, outChains, ctx);
            }

            pathVisited.remove(nextPos);
            currentChain.removeLast();
            if (outChains.size() >= 5) {
                return;
            }
        }
    }

    private void evaluateChain(List<PlacementStep> chain, int consecutive, SearchContext ctx) {
        if (chain.isEmpty() || mc.player == null) {
            return;
        }

        Vec3 eyePos = mc.player.getEyePosition();
        dfsTraceToStart(
                chain,
                0,
                consecutive,
                eyePos,
                null,
                0,
                0,
                new HashSet<>(),
                new ArrayList<>(chain.size()),
                ctx
        );
    }

    private HitResult cachedRayTrace(Rotation rot, SearchContext ctx) {
        long key = (((long) Float.floatToIntBits(rot.yaw())) << 32) ^ (Float.floatToIntBits(rot.pitch()) & 0xffffffffL);
        if (ctx.rayCache.containsKey(key)) return ctx.rayCache.get(key);
        if (ctx.rayTraceCount >= MAX_RAY_TRACES_PER_BUILD) {
            return null;
        }
        ctx.rayTraceCount++;
        HitResult res = RayTraceUtil.rayTrace(rot, 4.5);
        ctx.rayCache.put(key, res);
        return res;
    }

    private Vec3 checkRayPassesTarget(
            Rotation rot,
            BlockPos supportPos,
            Direction face,
            BlockPos expectedAirPos,
            Vec3 eyePos,
            SearchContext ctx
    ) {
        if (!supportPos.relative(face).equals(expectedAirPos)) {
            return null;
        }

        Vec3 center = Vec3.atCenterOf(supportPos);
        if (eyePos.distanceToSqr(center) > 25) {
            return null;
        }
        Rotation approxRot = RotationUtil.getRotationToVec(center);
        float dyaw = Math.abs(((approxRot.yaw() - rot.yaw() + 540f) % 360f) - 180f);
        float dpitch = Math.abs(approxRot.pitch() - rot.pitch());
        if (dyaw > 35f || dpitch > 35f) {
            return null;
        }

        HitResult hitResult = cachedRayTrace(rot, ctx);
        if (!(hitResult instanceof BlockHitResult blockHit)) {
            return null;
        }
        if (!blockHit.getBlockPos().equals(supportPos) || blockHit.getDirection() != face) {
            return null;
        }

        Vec3 hitVec = blockHit.getLocation();
        if (eyePos.distanceToSqr(hitVec) > 25 || isFaceNotFacingEye(hitVec, face, eyePos)) {
            return null;
        }
        return hitVec;
    }

    private Vec3 getFaceCenter(BlockPos supportPos, Direction dir) {
        double bx = supportPos.getX();
        double by = supportPos.getY();
        double bz = supportPos.getZ();

        return switch (dir) {
            case UP -> new Vec3(bx + 0.5, by + 1.0, bz + 0.5);
            case DOWN -> new Vec3(bx + 0.5, by, bz + 0.5);
            case NORTH -> new Vec3(bx + 0.5, by + 0.5, bz);
            case SOUTH -> new Vec3(bx + 0.5, by + 0.5, bz + 1.0);
            case WEST -> new Vec3(bx, by + 0.5, bz + 0.5);
            case EAST -> new Vec3(bx + 1.0, by + 0.5, bz + 0.5);
        };
    }

    private void dfsTraceToStart(
            List<PlacementStep> chain,
            int stepIndex,
            int consecutive,
            Vec3 eyePos,
            Rotation currentRot,
            int currentWeight,
            int placedCount,
            Set<BlockPos> virtualPlaced,
            List<Target> currentTargets,
            SearchContext ctx
    ) {
        boolean rotationOff = rotation.isCurrent("off");
        int nextPlacedCount = placedCount + 1;

        if (rotationOff) {
            if (nextPlacedCount >= ctx.bestPlace) {
                return;
            }
        } else {
            if (currentWeight > ctx.bestWeight || ctx.rayTraceCount >= MAX_RAY_TRACES_PER_BUILD) {
                return;
            }
        }

        if (stepIndex == chain.size()) {
            if (currentWeight < ctx.bestWeight || (currentWeight == ctx.bestWeight && placedCount < ctx.bestPlace)) {
                ctx.bestWeight = currentWeight;
                ctx.bestTargets = new ArrayList<>(currentTargets);
                ctx.bestPlace = placedCount;
            }
            return;
        }

        PlacementStep step = chain.get(stepIndex);

        if (rotationOff) {
            Vec3 center = getFaceCenter(step.supportPos, step.dir);
            if (eyePos.distanceToSqr(center) > 25) {
                return;
            }

            currentTargets.add(new Target(step.supportPos, center, step.dir));
            virtualPlaced.add(step.airPos);

            dfsTraceToStart(
                    chain,
                    stepIndex + 1,
                    consecutive,
                    eyePos,
                    null,
                    currentWeight + 1,
                    nextPlacedCount,
                    virtualPlaced,
                    currentTargets,
                    ctx
            );

            virtualPlaced.remove(step.airPos);
            currentTargets.removeLast();
            return;
        }

        if (!raytrace.getValue()) {
            Vec3 center = getFaceCenter(step.supportPos, step.dir);
            if (eyePos.distanceToSqr(center) > 25) {
                return;
            }

            boolean rayHit = false;
            if (stepIndex > 0 && currentRot != null && placedCount < consecutive) {
                rayHit = checkRayPassesTarget(currentRot, step.supportPos, step.dir, step.airPos, eyePos, ctx) != null;
            }

            int edgeWeight = (stepIndex == 0 || rayHit) ? 0 : 1;
            int nextWeight = currentWeight + edgeWeight;
            if (nextWeight > ctx.bestWeight) {
                return;
            }

            Rotation nextRot = rayHit ? currentRot : RotationUtil.getRotationToVec(center);
            currentTargets.add(new Target(step.supportPos, center, step.dir));
            virtualPlaced.add(step.airPos);

            dfsTraceToStart(
                    chain,
                    stepIndex + 1,
                    consecutive,
                    eyePos,
                    nextRot,
                    nextWeight,
                    nextPlacedCount,
                    virtualPlaced,
                    currentTargets,
                    ctx
            );

            virtualPlaced.remove(step.airPos);
            currentTargets.removeLast();
            return;
        }

        if (stepIndex > 0 && currentRot != null && placedCount < consecutive) {
            Vec3 directHit = checkRayPassesTarget(
                    currentRot,
                    step.supportPos,
                    step.dir,
                    step.airPos,
                    eyePos,
                    ctx
            );
            if (directHit != null && ctx.canPlace(step.airPos, directHit, step.dir)) {
                currentTargets.add(new Target(step.supportPos, directHit, step.dir));
                virtualPlaced.add(step.airPos);

                dfsTraceToStart(
                        chain,
                        stepIndex + 1,
                        consecutive,
                        eyePos,
                        currentRot,
                        currentWeight,
                        nextPlacedCount,
                        virtualPlaced,
                        currentTargets,
                        ctx
                );

                virtualPlaced.remove(step.airPos);
                currentTargets.removeLast();

                if (ctx.bestWeight == 0) {
                    return;
                }
            }
        }

        int nextWeight = stepIndex == 0 ? currentWeight : currentWeight + 1;

        if (nextWeight > ctx.bestWeight || (nextWeight == ctx.bestWeight && chain.size() >= ctx.bestPlace)) return;

        for (Vec3 pt : enumerateFacePoints(step.supportPos, step.dir)) {
            if (ctx.rayTraceCount >= MAX_RAY_TRACES_PER_BUILD) {
                return;
            }
            if (eyePos.distanceToSqr(pt) > 25) {
                continue;
            }
            if (isFaceNotFacingEye(pt, step.dir, eyePos) || !ctx.canPlace(step.airPos, pt, step.dir)) {
                continue;
            }

            Rotation nextRot = RotationUtil.getRotationToVec(pt);
            currentTargets.add(new Target(step.supportPos, pt, step.dir));
            virtualPlaced.add(step.airPos);

            dfsTraceToStart(
                    chain,
                    stepIndex + 1,
                    consecutive,
                    eyePos,
                    nextRot,
                    nextWeight,
                    nextPlacedCount,
                    virtualPlaced,
                    currentTargets,
                    ctx
            );

            virtualPlaced.remove(step.airPos);
            currentTargets.removeLast();

            if (ctx.bestWeight == 0) {
                return;
            }
        }
    }

    private List<Vec3> enumerateFacePoints(BlockPos supportPos, Direction dir) {
        List<Vec3> points = new ArrayList<>(FACE_OFFSETS.length * FACE_OFFSETS.length);
        double bx = supportPos.getX();
        double by = supportPos.getY();
        double bz = supportPos.getZ();

        switch (dir) {
            case UP, DOWN -> {
                double y = (dir == Direction.UP) ? by + 1.0 : by;
                for (double ox : FACE_OFFSETS) {
                    for (double oz : FACE_OFFSETS) {
                        points.add(new Vec3(bx + ox, y, bz + oz));
                    }
                }
            }
            case NORTH, SOUTH -> {
                double z = (dir == Direction.SOUTH) ? bz + 1.0 : bz;
                for (double ox : FACE_OFFSETS) {
                    for (double oy : FACE_OFFSETS) {
                        points.add(new Vec3(bx + ox, by + oy, z));
                    }
                }
            }
            case WEST, EAST -> {
                double x = (dir == Direction.EAST) ? bx + 1.0 : bx;
                for (double oy : FACE_OFFSETS) {
                    for (double oz : FACE_OFFSETS) {
                        points.add(new Vec3(x, by + oy, bz + oz));
                    }
                }
            }
        }
        return points;
    }

    private boolean isFaceNotFacingEye(Vec3 hitVec, Direction face, Vec3 eyePos) {
        if (!raytrace.getValue()) return false;
        Vec3 normal = Vec3.atLowerCornerOf(face.getStep());
        return normal.dot(eyePos.subtract(hitVec)) <= 0.0;
    }

    private static class SearchContext {
        private int bestWeight, bestPlace;
        private @Nullable List<Target> bestTargets;
        private int rayTraceCount;
        private final @NotNull Map<Long, HitResult> rayCache = new HashMap<>();

        private final ItemStack stack;
        private final InteractionHand hand;
        private final BlockItem item;
        private final CollisionContext collision;
        private final boolean fullCube;
        private final Map<BlockPos, Boolean> unobstructed = new HashMap<>();

        private SearchContext(ItemStack stack, InteractionHand hand, BlockItem item, BlockPos start) {
            assert mc.level != null && mc.player != null;
            this.stack = stack;
            this.hand = hand;
            this.item = item;
            collision = CollisionContext.placementContext(mc.player);
            fullCube = item.getBlock().getStateDefinition().getPossibleStates().stream()
                    .allMatch(state -> state.isCollisionShapeFullBlock(mc.level, start));
            bestWeight = Integer.MAX_VALUE;
            bestPlace = Integer.MAX_VALUE;
        }

        private boolean canVisit(BlockPos pos) {
            assert mc.level != null;
            return unobstructed.computeIfAbsent(pos, p -> {
                var block = item.getBlock();
                if (mc.level.isUnobstructed(block.defaultBlockState(), p, collision)) return true;
                // Keep partial blocks in the search if a different orientation could fit.
                return !fullCube && block.getStateDefinition().getPossibleStates().stream()
                        .anyMatch(state -> mc.level.isUnobstructed(state, p, collision));
            });
        }

        private boolean canPlace(BlockPos pos, Vec3 hit, Direction face) {
            if (fullCube) return canVisit(pos);
            // Target the replaceable cell directly since intermediate supports are still virtual.
            return canPlaceAt(pos, new BlockHitResult(hit, face, pos, false));
        }

        private boolean canPlaceAt(BlockPos pos, BlockHitResult result) {
            assert mc.level != null && mc.player != null;
            BlockState state = item.getBlock().getStateForPlacement(new BlockPlaceContext(mc.player, hand, stack, result));
            return state != null && mc.level.isUnobstructed(state, pos, collision);
        }
    }

    private record PlacementStep(@NotNull BlockPos airPos, @NotNull BlockPos supportPos, @NotNull Direction dir) {
    }

    private record Target(@NotNull BlockPos pos, @NotNull Vec3 hitVec, @NotNull Direction direction) {
        private BlockHitResult generateBlockHitResult() {
            return new BlockHitResult(hitVec, direction, pos, false);
        }

        private @NotNull Target reVec(@NotNull Vec3 hitVec) {
            return new Target(pos, hitVec, direction);
        }
    }
}
