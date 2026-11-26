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

import io.github.floatingpointmc.client.nextgen.event.impl.entity.EntityTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.util.container.Rotation;
import io.github.floatingpointmc.client.nextgen.util.math.RotationUtil;
import io.github.floatingpointmc.client.nextgen.util.world.BlockUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class Scaffold extends Module {
    private static final Direction[] SEARCH_DIRECTIONS = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP
    };
    private final CheckBox down = new CheckBox("down", false);
    private final CheckBox rotation = new CheckBox("rotation", true);
    private final ArrayDeque<Target> placements = new ArrayDeque<>();
    private @Nullable BlockPos pathStart;
    private @Nullable BlockState pathBlock;
    private @Nullable InteractionHand pathHand;
    private @Nullable Rotation sentRotation;
    private boolean pathRotation;

    public Scaffold() {
        super("scaffold", Category.WORLD);
        addArguments(down, rotation);
    }

    @EventHandler
    public void onEntityTicked(EntityTickedEvent e) {
        sentRotation = null;
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.player.isSpectator()
                || mc.player.isHandsBusy()) {
            clearPath();
            return;
        }
        BlockPos under = mc.player.blockPosition().below();
        if (mc.player.onGround() && down.getValue() && mc.options.keyShift.isDown()) under = under.below();
        if (!BlockUtil.isBlockReplaceable(under)) {
            clearPath();
            return;
        }
        InteractionHand hand = findBlockHand();
        if (hand == null) {
            clearPath();
            return;
        }
        BlockState block = ((BlockItem) mc.player.getItemInHand(hand).getItem()).getBlock().defaultBlockState();
        if (!Objects.equals(under, pathStart) || block != pathBlock || hand != pathHand || pathRotation != rotation.getValue()) {
            clearPath();
        }
        if (placements.isEmpty()) {
            pathStart = under;
            pathBlock = block;
            pathHand = hand;
            pathRotation = rotation.getValue();
            buildPath(under);
        }
        Target target = placements.peekFirst();
        if (target != null && rotation.getValue()
                && missesTarget(target, RotationUtil.getCurrentRotation())) {
            if (missesTarget(target, target.rotation())) {
                clearPath();
                return;
            }
            RotationUtil.setCurrentRotation(target.rotation());
        }
    }

    private void buildPath(BlockPos start) {
        placements.clear();
        Rotation view = RotationUtil.getCurrentRotation();
        ArrayDeque<SearchNode> deque = new ArrayDeque<>();
        HashMap<BlockPos, SearchNode> best = new HashMap<>();
        SearchNode root = new SearchNode(start, null, null, 0, 0, "");
        best.put(start, root);
        deque.add(root);
        SearchNode endpoint = null;
        while (!deque.isEmpty()) {
            SearchNode node = deque.removeFirst();
            if (best.get(node.pos()) != node) continue;
            if (endpoint != null && node.cost() > endpoint.cost()) continue;
            if (!BlockUtil.isBlockReplaceable(node.pos())) {
                if ((endpoint == null || compareEndpoints(node, endpoint, start) < 0) && isPathLegal(node)) endpoint = node;
                continue;
            }
            for (int i = 0; i < SEARCH_DIRECTIONS.length; i++) {
                Direction direction = SEARCH_DIRECTIONS[i];
                BlockPos support = node.pos().relative(direction);
                // The attachment face follows directly from the adjacent support.
                Target target = createTarget(node.pos(), support, direction.getOpposite(), view);
                if (target == null) continue;
                int weight = rotation.getValue() && target.rotation().equals(view) ? 0 : 1;
                SearchNode next = new SearchNode(support, node, target, node.cost() + weight,
                        node.steps() + 1, node.order() + i);
                SearchNode previous = best.get(support);
                if (previous != null && comparePaths(next, previous) >= 0) continue;
                best.put(support, next);
                if (weight == 0) deque.addFirst(next);
                else deque.addLast(next);
            }
        }
        // Search starts at the missing floor. Placement starts at the existing support;
        // each parent target then attaches to the block placed immediately before it.
        for (SearchNode node = endpoint; node != null && node.parent() != null; node = node.parent()) {
            assert node.target() != null;
            placements.addLast(node.target());
        }
    }

    private boolean isPathLegal(SearchNode endpoint) {
        assert mc.level != null && pathBlock != null;
        HashMap<BlockPos, BlockState> blocks = new HashMap<>();
        BlockGetter level = new SearchLevel(mc.level, blocks);
        for (SearchNode node = endpoint; node.parent() != null; node = node.parent()) {
            Target target = node.target();
            assert target != null;
            if (!matches(raycast(level, target.rotation()),
                    target.pos().relative(target.direction().getOpposite()), target.direction())) return false;
            blocks.put(target.pos(), pathBlock);
        }
        return true;
    }

    private static int comparePaths(SearchNode first, SearchNode second) {
        int cost = Integer.compare(first.cost(), second.cost());
        if (cost != 0) return cost;
        // A shorter equal-cost parent chain prevents cycles made of zero-weight edges.
        int steps = Integer.compare(first.steps(), second.steps());
        return steps != 0 ? steps : first.order().compareTo(second.order());
    }

    private static int compareEndpoints(SearchNode first, SearchNode second, BlockPos start) {
        int cost = Integer.compare(first.cost(), second.cost());
        if (cost != 0) return cost;
        int distance = Integer.compare(first.pos().distManhattan(start), second.pos().distManhattan(start));
        return distance != 0 ? distance : first.order().compareTo(second.order());
    }

    private @Nullable Target createTarget(BlockPos pos, BlockPos support, Direction face, Rotation view) {
        assert mc.level != null && mc.player != null && pathBlock != null;
        if (mc.level.isOutsideBuildHeight(pos) || mc.level.isOutsideBuildHeight(support)
                || !mc.level.getWorldBorder().isWithinBounds(pos)
                || !mc.level.getChunkSource().hasChunk(support.getX() >> 4, support.getZ() >> 4)
                || !mc.level.isUnobstructed(pathBlock, pos, CollisionContext.of(mc.player))) return null;
        boolean planned = BlockUtil.isBlockReplaceable(support);
        BlockGetter level = planned ? new SearchLevel(mc.level, Map.of(support, pathBlock)) : mc.level;
        var shape = level.getBlockState(support).getShape(level, support);
        if (shape.isEmpty()) return null;
        AABB bounds = shape.bounds();
        Vec3 center = bounds.getCenter();
        Vec3 hitVec = new Vec3(
                face.getStepX() == 0 ? center.x : face.getStepX() > 0 ? bounds.maxX : bounds.minX,
                face.getStepY() == 0 ? center.y : face.getStepY() > 0 ? bounds.maxY : bounds.minY,
                face.getStepZ() == 0 ? center.z : face.getStepZ() > 0 ? bounds.maxZ : bounds.minZ
        ).add(support.getX(), support.getY(), support.getZ());
        if (rotation.getValue()) {
            BlockHitResult direct = raycast(level, view);
            if (matches(direct, support, face)) {
                return new Target(pos, face, direct.getLocation(), view);
            }
        }
        if (!isDistanceLegal(hitVec)) return null;
        Rotation aim = RotationUtil.getRotationWithOffset(RotationUtil.getRotationOffsetToVec(hitVec));
        BlockHitResult aimed = raycast(level, aim);
        if (!matches(aimed, support, face)) return null;
        return new Target(pos, face, aimed.getLocation(), aim);
    }

    private BlockHitResult raycast(BlockGetter level, Rotation view) {
        assert mc.player != null;
        Vec3 eye = mc.player.getEyePosition();
        return level.clip(new ClipContext(eye, eye.add(Vec3.directionFromRotation(view.pitch(), view.yaw()).scale(6)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
    }

    private boolean matches(BlockHitResult hit, BlockPos support, Direction face) {
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support)
                && hit.getDirection() == face && !hit.isInside() && isDistanceLegal(hit.getLocation());
    }

    private boolean missesTarget(Target target, Rotation view) {
        assert mc.level != null;
        return !matches(raycast(mc.level, view), target.pos().relative(target.direction().getOpposite()), target.direction());
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || sentRotation == null || pathHand == null) return;
        while (!placements.isEmpty()) {
            Target target = placements.peekFirst();
            BlockPos support = target.pos().relative(target.direction().getOpposite());
            if (!isDistanceLegal(target.hitVec()) || BlockUtil.isBlockReplaceable(support)
                    || !BlockUtil.isBlockReplaceable(target.pos()) || pathHand != findBlockHand()
                    || !(mc.player.getItemInHand(pathHand).getItem() instanceof BlockItem item)
                    || item.getBlock().defaultBlockState() != pathBlock) {
                clearPath();
                return;
            }
            if (rotation.getValue() && missesTarget(target, sentRotation)) return;
            // All placement data is retained from the search. Raycasts here only validate it.
            BlockHitResult hit = new BlockHitResult(target.hitVec(), target.direction(), support, false);
            var result = mc.gameMode.useItemOn(mc.player, pathHand, hit);
            if (!result.consumesAction() || BlockUtil.isBlockReplaceable(target.pos())) {
                clearPath();
                return;
            }
            mc.player.swing(pathHand, mc.player.getItemInHand(pathHand).getAttackAnimation(), false);
            placements.removeFirst();
        }
    }

    private @Nullable InteractionHand findBlockHand() {
        assert mc.player != null && mc.level != null;
        for (InteractionHand hand : InteractionHand.values()) {
            var stack = mc.player.getItemInHand(hand);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item) || BlockUtil.PROHIBITED.contains(item.getBlock())) continue;
            // Full blocks give future supports the same shape during search and execution.
            if (item.getBlock().defaultBlockState().isCollisionShapeFullBlock(mc.level, mc.player.blockPosition())) return hand;
        }
        return null;
    }

    @Override
    protected void onDisable() {
        clearPath();
    }

    private void clearPath() {
        placements.clear();
        pathStart = null;
        pathBlock = null;
        pathHand = null;
        sentRotation = null;
    }

    private record SearchNode(BlockPos pos, @Nullable SearchNode parent, @Nullable Target target,
                              int cost, int steps, String order) {
    }

    // A read-only hypothetical support: vanilla clipping is reused without mutating the world.
    private record SearchLevel(BlockGetter delegate, Map<BlockPos, BlockState> blocks) implements BlockGetter {
        @Override
        public @Nullable BlockEntity getBlockEntity(@NotNull BlockPos pos) {
            return blocks.containsKey(pos) ? null : delegate.getBlockEntity(pos);
        }

        @Override
        public @NotNull BlockState getBlockState(@NotNull BlockPos pos) {
            BlockState block = blocks.get(pos);
            return block != null ? block : delegate.getBlockState(pos);
        }

        @Override
        public @NotNull FluidState getFluidState(@NotNull BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return delegate.getHeight();
        }

        @Override
        public int getMinY() {
            return delegate.getMinY();
        }
    }

    private boolean isDistanceLegal(Vec3 vec) {
        assert mc.player != null;
        return mc.player.getEyePosition().distanceToSqr(vec) <= 36;
    }

    private record Target(@NotNull BlockPos pos, @NotNull Direction direction, @NotNull Vec3 hitVec,
                          @NotNull Rotation rotation) {
    }
}
