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

package io.github.floatingpointmc.client.nextgen.viaversion;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_8;
import io.github.floatingpointmc.client.nextgen.event.impl.player.StepEvent;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.NoSlow;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.viaversion.viaversion.api.protocol.version.ProtocolVersion.*;

public class FullAccessor implements ViaVersionSupport {
    private static final String AUTO_ID = "__auto__";
    private final @NotNull Supplier<@NotNull ProtocolVersion> clientVersion;
    private final @NotNull Supplier<@Nullable UserConnection> userConnection;
    private final @NotNull Consumer<ProtocolVersion> setClientVersion;
    private final @NotNull Supplier<@Nullable ProtocolVersion> autoDetectVersion;
    private final @Nullable Consumer<Screen> openSettings;
    private final @NotNull String modName;
    private final @NotNull String modrinthUrl;

    public FullAccessor(@NotNull Supplier<@NotNull ProtocolVersion> clientVersion,
                        @NotNull Supplier<@Nullable UserConnection> userConnection) {
        this(clientVersion, userConnection, _ -> {}, () -> null, null,
                "ViaFabricPlus", "https://modrinth.com/mod/viafabricplus");
    }

    public FullAccessor(@NotNull Supplier<@NotNull ProtocolVersion> clientVersion,
                        @NotNull Supplier<@Nullable UserConnection> userConnection,
                        @NotNull Consumer<ProtocolVersion> setClientVersion,
                        @NotNull Supplier<@Nullable ProtocolVersion> autoDetectVersion,
                        @Nullable Consumer<Screen> openSettings,
                        @NotNull String modName,
                        @NotNull String modrinthUrl) {
        this.clientVersion = clientVersion;
        this.userConnection = userConnection;
        this.setClientVersion = setClientVersion;
        this.autoDetectVersion = autoDetectVersion;
        this.openSettings = openSettings;
        this.modName = modName;
        this.modrinthUrl = modrinthUrl;
    }

    @Override
    public boolean hasViaVersion() {
        return true;
    }

    @Override
    public @NotNull String viaModName() {
        return modName;
    }

    @Override
    public @NotNull String viaModrinthUrl() {
        return modrinthUrl;
    }

    private String versionId(@NotNull ProtocolVersion version) {
        ProtocolVersion auto = autoDetectVersion.get();
        if (auto != null && version.equals(auto)) return AUTO_ID;
        return version.getVersionType().name() + ":" + version.getOriginalVersion() + ":" + version.getName();
    }

    @Override
    public @NotNull String targetVersionId() {
        return versionId(clientVersion.get());
    }

    @Override
    public @NotNull String targetVersionName() {
        ProtocolVersion current = clientVersion.get();
        ProtocolVersion auto = autoDetectVersion.get();
        if (auto != null && current.equals(auto)) return "Auto Detect";
        return current.getName();
    }

    @Override
    public @NotNull List<ProtocolEntry> availableVersions() {
        List<ProtocolEntry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        ProtocolVersion auto = autoDetectVersion.get();
        if (auto != null) {
            entries.add(new ProtocolEntry(AUTO_ID, "Auto Detect", -1, true, false));
            seen.add(AUTO_ID);
        }
        for (ProtocolVersion version : ProtocolVersion.getReversedProtocols()) {
            if (!version.isKnown()) continue;
            String id = versionId(version);
            if (!seen.add(id)) continue;
            entries.add(new ProtocolEntry(id, version.getName(), version.getVersion(), false, version.isSnapshot()));
        }
        return entries;
    }

    @Override
    public void setTargetVersion(@NotNull String id) {
        if (AUTO_ID.equals(id)) {
            ProtocolVersion auto = autoDetectVersion.get();
            if (auto != null) setClientVersion.accept(auto);
            return;
        }
        for (ProtocolVersion version : ProtocolVersion.getReversedProtocols()) {
            if (version.isKnown() && versionId(version).equals(id)) {
                setClientVersion.accept(version);
                return;
            }
        }
    }

    @Override
    public boolean supportsNativeSettings() {
        return openSettings != null;
    }

    @Override
    public void openNativeSettings(@NotNull Screen parent) {
        if (openSettings != null) openSettings.accept(parent);
    }

    @Override
    public boolean isLegacySwing() {
        return clientVersion.get().olderThanOrEqualTo(v1_8);
    }

    @Override
    public void sendUsingSwingPacket() {
        if (clientVersion.get().olderThan(v26_1)) {
            assert mc.player != null;
            mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
        }
    }

    @Override
    public void sendStopSneaking() {
        UserConnection connection = userConnection.get();
        if (connection != null) {
            assert mc.player != null;
            PacketWrapper wrapper = switch (clientVersion.get().getVersion()) {
                case 47 -> { // 1.8
                    PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_8.PLAYER_COMMAND, connection);
                    packet.write(Types.VAR_INT, mc.player.getId());
                    packet.write(Types.VAR_INT, 1); // STOP_SNEAKING
                    packet.write(Types.VAR_INT, 0);
                    yield packet;
                }
                default -> null;
            };
            if (wrapper != null) {
                ByteBuf buf = Unpooled.buffer();
                wrapper.writeToBuffer(buf);
                connection.sendRawPacketToServer(buf);
            }
        }
    }

    @Override
    public void sendStartSneaking() {
        UserConnection connection = userConnection.get();
        if (connection != null) {
            assert mc.player != null;
            PacketWrapper wrapper = switch (clientVersion.get().getVersion()) {
                case 47 -> { // 1.8
                    PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_8.PLAYER_COMMAND, connection);
                    packet.write(Types.VAR_INT, mc.player.getId());
                    packet.write(Types.VAR_INT, 0); // START_SNEAKING
                    packet.write(Types.VAR_INT, 0);
                    yield packet;
                }
                default -> null;
            };
            if (wrapper != null) {
                ByteBuf buf = Unpooled.buffer();
                wrapper.writeToBuffer(buf);
                connection.sendRawPacketToServer(buf);
            }
        }
    }

    /*
     * ViaVersion you did a really nice job.
     * Why did your team just overwrite the codes like a robber?
     */
    @Override
    public boolean canStartSprinting() {
        assert mc.player != null;
        return !mc.player.isSprinting()
                && hasForwardImpulse()
                && !mc.player.isMobilityRestricted()
                && isNotHungryOrIsPassenger()
                && canSprintingInWater()
                && isNotSlowingForUsingItem()
                && isNotMovingSlowly();
    }

    @Override
    public boolean shouldStopSprinting() {
        return false;
    }

    @Override
    public @Nullable Vec3 patchStep(@NotNull Entity instance, @NotNull Vec3 movement) {
        if (instance != mc.player) return null;
        assert mc.level != null;
        final ProtocolVersion version = clientVersion.get();
        final boolean legacyStep = version.olderThanOrEqualTo(ProtocolVersion.v1_20_5);

        AABB box = instance.getBoundingBox();
        AABB queryBox = legacyStep
                ? box.expandTowards(movement)
                : box.expandTowards(movement).expandTowards(0.0, instance.maxUpStep(), 0.0);
        List<VoxelShape> entityColliders = instance.level().getEntityCollisions(instance, queryBox);

        Vec3 baseMovement = movement.lengthSqr() == 0.0
                ? movement
                : Entity.collideBoundingBox(instance, movement, box, mc.level, entityColliders);

        final boolean collidedX = movement.x != baseMovement.x;
        final boolean collidedY = movement.y != baseMovement.y;
        final boolean collidedZ = movement.z != baseMovement.z;
        final boolean landed = collidedY && movement.y < 0.0;

        if (instance.maxUpStep() <= 0.0F || !(instance.onGround() || landed) || !(collidedX || collidedZ)) {
            return baseMovement;
        }

        return legacyStep
                ? resolveLegacyStep(instance, version, movement, box, entityColliders, baseMovement)
                : resolveModernStep(instance, movement, box, entityColliders, baseMovement, landed);
    }

    private boolean hasForwardImpulse() {
        assert mc.player != null;
        return clientVersion.get().newerThan(v1_21_4) || (clientVersion.get().newerThan(ProtocolVersion.v1_14_1) && mc.player.isUnderWater())
                ? mc.player.input.hasForwardImpulse()
                : mc.player.input.getMoveVector().y >= 0.8;
    }

    private boolean isNotHungryOrIsPassenger() {
        assert mc.player != null;
        return mc.player.hasEnoughFoodToDoExhaustiveManoeuvres()
                || (clientVersion.get().newerThan(ProtocolVersion.v1_19_1) && mc.player.isPassenger() && (clientVersion.get().olderThanOrEqualTo(v1_19_3) || mc.player.vehicleCanSprint(Objects.requireNonNull(mc.player.getVehicle()))));
    }

    private boolean canSprintingInWater() {
        assert mc.player != null;
        return clientVersion.get().newerThanOrEqualTo(v1_21_7)
                ? (mc.player.getAbilities().flying || !mc.player.isInShallowWater()) && (!mc.player.isFallFlying() || mc.player.isEyeInFluid(FluidTags.SWIMMABLE))
                : ((clientVersion.get().olderThanOrEqualTo(v1_19_3) || !mc.player.isFallFlying())
                && (clientVersion.get().olderThanOrEqualTo(v1_21_4) || !mc.player.isInWater())
        ) || mc.player.isUnderWater();
    }

    private boolean isNotMovingSlowly() {
        assert mc.player != null;
        return !mc.player.isMovingSlowly() || (clientVersion.get().newerThan(v1_21_7)
                ? (mc.player.isEyeInFluid(FluidTags.SWIMMABLE))
                : (!clientVersion.get().equals(v1_21_4) || mc.player.isUnderWater()));
    }

    private boolean isNotSlowingForUsingItem() {
        assert mc.player != null;
        return (NoSlow.enabled && !NoSlow.shouldSlow()) || !mc.player.isUsingItem() || (clientVersion.get().newerThan(v1_21_7) && !mc.player.isSlowDueToUsingItem());
    }

    private Vec3 resolveModernStep(
            Entity entity,
            Vec3 movement,
            AABB box,
            List<VoxelShape> entityColliders,
            Vec3 baseMovement,
            boolean landed
    ) {
        AABB groundedBox = landed ? box.move(0.0, baseMovement.y, 0.0) : box;
        AABB stepUpBox = groundedBox.expandTowards(movement.x, entity.maxUpStep(), movement.z);
        if (!landed) {
            stepUpBox = stepUpBox.expandTowards(0.0, -1.0E-5F, 0.0);
        }

        List<VoxelShape> colliders = Entity.collectCollidersIgnoringWorldBorder(
                entity, entity.level(), entityColliders, stepUpBox
        );
        float[] candidateHeights = Entity.collectCandidateStepUpHeights(
                groundedBox, colliders, entity.maxUpStep(), (float) baseMovement.y
        );

        for (float candidateHeight : candidateHeights) {
            Vec3 stepped = Entity.collideWithShapes(new Vec3(movement.x, candidateHeight, movement.z), groundedBox, colliders);
            if (stepped.horizontalDistanceSqr() > baseMovement.horizontalDistanceSqr()) {
                if (candidateHeight > 1e-4) {
                    StepEvent event = new StepEvent(candidateHeight);
                    StandaloneEventAPI.getApi().call(event);
                    if (event.canceled) continue;
                }
                double groundOffset = box.minY - groundedBox.minY;
                return stepped.subtract(0.0, groundOffset, 0.0);
            }
        }

        return baseMovement;
    }

    private Vec3 resolveLegacyStep(
            Entity entity,
            ProtocolVersion version,
            Vec3 movement,
            AABB box,
            List<VoxelShape> entityColliders,
            Vec3 baseMovement
    ) {
        float maxStep = entity.maxUpStep();

        Vec3 bestStep = Entity.collideBoundingBox(
                entity, new Vec3(movement.x, maxStep, movement.z), box, entity.level(), entityColliders
        );
        Vec3 liftOnly = Entity.collideBoundingBox(
                entity, new Vec3(0.0, maxStep, 0.0), box.expandTowards(movement.x, 0.0, movement.z), entity.level(), entityColliders
        );

        if (liftOnly.y < maxStep) {
            Vec3 stepAfterLift = Entity.collideBoundingBox(
                    entity, new Vec3(movement.x, 0.0, movement.z), box.move(liftOnly), entity.level(), entityColliders
            ).add(liftOnly);
            if (stepAfterLift.horizontalDistanceSqr() > bestStep.horizontalDistanceSqr()) {
                bestStep = stepAfterLift;
            }
        }

        if (bestStep.horizontalDistanceSqr() > baseMovement.horizontalDistanceSqr()) {
            double dropY = -bestStep.y + (version.olderThanOrEqualTo(ProtocolVersion.v1_13_2) ? 0.0 : movement.y);
            Vec3 stepped = bestStep.add(Entity.collideBoundingBox(
                    entity, new Vec3(0.0, dropY, 0.0), box.move(bestStep), entity.level(), entityColliders
            ));

            double stepHeight = stepped.y - baseMovement.y;
            if (stepHeight > 1e-4) {
                StepEvent event = new StepEvent(stepHeight);
                StandaloneEventAPI.getApi().call(event);
                if (event.canceled) {
                    return baseMovement;
                }
            }

            return stepped;
        }


        return baseMovement;
    }

}
