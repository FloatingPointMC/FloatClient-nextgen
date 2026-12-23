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

package io.github.floatingpointmc.client.irc.server;

import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage.Type;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.fpt.protocol.message.Message;

import java.util.Locale;

record Moderation(Type type, String username, long seconds, String reason, S2CDeniedMessage.Type error) implements Message {
    Moderation(Type type, String username, long seconds, String reason) {
        this(new C2SModMessage(username, seconds, reason, type));
    }

    Moderation(C2SModMessage request) {
        this(request.type, request.target, request.duration, request.reason, validate(request));
    }

    private static S2CDeniedMessage.Type validate(C2SModMessage request) {
        if (RequestRules.validModeration(request)) return null;
        if (request.type == null) return S2CDeniedMessage.Type.INVALID_REQUEST;
        if (!CredentialRules.validUsername(request.target)) return S2CDeniedMessage.Type.INVALID_USERNAME;
        boolean timed = request.type == Type.BAN || request.type == Type.MUTE;
        long seconds = request.duration;
        if (timed ? seconds != -1 && (seconds < 1 || seconds > 315_360_000L) : seconds != 0) {
            return S2CDeniedMessage.Type.INVALID_DURATION;
        }
        return S2CDeniedMessage.Type.INVALID_REASON;
    }

    static Moderation parse(String line) {
        String[] args = line.split("\\s+", line.regionMatches(true, 0, "kick", 0, 4) ? 3 : 4);
        Type action = Type.valueOf(args[0].toUpperCase(Locale.ROOT));
        int expected = switch (action) {
            case BAN, MUTE -> 4;
            case UNBAN, UNMUTE -> 2;
            case KICK -> 3;
        };
        if (args.length != expected && !(action == Type.KICK && args.length == 2)) throw new IllegalArgumentException();
        return new Moderation(action, args[1], expected == 4 ? Long.parseLong(args[2]) : 0,
                expected == 2 || args.length < expected ? "" : args[expected - 1]);
    }
}
