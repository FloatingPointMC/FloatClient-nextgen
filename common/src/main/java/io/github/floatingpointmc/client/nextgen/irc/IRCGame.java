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

import io.github.floatingpointmc.client.irc.client.IRCClient;
import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.irc.IRCLoginScreen;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.Nullable;

import javax.net.ssl.SSLException;
import java.io.FileNotFoundException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.security.cert.CertificateException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public final class IRCGame {
    private static IRCGame current;
    private static String status = LanguageManager.get("irc.offline");
    private static int retryTicks;
    private final IRCClient client;
    private CompletableFuture<Void> ready;
    private String username;
    private final ArrayDeque<String> pendingTargets = new ArrayDeque<>();
    private int[] pendingPassword;
    private enum State { GUEST, AUTHENTICATING, ONLINE, LOGGING_OUT }
    private State state = State.GUEST;

    private IRCGame() {
        boolean local = Boolean.parseBoolean(System.getenv("FLOAT_IRC_LOCAL"));
        client = new IRCClient(local ? "127.0.0.1" : "fp-irc.icpc.gay", 443,
                response -> dispatch(() -> receive(response)),
                _ -> dispatch(() -> finish(LanguageManager.get("irc.disconnected"))));
    }

    public static void tick() {
        if (current != null || Minecraft.getInstance().player == null) return;
        if (retryTicks > 0) {
            retryTicks--;
            return;
        }
        connect();
    }

    private static IRCGame connect() {
        if (current != null) return current;
        IRCGame session = new IRCGame();
        current = session;
        status = LanguageManager.get("irc.connecting");
        session.ready = session.client.connect();
        session.ready.whenComplete((ignored, failure) -> session.dispatch(() -> {
            if (failure != null) finish(connectionError(failure));
            else if (session.state == State.GUEST) status = LanguageManager.get("irc.guest");
        }));
        return session;
    }

    public static String status() {
        return status;
    }

    public static boolean hasSession() {
        return current != null && current.state != State.GUEST;
    }

    public static @Nullable String onlineUsername() {
        return current != null && current.state == State.ONLINE ? current.username : null;
    }

    public static void chat(String text) {
        if (current == null || current.state != State.ONLINE) show(LanguageManager.get("irc.login_first"));
        else if (!RequestRules.validText(text)) show(LanguageManager.get("irc.chat_invalid"));
        else {
            var player = Minecraft.getInstance().player;
            String name = player == null ? "" : player.getGameProfile().name();
            if (!RequestRules.validGameName(name)) show(LanguageManager.get("irc.invalid_game_name"));
            else current.watch(current.client.chat(name, text));
        }
    }

    public static void moderate(C2SModMessage request) {
        if (current == null || current.state != State.ONLINE) show(LanguageManager.get("irc.login_first"));
        else if (!RequestRules.validModeration(request)) show(LanguageManager.get("irc.moderation_invalid"));
        else {
            current.pendingTargets.addLast(request.target.toLowerCase(Locale.ROOT));
            current.watch(current.client.moderate(request));
        }
    }

    public static void logout() {
        if (current == null || current.state != State.ONLINE) {
            if (!hasSession()) notifyUser(LanguageManager.get("irc.not_logged_in"));
            else notifyUser(LanguageManager.get("irc.please_wait"));
            return;
        }
        current.state = State.LOGGING_OUT;
        status = LanguageManager.get("irc.logging_out");
        current.watch(current.client.logout());
    }

    public static void openLogin(boolean register) {
        if (hasSession()) {
            show(LanguageManager.get("irc.logout_first"));
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        var parent = level == null ? minecraft.gui.screen() : null;
        minecraft.schedule(() -> {
            if (minecraft.level == level && minecraft.gui.screen() == parent && !hasSession()) {
                minecraft.gui.setScreen(new IRCLoginScreen(register, parent));
            }
        });
    }

    public static void authenticate(boolean register, String username, int[] password, int length, String email, String inviteCode) {
        if (hasSession()) return;
        boolean validPassword = register
                ? CredentialRules.validPassword(password, length)
                : CredentialRules.validLoginPassword(password, length);
        if (!CredentialRules.validUsername(username) || !validPassword) {
            updateStatus(LanguageManager.get("irc.credentials_invalid"));
            return;
        }
        String address = Objects.requireNonNullElse(email, "").strip();
        String code = Objects.requireNonNullElse(inviteCode, "").strip();
        if (register && (!RequestRules.validEmail(address) || !RequestRules.validInviteCode(code))) {
            updateStatus(LanguageManager.get("irc.registration_invalid"));
            return;
        }
        IRCGame session = connect();
        if (session != current) return;
        session.state = State.AUTHENTICATING;
        session.username = username.toLowerCase(Locale.ROOT);
        session.pendingPassword = Arrays.copyOf(password, length);
        updateStatus(register ? LanguageManager.get("irc.registering") : LanguageManager.get("irc.logging_in"));
        session.ready.thenRun(() -> session.dispatch(() -> {
            String secret;
            try {
                secret = new String(session.pendingPassword, 0, session.pendingPassword.length);
            } finally {
                session.clearPassword();
            }
            session.watch(register ? session.client.register(session.username, secret, address, code)
                    : session.client.login(session.username, secret));
        }));
    }

    private static String connectionError(Throwable failure) {
        boolean tls = false;
        Throwable root = failure;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            root = cause;
            switch (cause) {
                case FileNotFoundException _ -> {
                    return LanguageManager.get("irc.cert_missing");
                }
                case CertificateException _ -> {
                    return Boolean.parseBoolean(System.getenv("FLOAT_IRC_LOCAL"))
                            ? LanguageManager.get("irc.cert_local") : LanguageManager.get("irc.cert_server");
                }
                case UnknownHostException _ -> {
                    return LanguageManager.get("irc.dns_failed");
                }
                case ConnectException _ -> {
                    return LanguageManager.get("irc.connect_failed");
                }
                case SSLException _ -> tls = true;
                default -> {
                }
            }
        }
        root.printStackTrace();
        return LanguageManager.get(tls ? "irc.tls_failed" : "irc.connection_error").formatted(root.getClass().getSimpleName());
    }

    private void clearPassword() {
        if (pendingPassword != null) Arrays.fill(pendingPassword, 0);
        pendingPassword = null;
    }

    private void watch(CompletableFuture<Void> operation) {
        operation.whenComplete((ignored, failure) -> {
            if (failure != null) dispatch(() -> finish(LanguageManager.get("irc.send_failed").formatted(failure.getClass().getSimpleName())));
        });
    }

    private void dispatch(Runnable task) {
        Minecraft.getInstance().execute(() -> {
            if (current == this) task.run();
        });
    }

    private void becomeGuest(String text) {
        state = State.GUEST;
        username = null;
        pendingTargets.clear();
        updateStatus(text);
    }

    private void receive(S2CMessage message) {
        if (message instanceof S2CAcceptedMessage accepted) {
            switch (accepted.type) {
                case LOGIN -> {
                    state = State.ONLINE;
                    updateStatus(LanguageManager.get("irc.logged_in").formatted(username));
                }
                case LOGOUT -> becomeGuest(LanguageManager.get("irc.logged_out"));
                case REGISTER -> becomeGuest(LanguageManager.get("irc.registered").formatted(username));
                case MOD -> {
                    String target = pendingTargets.pollFirst();
                    notifyUser(target == null ? LanguageManager.get("irc.mod_success") : LanguageManager.get("irc.mod_target").formatted(target));
                }
                case UNMUTED -> notifyUser(LanguageManager.get("irc.unmuted"));
            }
        } else if (message instanceof S2CDeniedMessage denied) {
            String text = denialText(denied);
            if (state == State.AUTHENTICATING || denied.type() == S2CDeniedMessage.Type.LOGIN_REQUIRED) {
                becomeGuest(text);
                return;
            }
            switch (denied.type()) {
                case MOD_PERMISSION_DENIED, PLAYER_NOT_FOUND, PLAYER_OFFLINE, SELF_TARGET, TARGET_CHANGED,
                     INVALID_REQUEST, INVALID_USERNAME, INVALID_DURATION, INVALID_REASON, MOD_RATE_LIMITED,
                     SESSION_EXPIRED -> pendingTargets.pollFirst();
                default -> {}
            }
            notifyUser(text);
        } else if (message instanceof S2CKickMessage kick) {
            finish(kickText(kick));
        } else if (message instanceof S2CChatMessage chat) {
            if (Minecraft.getInstance().level == null) return;
            if (!CredentialRules.validUsername(chat.username) || !RequestRules.validText(chat.text)) return;
            PlayerUtil.addMessage(formatChat(chat), "IRC");
        }
    }

    private static Component formatChat(S2CChatMessage chat) {
        boolean admin = chat.userRank == S2CChatMessage.UserRank.ADMIN;
        String name = chat.playerInGameName;
        Component body = Component.literal(chat.text).withColor(TextColor.WHITE);
        if (RequestRules.validGameName(name) && !name.isEmpty() && !name.equalsIgnoreCase(chat.username)) {
            body = Component.translatableWithFallback("floatclient_nextgen.irc.chat.game_name",
                    LanguageManager.get("irc.chat.game_name"), name, body).withColor(TextColor.GRAY);
        }
        var line = Component.translatableWithFallback("floatclient_nextgen.irc.chat.message",
                LanguageManager.get("irc.chat.message"), chat.username, body);
        if (!admin) return line.withColor(TextColor.GRAY);
        return Component.translatableWithFallback("floatclient_nextgen.irc.chat.admin",
                LanguageManager.get("irc.chat.admin"), line).withColor(TextColor.RED);
    }

    private static String denialText(S2CDeniedMessage denied) {
        return switch (denied.type()) {
            case MOD_PERMISSION_DENIED -> LanguageManager.get("irc.permission_denied");
            case LOGIN_WRONG_CREDENTIALS -> LanguageManager.get("irc.wrong_credentials");
            case LOGIN_BANNED -> LanguageManager.get("irc.login_banned").formatted(duration(denied.duration()));
            case REGISTER_DUPLICATED -> LanguageManager.get("irc.duplicate");
            case REGISTER_ILLEGAL_EMAIL -> LanguageManager.get("irc.invalid_email");
            case PLAYER_NOT_FOUND -> LanguageManager.get("irc.player_missing");
            case PLAYER_OFFLINE -> LanguageManager.get("irc.player_offline");
            case SELF_TARGET -> LanguageManager.get("irc.self_target");
            case TARGET_CHANGED -> LanguageManager.get("irc.target_changed");
            case INVALID_REQUEST -> LanguageManager.get("irc.invalid_request");
            case INVALID_USERNAME -> LanguageManager.get("irc.invalid_username");
            case INVALID_DURATION -> LanguageManager.get("irc.invalid_duration");
            case INVALID_REASON -> LanguageManager.get("irc.invalid_reason");
            case INVALID_CHAT -> LanguageManager.get("irc.invalid_chat");
            case INVALID_GAME_NAME -> LanguageManager.get("irc.invalid_game_name");
            case CHAT_RATE_LIMITED -> LanguageManager.get("irc.chat_rate");
            case MOD_RATE_LIMITED -> LanguageManager.get("irc.mod_rate");
            case ALREADY_LOGGED_IN -> LanguageManager.get("irc.already_logged_in");
            case SESSION_EXPIRED -> LanguageManager.get("irc.expired");
            case MUTED -> LanguageManager.get("irc.muted").formatted(duration(denied.duration()));
            case MUTE_APPLIED -> LanguageManager.get("irc.mute_applied").formatted(duration(denied.duration()), reason(denied.reason()));
            case LOGIN_REQUIRED -> LanguageManager.get("irc.login_required");
            case INVALID_INVITE_CODE -> LanguageManager.get("irc.invalid_invite");
        };
    }

    private static String kickText(S2CKickMessage kick) {
        return switch (kick.type()) {
            case KICKED -> LanguageManager.get("irc.kicked").formatted(reason(kick.reason()));
            case BANNED -> LanguageManager.get("irc.banned").formatted(duration(kick.duration()), reason(kick.reason()));
            case LOGIN_TIMEOUT -> LanguageManager.get("irc.timeout");
            case SERVICE_UNAVAILABLE -> LanguageManager.get("irc.unavailable");
            case INVALID_REQUEST -> LanguageManager.get("irc.invalid_disconnect");
            case LOGIN_REQUIRED -> LanguageManager.get("irc.login_required");
            case LOGOUT -> LanguageManager.get("irc.logout_ack");
            case AUTH_RATE_LIMITED -> LanguageManager.get("irc.auth_rate");
            case INVALID_CREDENTIALS -> LanguageManager.get("irc.invalid_credentials");
            case REPLACED -> LanguageManager.get("irc.replaced");
            case SESSION_EXPIRED -> LanguageManager.get("irc.expired");
        };
    }

    private static String duration(long seconds) {
        return seconds == -1 ? LanguageManager.get("irc.permanent") : LanguageManager.get("irc.remaining").formatted(seconds);
    }

    private static String reason(String reason) {
        return reason == null || reason.isBlank() ? "" : LanguageManager.get("irc.reason").formatted(reason);
    }

    private static void notifyUser(String text) {
        if (Minecraft.getInstance().level == null) status = text;
        else show(text);
    }

    private static void show(String text) {
        if (Minecraft.getInstance().level != null) PlayerUtil.addMessage(Component.literal(text), "IRC");
    }

    private static void updateStatus(String text) {
        status = text;
        show(text);
    }

    private static void finish(String text) {
        boolean guest = current.state == State.GUEST;
        disconnect();
        retryTicks = 20 * 30;
        if (guest) status = text;
        else updateStatus(text);
    }

    private static void disconnect() {
        IRCGame session = current;
        current = null;
        status = LanguageManager.get("irc.offline");
        if (session != null) {
            session.clearPassword();
            session.client.close();
        }
    }

    public static void shutdown() {
        disconnect();
        if (Minecraft.getInstance().gui.screen() instanceof IRCLoginScreen screen) screen.onClose();
    }
}
