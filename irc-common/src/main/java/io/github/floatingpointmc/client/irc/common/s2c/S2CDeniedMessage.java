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
public final class S2CDeniedMessage implements S2CMessage {
    private Denial denial;

    public record Denial(Type type, long duration, String reason) implements StatusCodec.Status<Type> {}

    public static final Codec<Denial> CODEC = new StatusCodec<>("irc:denial:v1", Type.class,
            Set.of(Type.MUTED, Type.MUTE_APPLIED, Type.LOGIN_BANNED), Set.of(Type.MUTE_APPLIED), Denial::new);

    public S2CDeniedMessage(Type type) {
        this(type, 0);
    }

    public S2CDeniedMessage(Type type, long duration) {
        this(type, duration, "");
    }

    public S2CDeniedMessage(Type type, long duration, String reason) {
        denial = new Denial(type, duration, reason);
    }

    public Type type() { return denial.type(); }
    public long duration() { return denial.duration(); }
    public String reason() { return denial.reason(); }

    public enum Type {
        MOD_PERMISSION_DENIED,
        LOGIN_WRONG_CREDENTIALS,
        LOGIN_BANNED,
        REGISTER_DUPLICATED,
        REGISTER_ILLEGAL_EMAIL,
        PLAYER_NOT_FOUND, PLAYER_OFFLINE, SELF_TARGET, TARGET_CHANGED,
        INVALID_REQUEST, INVALID_USERNAME, INVALID_DURATION, INVALID_REASON,
        INVALID_CHAT, INVALID_GAME_NAME, CHAT_RATE_LIMITED, MOD_RATE_LIMITED,
        ALREADY_LOGGED_IN, SESSION_EXPIRED, MUTED, MUTE_APPLIED, INVALID_INVITE_CODE, LOGIN_REQUIRED
    }
}
