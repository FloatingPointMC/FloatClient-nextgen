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

package io.github.floatingpointmc.client.irc.common;

import io.github.floatingpointmc.client.irc.common.c2s.C2SChatMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLoginMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLogoutMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SRegisterMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.fpt.codec.MessageCoder;
import io.github.floatingpointmc.fpt.protocol.MessageDirection;
import io.github.floatingpointmc.fpt.protocol.message.Message;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class RulesAndCodecTest {
    @Test
    void rejectsUnicodeSpaceOnlyPasswordsAndTextWhileKeepingLegacyLoginCompatibility() {
        String[] blankSamples = {
                "        ",                 // U+0020 ASCII space
                "\u3000".repeat(8),         // U+3000 ideographic space
                "\u00A0".repeat(8),         // U+00A0 no-break space (P2-007)
                "\u2007".repeat(8),         // U+2007 figure space
                "\u202F".repeat(8),         // U+202F narrow no-break space
                " \u00A0\u2007\u202F\u3000   " // mixed space separators
        };
        for (String blank : blankSamples) {
            assertFalse(CredentialRules.validPassword(blank), "validPassword must reject: " + toHex(blank));
            int[] codePoints = blank.codePoints().toArray();
            assertFalse(CredentialRules.validPassword(codePoints, codePoints.length),
                    "validPassword(int[]) must reject: " + toHex(blank));
            assertFalse(RequestRules.validText(blank), "validText must reject: " + toHex(blank));
            assertFalse(RequestRules.validInviteCode(blank), "validInviteCode must reject: " + toHex(blank));
            assertFalse(RequestRules.validModeration(new C2SModMessage("alice", 60, blank, C2SModMessage.Type.BAN)),
                    "validModeration must reject blank reason: " + toHex(blank));
        }

        // Legacy accounts registered with U+00A0-only passwords can still log in.
        String legacyNbsp = "\u00A0".repeat(8);
        assertTrue(CredentialRules.validLoginPassword(legacyNbsp));
        int[] legacyCp = legacyNbsp.codePoints().toArray();
        assertTrue(CredentialRules.validLoginPassword(legacyCp, legacyCp.length));
        assertFalse(CredentialRules.validLoginPassword("        "));
        assertFalse(CredentialRules.validLoginPassword("\u3000".repeat(8)));

        // Mixed visible characters with U+00A0 remain valid without stripping.
        String mixed = "a\u00A0b\u00A0c\u00A0d\u00A0";
        assertTrue(CredentialRules.validPassword(mixed));
        assertTrue(CredentialRules.validLoginPassword(mixed));
        assertTrue(RequestRules.validText("你好\u00A0世界"));
    }

    @Test
    void enforcesCodePointLengthAndCharacterFilters() {
        String emoji = "\uD83D\uDE00"; // U+1F600
        assertTrue(RequestRules.validText("a"));
        assertTrue(RequestRules.validText("a".repeat(256)));
        assertFalse(RequestRules.validText("a".repeat(257)));
        assertTrue(RequestRules.validText(emoji.repeat(256)));
        assertFalse(RequestRules.validText(emoji.repeat(257)));
        assertFalse(RequestRules.validText("hi\nbye"));
        assertFalse(RequestRules.validText("hi\u2028bye"));
        assertFalse(RequestRules.validText("hi\u200Bbye")); // FORMAT
        assertFalse(RequestRules.validText("hi\uD800bye")); // lone surrogate
        assertTrue(RequestRules.validInviteCode(""));
        assertFalse(RequestRules.validInviteCode("a".repeat(129)));
        assertTrue(RequestRules.validEmail("user.name+1@example.com"));
        assertFalse(RequestRules.validEmail("not-an-email"));
        assertTrue(RequestRules.validGameName(""));
        assertTrue(RequestRules.validGameName("Player_123456789"));
        assertFalse(RequestRules.validGameName("Player_1234567890"));
    }

    @Test
    void roundTripsAllProtocolMessagesAndStatuses() throws Exception {
        String maxEmoji = "\uD83D\uDE00".repeat(256);

        C2SChatMessage chat = new C2SChatMessage("Steve", maxEmoji);
        C2SChatMessage decodedChat = roundTrip(MessageDirection.C2S, chat, C2SChatMessage.class);
        assertEquals("Steve", decodedChat.inGameName);
        assertEquals(maxEmoji, decodedChat.text);

        C2SLoginMessage login = roundTrip(MessageDirection.C2S,
                new C2SLoginMessage("alice", "pass1234"), C2SLoginMessage.class);
        assertEquals("alice", login.username);
        assertEquals("pass1234", login.password);

        C2SRegisterMessage reg = roundTrip(MessageDirection.C2S,
                new C2SRegisterMessage("alice", "pass1234", "a@example.com", ""), C2SRegisterMessage.class);
        assertEquals("a@example.com", reg.email);
        assertEquals("", reg.inviteCode);

        assertNotNull(roundTrip(MessageDirection.C2S, new C2SLogoutMessage(), C2SLogoutMessage.class));
        assertEquals(42L, roundTrip(MessageDirection.C2S, new C2SKeepAliveMessage(42L), C2SKeepAliveMessage.class).id);

        C2SModMessage mod = roundTrip(MessageDirection.C2S,
                new C2SModMessage("bob", -1, "永久封禁", C2SModMessage.Type.BAN), C2SModMessage.class);
        assertEquals(C2SModMessage.Type.BAN, mod.type);
        assertEquals(-1L, mod.duration);
        assertEquals("永久封禁", mod.reason);

        S2CChatMessage s2cChat = roundTrip(MessageDirection.S2C,
                new S2CChatMessage(S2CChatMessage.UserRank.ADMIN, "alice", "Steve", maxEmoji), S2CChatMessage.class);
        assertEquals(S2CChatMessage.UserRank.ADMIN, s2cChat.userRank);
        assertEquals(maxEmoji, s2cChat.text);

        assertEquals(S2CAcceptedMessage.Type.LOGIN,
                roundTrip(MessageDirection.S2C, new S2CAcceptedMessage(S2CAcceptedMessage.Type.LOGIN), S2CAcceptedMessage.class).type);
        assertEquals(99L,
                roundTrip(MessageDirection.S2C, new S2CKeepAliveMessage(99L), S2CKeepAliveMessage.class).id);

        S2CDeniedMessage denied = roundTrip(MessageDirection.S2C,
                new S2CDeniedMessage(S2CDeniedMessage.Type.MUTE_APPLIED, 120L, "原因"), S2CDeniedMessage.class);
        assertEquals(S2CDeniedMessage.Type.MUTE_APPLIED, denied.type());
        assertEquals(120L, denied.duration());
        assertEquals("原因", denied.reason());

        S2CKickMessage kick = roundTrip(MessageDirection.S2C,
                new S2CKickMessage(S2CKickMessage.Type.BANNED, -1L, "封禁原因"), S2CKickMessage.class);
        assertEquals(S2CKickMessage.Type.BANNED, kick.type());
        assertEquals(-1L, kick.duration());
        assertEquals("封禁原因", kick.reason());
    }

    private static <T extends Message> T roundTrip(MessageDirection direction, T message, Class<T> type) throws Exception {
        byte[] encoded = MessageCoder.encode(IRC.PROTOCOL, message);
        ByteBuffer buffer = ByteBuffer.wrap(encoded);
        int length = io.github.floatingpointmc.fpt.codec.VarInt.readVarInt(buffer);
        assertEquals(length, buffer.remaining(), "Length prefix must match payload bytes");
        Message decoded = MessageCoder.decode(IRC.PROTOCOL, direction, buffer);
        assertFalse(buffer.hasRemaining(), "No trailing bytes allowed");
        return assertInstanceOf(type, decoded);
    }

    private static String toHex(String s) {
        StringBuilder sb = new StringBuilder();
        s.codePoints().forEach(cp -> sb.append(String.format("U+%04X ", cp)));
        return sb.toString().trim();
    }
}
