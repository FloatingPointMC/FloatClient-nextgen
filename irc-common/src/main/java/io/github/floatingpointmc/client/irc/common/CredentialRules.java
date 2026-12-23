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
        return password != null && password.length() <= 2 * MAX_PASSWORD_LENGTH && validPassword(password.codePoints());
    }

    public static boolean validPassword(int[] characters, int length) {
        return characters != null && length >= MIN_PASSWORD_LENGTH && length <= MAX_PASSWORD_LENGTH
                && length <= characters.length && validPassword(Arrays.stream(characters, 0, length));
    }

    public static boolean validPasswordCodePoint(int value) {
        return Character.isValidCodePoint(value) && !Character.isISOControl(value)
                && Character.getType(value) != Character.SURROGATE;
    }

    private static boolean validPassword(IntStream characters) {
        int length = 0;
        boolean nonBlank = false;
        var points = characters.iterator();
        while (points.hasNext()) {
            int value = points.nextInt();
            if (++length > MAX_PASSWORD_LENGTH || !validPasswordCodePoint(value)) return false;
            if (!Character.isWhitespace(value)) nonBlank = true;
        }
        return nonBlank && length >= MIN_PASSWORD_LENGTH;
    }
}
