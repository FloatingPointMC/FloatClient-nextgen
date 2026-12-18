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

package io.github.floatingpointmc.client.nextgen.module.impl.misc;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.render.Notification;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.util.Util;

import java.math.BigDecimal;
import java.util.Optional;

public class AutoPlay extends Module {
    private final Slider delay = new Slider("delay", 3, 0, 5, 1);
    private PendingGame pending;

    public AutoPlay() {
        super("autoplay", Category.MISC);
        addArguments(delay);
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent event) {
        Component message = switch (event.packet) {
            case ClientboundSystemChatPacket packet -> packet.content();
            case ClientboundDisguisedChatPacket packet -> packet.message();
            default -> null;
        };
        if (message == null) return;

        ClientLevel level = mc.level;
        if (level == null) return;
        mc.execute(() -> {
            if (!isEnabled() || mc.level != level || pending != null) return;
            findPlayCommand(message).ifPresent(command -> {
                long delayMs = delay.getValue().longValue() * 1000;
                pending = new PendingGame(level, command, Util.getMillis() + delayMs);
                String seconds = BigDecimal.valueOf(delayMs, 3).stripTrailingZeros().toPlainString();
                String notice = delayMs == 0 ? LanguageManager.get("notification.autoplay.now")
                        : LanguageManager.get("notification.autoplay.delay").formatted(seconds);
                Notification.add(getName(), notice, Notification.Type.INFO);
            });
        });
    }

    static Optional<String> findPlayCommand(Component message) {
        return message.visit((style, _) -> {
            if (!(style.getClickEvent() instanceof ClickEvent.RunCommand(String command1))) return Optional.empty();
            String command = command1.strip();
            if (command.startsWith("/")) command = command.substring(1);
            if (!command.equals("play") && !command.startsWith("play ")) return Optional.empty();
            if (command.chars().anyMatch(Character::isISOControl)) return Optional.empty();
            return Optional.of(command);
        }, "", Style.EMPTY).filter(command -> !command.isEmpty());
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (pending == null) return;
        if (mc.player == null || mc.level != pending.level()) {
            pending = null;
            return;
        }
        if (Util.getMillis() < pending.sendAt()) return;
        String command = pending.command();
        pending = null;
        mc.player.connection.sendCommand(command);
    }

    @Override
    protected void onDisable() {
        pending = null;
    }

    private record PendingGame(ClientLevel level, String command, long sendAt) {}
}
