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

package io.github.floatingpointmc.client.nextgen.command.impl;

import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.math.LocationUtil;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class Teleport extends Command {
    public Teleport() {
        super(List.of("teleport", "tp"));
    }

    @Override
    public void execute(@NotNull String @NotNull [] args) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (args.length == 0) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.usage")).withColor(TextColor.RED));
            return;
        }

        LocationUtil.TeleportMode mode = LocationUtil.TeleportMode.VANILLA;
        boolean modeSpecified = false;
        List<String> targetArgs = new ArrayList<>(args.length);

        for (String arg : args) {
            if (arg.startsWith("-") && parseFiniteDouble(arg) == null) {
                if (modeSpecified) {
                    PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.usage")).withColor(TextColor.RED));
                    return;
                }
                String modeName = arg.substring(1);
                LocationUtil.TeleportMode parsedMode = parseMode(modeName);
                if (parsedMode == null) {
                    PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.unknown_mode").formatted(modeName))
                            .withColor(TextColor.RED));
                    return;
                }
                mode = parsedMode;
                modeSpecified = true;
            } else {
                targetArgs.add(arg);
            }
        }

        Vec3 destination;
        if (targetArgs.size() == 1) {
            String playerName = targetArgs.getFirst();
            Player target = findPlayer(playerName);
            if (target == null) {
                PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.player_missing").formatted(playerName))
                        .withColor(TextColor.RED));
                return;
            }
            destination = target.position();
        } else if (targetArgs.size() == 3) {
            Double x = parseFiniteDouble(targetArgs.get(0));
            Double y = parseFiniteDouble(targetArgs.get(1));
            Double z = parseFiniteDouble(targetArgs.get(2));
            if (x == null || y == null || z == null) {
                PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.invalid_coords"))
                        .withColor(TextColor.RED));
                return;
            }
            destination = new Vec3(x, y, z);
        } else {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.teleport.usage")).withColor(TextColor.RED));
            return;
        }

        LocationUtil.tryTeleport(destination, mode);
    }

    private static @Nullable LocationUtil.TeleportMode parseMode(@NotNull String raw) {
        if (raw.isEmpty()) {
            return null;
        }
        for (LocationUtil.TeleportMode candidate : LocationUtil.TeleportMode.values()) {
            if (candidate.name().equalsIgnoreCase(raw)) {
                return candidate;
            }
        }
        return null;
    }

    private @Nullable Player findPlayer(@NotNull String name) {
        assert mc.level != null;
        for (Player player : mc.level.players()) {
            if (player.getGameProfile().name().equalsIgnoreCase(name)) {
                return player;
            }
        }
        return null;
    }

    private static @Nullable Double parseFiniteDouble(@NotNull String raw) {
        try {
            double value = Double.parseDouble(raw);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
