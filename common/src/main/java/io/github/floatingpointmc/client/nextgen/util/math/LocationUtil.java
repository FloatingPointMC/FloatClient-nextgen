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

package io.github.floatingpointmc.client.nextgen.util.math;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceList;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.*;

@Log4j2
@UtilityClass
public class LocationUtil {
    private final Minecraft mc = Minecraft.getInstance();
    private boolean teleporting = false;
    private Vec3 lastDestination = null;

    static {
        StandaloneEventAPI.getApi().register(LocationUtil.class);
    }

    public void init() {
        log.info("Loaded teleport utilities.");
    }

    public @NotNull Vec3 closestVecTo(@NotNull Entity entity, @NotNull Vec3 from) {
        AABB aabb = entity.getBoundingBox();
        double x = Math.clamp(from.x, aabb.minX, aabb.maxX);
        double y = Math.clamp(from.y, aabb.minY, aabb.maxY);
        double z = Math.clamp(from.z, aabb.minZ, aabb.maxZ);
        return new Vec3(x, y, z);
    }

    public @NotNull ReferenceList<Vec3> findFlyingPath(@NotNull Vec3 from, @NotNull Vec3 to, double gap) {
        ReferenceList<Vec3> result = new ReferenceArrayList<>();
        Level level = Minecraft.getInstance().level;
        if (level == null) return result;

        BlockPos start = BlockPos.containing(from);
        if (hasCollision(level, start)) start = start.above();
        BlockPos end = BlockPos.containing(to);

        List<BlockPos> rawPath = findGridPath(level, start, end);
        if (rawPath.isEmpty()) return result;

        BlockPos anchor = rawPath.getFirst();
        result.add(Vec3.atBottomCenterOf(anchor));
        double gapSq = gap * gap;

        for (int i = 1; i < rawPath.size(); i++) {
            BlockPos curr = rawPath.get(i);
            if (anchor.distSqr(curr) > gapSq || !isBoxClear(level, anchor, curr)) {
                BlockPos prev = rawPath.get(i - 1);
                if (!prev.equals(anchor)) {
                    result.add(Vec3.atBottomCenterOf(prev));
                    anchor = prev;
                }
            }
        }

        BlockPos last = rawPath.getLast();
        if (!last.equals(anchor)) {
            result.add(Vec3.atBottomCenterOf(last));
        }
        return result;
    }

    private List<BlockPos> findGridPath(Level level, BlockPos start, BlockPos end) {
        record Node(BlockPos pos, double distSq, List<BlockPos> path) {}

        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::distSq));
        Set<BlockPos> visited = new HashSet<>();

        Node best = new Node(start, start.distSqr(end), List.of(start));
        open.add(best);
        visited.add(start);

        for (int iter = 0; iter < 1000 && !open.isEmpty(); iter++) {
            for (int batch = 0; batch < 4 && !open.isEmpty(); batch++) {
                Node cur = open.poll();
                for (Direction dir : Direction.values()) {
                    BlockPos next = cur.pos().relative(dir);
                    if (!visited.add(next) || !isValidPos(level, next)) continue;

                    double distSq = next.distSqr(end);
                    List<BlockPos> nextPath = new ArrayList<>(cur.path().size() + 1);
                    nextPath.addAll(cur.path());
                    nextPath.add(next);

                    if (next.equals(end) || distSq <= 9.0) {
                        return nextPath;
                    }

                    Node nextNode = new Node(next, distSq, nextPath);
                    open.add(nextNode);
                    if (distSq < best.distSq()) best = nextNode;
                }
            }
        }
        return best.path();
    }

    private boolean isBoxClear(Level level, BlockPos a, BlockPos b) {
        for (BlockPos pos : BlockPos.betweenClosed(a, b)) {
            if (!isValidPos(level, pos)) return false;
        }
        return true;
    }

    private boolean isValidPos(Level level, BlockPos pos) {
        return !hasCollision(level, pos) && !hasCollision(level, pos.above()) && isSafeBelow(level, pos.below());
    }

    private boolean hasCollision(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() && !(state.getBlock() instanceof LadderBlock);
    }

    private boolean isSafeBelow(Level level, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        return !(block instanceof FenceBlock) && !(block instanceof WallBlock);
    }

    public static void tryTeleport(Vec3 destination, TeleportMode mode) {
        assert mc.player != null;
        lastDestination = destination;
        if (mode == TeleportMode.HYPIXEL) {
            teleporting = true;
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.position().add(0, 0.15, 0), false, false));
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(mc.player.position().add(0, 0.06, 0), false, false));
        } else teleport(destination);
    }

    private static void teleport(Vec3 destination) {
        assert mc.player != null;
        ReferenceList<Vec3> flyingPath = findFlyingPath(mc.player.position(), destination, 5);
        flyingPath.forEach(v -> {
            assert mc.player != null;
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(v, false, false));
        });
        mc.player.setPos(destination);
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent event) {
        if (teleporting) {
            if (event.packet instanceof ClientboundPlayerPositionPacket) {
                mc.schedule(() -> {
                    teleporting = false;
                    teleport(lastDestination);
                });
            }
        }
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent event) {
        if (teleporting) {
            if (event.packet instanceof ServerboundMovePlayerPacket) {
                event.canceled = true;
            }
        }
    }

    public enum TeleportMode {
        VANILLA,
        HYPIXEL
    }
}
