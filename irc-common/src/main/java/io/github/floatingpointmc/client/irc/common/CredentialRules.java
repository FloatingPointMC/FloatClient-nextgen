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

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

public final class CredentialRules {
    public static final int MAX_USERNAME_LENGTH = 64;
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 128;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1," + MAX_USERNAME_LENGTH + "}");

    private CredentialRules() {
    }

    public static boolean validUsername(String username) {
        return username != null && USERNAME.matcher(username).matches();
    }

    public static boolean validPassword(String password) {
        return password != null && password.length() <= 2 * MAX_PASSWORD_LENGTH && validPassword(password.codePoints(), true);
    }

    public static boolean validPassword(int[] characters, int length) {
        return characters != null && length >= MIN_PASSWORD_LENGTH && length <= MAX_PASSWORD_LENGTH
                && length <= characters.length && validPassword(Arrays.stream(characters, 0, length), true);
    }

    /**
     * Validates a password for login, keeping compatibility with legacy accounts registered
     * before Unicode space separators (such as U+00A0) were treated as blank.
     */
    public static boolean validLoginPassword(String password) {
        return password != null && password.length() <= 2 * MAX_PASSWORD_LENGTH && validPassword(password.codePoints(), false);
    }

    public static boolean validLoginPassword(int[] characters, int length) {
        return characters != null && length >= MIN_PASSWORD_LENGTH && length <= MAX_PASSWORD_LENGTH
                && length <= characters.length && validPassword(Arrays.stream(characters, 0, length), false);
    }

    public static boolean isBlankCodePoint(int value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value);
    }

    public static boolean validPasswordCodePoint(int value) {
        return Character.isValidCodePoint(value) && !Character.isISOControl(value)
                && Character.getType(value) != Character.SURROGATE;
    }

    private static boolean validPassword(IntStream characters, boolean rejectSpaceChars) {
        int length = 0;
        boolean nonBlank = false;
        var points = characters.iterator();
        while (points.hasNext()) {
            int value = points.nextInt();
            if (++length > MAX_PASSWORD_LENGTH || !validPasswordCodePoint(value)) return false;
            boolean blank = rejectSpaceChars ? isBlankCodePoint(value) : Character.isWhitespace(value);
            if (!blank) nonBlank = true;
        }
        return nonBlank && length >= MIN_PASSWORD_LENGTH;
    }
}
