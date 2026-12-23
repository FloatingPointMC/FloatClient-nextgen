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

package io.github.floatingpointmc.client.irc.common.s2c;

import io.github.floatingpointmc.fpt.codec.Codec;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import lombok.NoArgsConstructor;

import java.util.Set;

@NoArgsConstructor
public final class S2CKickMessage implements S2CMessage {
    private Kick kick;

    public record Kick(Type type, long duration, String reason) implements StatusCodec.Status<Type> {}

    public static final Codec<Kick> CODEC = new StatusCodec<>("irc:kick:v1", Type.class,
            Set.of(Type.BANNED), Set.of(Type.KICKED, Type.BANNED), Kick::new);

    public S2CKickMessage(Type type) {
        this(type, 0, "");
    }

    public S2CKickMessage(Type type, long duration, String reason) {
        kick = new Kick(type, duration, reason);
    }

    public Type type() { return kick.type(); }
    public long duration() { return kick.duration(); }
    public String reason() { return kick.reason(); }

    public enum Type {
        KICKED, BANNED, LOGIN_TIMEOUT, SERVICE_UNAVAILABLE, INVALID_REQUEST,
        LOGIN_REQUIRED, LOGOUT, AUTH_RATE_LIMITED, INVALID_CREDENTIALS, REPLACED, SESSION_EXPIRED
    }
}
