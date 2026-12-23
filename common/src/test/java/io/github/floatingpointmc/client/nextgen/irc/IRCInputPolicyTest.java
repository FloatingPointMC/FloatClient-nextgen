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

package io.github.floatingpointmc.client.nextgen.irc;

import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.nextgen.event.impl.player.ChatEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IRCInputPolicyTest {
    @Test
    void allowsFullProtocolChatBodyLengthsForBmpAndSupplementaryCharacters() {
        String emoji = "\uD83D\uDE00"; // U+1F600 (2 UTF-16 code units, 1 code point)

        for (int count : new int[]{251, 252, 256}) {
            String asciiBody = "a".repeat(count);
            assertTrue(RequestRules.validText(asciiBody));
            assertTrue(IRCInputPolicy.isIrcCommand(".irc " + asciiBody));
            assertTrue(IRCInputPolicy.isValidIrcEditInput(".irc " + asciiBody),
                    "ASCII body of length " + count + " must be accepted");

            String emojiBody = emoji.repeat(count);
            assertTrue(RequestRules.validText(emojiBody));
            assertTrue(IRCInputPolicy.isIrcCommand(".irc " + emojiBody));
            assertTrue(IRCInputPolicy.isValidIrcEditInput(".irc " + emojiBody),
                    "Emoji body of codePointCount " + count + " must be accepted");
        }

        // 257 code points must be rejected
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc " + "a".repeat(257)));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc " + emoji.repeat(257)));

        // Moderation command budgets
        assertTrue(IRCInputPolicy.isValidIrcEditInput(".ban " + "a".repeat(64) + " 315360000 " + emoji.repeat(256)));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".ban " + "a".repeat(65) + " 60 reason"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".ban alice 60 " + emoji.repeat(257)));
        assertTrue(IRCInputPolicy.isValidIrcEditInput(".kick alice " + "r".repeat(256)));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".kick alice " + "r".repeat(257)));
        assertTrue(IRCInputPolicy.isValidIrcEditInput(".unban alice"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".unban alice extra"));
    }

    @Test
    void rejectsForbiddenControlFormatAndSurrogateCharacters() {
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc hello\nworld"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc \u00A7aformatted"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc hi\u200Bbye"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc hi\u2028bye"));
        assertFalse(IRCInputPolicy.isValidIrcEditInput(".irc hi\uD800bye"));
    }

    @Test
    void excludesCredentialsCommandsWithExtraArgumentsFromChatHistory() {
        assertFalse(IRCInputPolicy.allowChatHistory(".irc login user placeholder"));
        assertFalse(IRCInputPolicy.allowChatHistory(".irc register user placeholder a@example.com"));
        assertFalse(IRCInputPolicy.allowChatHistory("  .IRC\u00A0LOGIN\u00A0user\u00A0placeholder"));
        assertFalse(IRCInputPolicy.allowChatHistory("\u00A0.irc register extra"));

        // Safe commands and normal chat stay eligible for history
        assertTrue(IRCInputPolicy.allowChatHistory(".irc login"));
        assertTrue(IRCInputPolicy.allowChatHistory(".irc login   "));
        assertTrue(IRCInputPolicy.allowChatHistory(".irc register"));
        assertTrue(IRCInputPolicy.allowChatHistory(".irc hello world"));
        assertTrue(IRCInputPolicy.allowChatHistory("normal minecraft chat"));
        assertTrue(IRCInputPolicy.allowChatHistory(".irc logout"));

        ChatEvent event = new ChatEvent(".irc login user placeholder");
        assertTrue(event.addToHistory);
    }

    @Test
    void recognizesCommandPrefixesWithUnicodeWhitespace() {
        assertTrue(IRCInputPolicy.isIrcCommand(".irc"));
        assertTrue(IRCInputPolicy.isIrcCommand("  \u00A0.IRC hi"));
        assertTrue(IRCInputPolicy.isIrcCommand(".ban alice 10 r"));
        assertTrue(IRCInputPolicy.isIrcCommand(".mute alice 10 r"));
        assertTrue(IRCInputPolicy.isIrcCommand(".kick alice"));
        assertTrue(IRCInputPolicy.isIrcCommand(".unban alice"));
        assertTrue(IRCInputPolicy.isIrcCommand(".unmute alice"));
        assertFalse(IRCInputPolicy.isIrcCommand("irc hi"));
        assertFalse(IRCInputPolicy.isIrcCommand(".ircx hi"));
        assertFalse(IRCInputPolicy.isIrcCommand("hello world"));

        assertArrayEquals(new String[]{"login", "user\u00A0pass"}, IRCInputPolicy.splitFirstToken("login\u00A0user\u00A0pass"));
        assertArrayEquals(new String[]{"login"}, IRCInputPolicy.splitFirstToken("login\u00A0  "));
    }
}
