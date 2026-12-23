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

import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.RequestRules;

import java.util.Locale;

/**
 * Pure input validation and chat-history policy shared by IRC chat mixins and commands.
 */
public final class IRCInputPolicy {
    public static final int IRC_EDIT_MAX_LENGTH = 1024;
    private static final int MAX_USERNAME_LENGTH = CredentialRules.MAX_USERNAME_LENGTH;
    private static final int MAX_DURATION_LENGTH = 12;
    private static final int MAX_TEXT_CODE_POINTS = 256;
    private static final int MAX_TEXT_UTF16_LENGTH = 512;

    private IRCInputPolicy() {
    }

    public static boolean isIrcCommand(String text) {
        if (text == null) return false;
        String stripped = stripLeadingBlank(text);
        if (!stripped.startsWith(".")) return false;
        String[] parts = splitFirstToken(stripped.substring(1));
        return switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "irc", "ban", "mute", "kick", "unban", "unmute" -> true;
            default -> false;
        };
    }

    public static boolean isValidIrcEditInput(String next) {
        if (next == null || next.length() > IRC_EDIT_MAX_LENGTH) return false;
        if (!isAllowedCharacters(next)) return false;
        String stripped = stripLeadingBlank(next);
        if (!stripped.startsWith(".")) return true;
        String[] cmd = splitFirstToken(stripped.substring(1));
        String verb = cmd[0].toLowerCase(Locale.ROOT);
        String body = cmd.length > 1 ? cmd[1] : "";
        return switch (verb) {
            case "irc" -> body.isEmpty() || fitsTextBudget(body);
            case "ban", "mute" -> validTimedModerationDraft(body);
            case "kick" -> validKickDraft(body);
            case "unban", "unmute" -> validRevokeDraft(body);
            default -> true;
        };
    }

    public static boolean allowChatHistory(String msg) {
        if (msg == null) return true;
        String stripped = stripLeadingBlank(msg);
        if (!stripped.startsWith(".")) return true;
        String[] cmd = splitFirstToken(stripped.substring(1));
        if (!cmd[0].equalsIgnoreCase("irc") || cmd.length < 2) return true;
        String[] args = splitFirstToken(stripLeadingBlank(cmd[1]));
        String action = args[0].toLowerCase(Locale.ROOT);
        if ((action.equals("login") || action.equals("register")) && args.length > 1) {
            return !hasNonBlank(args[1]);
        }
        return true;
    }

    public static String stripLeadingBlank(String text) {
        int index = 0;
        int length = text.length();
        while (index < length) {
            int cp = text.codePointAt(index);
            if (!CredentialRules.isBlankCodePoint(cp)) break;
            index += Character.charCount(cp);
        }
        return text.substring(index);
    }

    public static String stripBlank(String text) {
        String leading = stripLeadingBlank(text);
        int end = leading.length();
        while (end > 0) {
            int cp = leading.codePointBefore(end);
            if (!CredentialRules.isBlankCodePoint(cp)) break;
            end -= Character.charCount(cp);
        }
        return leading.substring(0, end);
    }

    public static String[] splitFirstToken(String text) {
        if (text == null || text.isEmpty()) return new String[]{""};
        int index = 0;
        int length = text.length();
        while (index < length) {
            int cp = text.codePointAt(index);
            if (CredentialRules.isBlankCodePoint(cp)) {
                String first = text.substring(0, index);
                int restStart = index;
                while (restStart < length) {
                    int next = text.codePointAt(restStart);
                    if (!CredentialRules.isBlankCodePoint(next)) break;
                    restStart += Character.charCount(next);
                }
                return restStart < length ? new String[]{first, text.substring(restStart)} : new String[]{first};
            }
            index += Character.charCount(cp);
        }
        return new String[]{text};
    }

    private static boolean validTimedModerationDraft(String body) {
        String trimmed = stripLeadingBlank(body);
        if (trimmed.isEmpty()) return true;
        String[] targetAndRest = splitFirstToken(trimmed);
        if (targetAndRest[0].length() > MAX_USERNAME_LENGTH) return false;
        if (targetAndRest.length == 1) return true;
        String[] durationAndReason = splitFirstToken(targetAndRest[1]);
        if (durationAndReason[0].length() > MAX_DURATION_LENGTH) return false;
        return durationAndReason.length == 1 || fitsTextBudget(durationAndReason[1]);
    }

    private static boolean validKickDraft(String body) {
        String trimmed = stripLeadingBlank(body);
        if (trimmed.isEmpty()) return true;
        String[] targetAndReason = splitFirstToken(trimmed);
        if (targetAndReason[0].length() > MAX_USERNAME_LENGTH) return false;
        return targetAndReason.length == 1 || fitsTextBudget(targetAndReason[1]);
    }

    private static boolean validRevokeDraft(String body) {
        String trimmed = stripLeadingBlank(body);
        if (trimmed.isEmpty()) return true;
        String[] targetAndRest = splitFirstToken(trimmed);
        if (targetAndRest[0].length() > MAX_USERNAME_LENGTH) return false;
        return targetAndRest.length == 1 || !hasNonBlank(targetAndRest[1]);
    }

    private static boolean fitsTextBudget(String text) {
        return text.length() <= MAX_TEXT_UTF16_LENGTH && text.codePointCount(0, text.length()) <= MAX_TEXT_CODE_POINTS;
    }

    private static boolean hasNonBlank(String text) {
        return !RequestRules.isBlank(text);
    }

    private static boolean isAllowedCharacters(String text) {
        for (int index = 0; index < text.length(); ) {
            int cp = text.codePointAt(index);
            if (cp == 167 || cp < 32 || cp == 127) return false;
            switch (Character.getType(cp)) {
                case Character.CONTROL, Character.FORMAT, Character.SURROGATE,
                     Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> {
                    return false;
                }
                default -> {
                }
            }
            index += Character.charCount(cp);
        }
        return true;
    }
}
