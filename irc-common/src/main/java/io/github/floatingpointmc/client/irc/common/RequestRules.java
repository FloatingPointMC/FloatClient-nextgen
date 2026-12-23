package io.github.floatingpointmc.client.irc.common;

import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;

import java.util.regex.Pattern;

public final class RequestRules {
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9_+%'-]+(?:\\.[A-Za-z0-9_+%'-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}");
    private static final Pattern GAME_NAME = Pattern.compile("[A-Za-z0-9_]{0,16}");

    private RequestRules() {
    }

    public static boolean validEmail(String email) {
        return email != null && email.length() <= 254 && email.indexOf('@') <= 64 && EMAIL.matcher(email).matches();
    }

    public static boolean validInviteCode(String code) {
        return code != null && code.length() <= 128 && (code.isEmpty() || validText(code));
    }

    public static boolean validGameName(String name) {
        return name != null && GAME_NAME.matcher(name).matches();
    }

    public static boolean validText(String text) {
        return text != null && text.length() <= 512 && !text.isBlank()
                && text.codePointCount(0, text.length()) <= 256 && text.codePoints().noneMatch(value ->
                switch (Character.getType(value)) {
                    case Character.CONTROL, Character.FORMAT, Character.SURROGATE,
                         Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
                    default -> false;
                });
    }

    public static boolean validModeration(C2SModMessage request) {
        if (request == null || request.type == null || request.reason == null
                || !CredentialRules.validUsername(request.target)) return false;
        return switch (request.type) {
            case BAN, MUTE -> (request.duration == -1 || request.duration >= 1 && request.duration <= 315_360_000L)
                    && validText(request.reason);
            case KICK -> request.duration == 0 && (request.reason.isEmpty() || validText(request.reason));
            case UNBAN, UNMUTE -> request.duration == 0 && request.reason.isEmpty();
        };
    }
}
