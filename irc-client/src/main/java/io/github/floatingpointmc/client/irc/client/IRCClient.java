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

package io.github.floatingpointmc.client.irc.client;

import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.IRC;
import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.irc.common.c2s.C2SChatMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLoginMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLogoutMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SRegisterMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKeepAliveMessage;
import io.github.floatingpointmc.fpt.client.ClientHandler;
import io.github.floatingpointmc.fpt.client.FPTClient;
import io.github.floatingpointmc.fpt.client.FPTClientFactory;
import io.github.floatingpointmc.fpt.protocol.message.Message;
import io.github.floatingpointmc.fpt.protocol.message.impl.C2SMessage;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import io.github.floatingpointmc.fpt.transport.Connection;
import io.github.floatingpointmc.fpt.transport.netty.websocket.WebSocketTransport;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;

import java.io.EOFException;
import java.io.FileNotFoundException;
import java.net.SocketTimeoutException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class IRCClient implements AutoCloseable {
    public static final long DEFAULT_KEEP_ALIVE_TIMEOUT_MILLIS = 15_000L;
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "IRC keep-alive watchdog");
        thread.setDaemon(true);
        return thread;
    });

    private final String host;
    private final int port;
    private final Consumer<S2CMessage> onResponse;
    private final Consumer<Throwable> onDisconnect;
    private final long keepAliveTimeoutMillis;
    private final long keepAliveTimeoutNanos;
    private final X509Certificate localTrustOverride;
    private Thread connector;
    private Connection connection;
    private ScheduledFuture<?> watchdogTask;
    private volatile long lastActivityNanos;
    private boolean closed;

    public IRCClient(String host, int port, Consumer<S2CMessage> onResponse, Consumer<Throwable> onDisconnect) {
        this(host, port, onResponse, onDisconnect, DEFAULT_KEEP_ALIVE_TIMEOUT_MILLIS, null);
    }

    IRCClient(String host, int port, Consumer<S2CMessage> onResponse, Consumer<Throwable> onDisconnect,
              long keepAliveTimeoutMillis, X509Certificate localTrustOverride) {
        if (host == null || host.isBlank() || port < 1 || port > 65535) throw new IllegalArgumentException("Invalid IRC endpoint");
        if (keepAliveTimeoutMillis <= 0) throw new IllegalArgumentException("Keep-alive timeout must be positive");
        this.host = host;
        this.port = port;
        this.onResponse = Objects.requireNonNull(onResponse);
        this.onDisconnect = Objects.requireNonNull(onDisconnect);
        this.keepAliveTimeoutMillis = keepAliveTimeoutMillis;
        this.keepAliveTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(keepAliveTimeoutMillis);
        this.localTrustOverride = localTrustOverride;
    }

    public synchronized CompletableFuture<Void> connect() {
        if (closed || connector != null || connection != null) {
            return CompletableFuture.failedFuture(new IllegalStateException("IRC client already used"));
        }
        CompletableFuture<Void> ready = new CompletableFuture<>();
        connector = Thread.ofVirtual().name("IRC connect").start(() -> {
            try {
                var transport = new WebSocketTransport("/fpt");
                var tls = SslContextBuilder.forClient().sslProvider(SslProvider.JDK)
                        .protocols("TLSv1.3", "TLSv1.2").endpointIdentificationAlgorithm("HTTPS");
                if (host.equals("127.0.0.1") || host.equals("::1") || host.equalsIgnoreCase("localhost")) {
                    if (localTrustOverride != null) {
                        localTrustOverride.checkValidity();
                        tls.trustManager(localTrustOverride);
                    } else {
                        try (var input = IRCClient.class.getResourceAsStream("/irc_pub.pem")) {
                            if (input == null) throw new FileNotFoundException("Missing bundled IRC certificate");
                            var certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
                            certificate.checkValidity();
                            tls.trustManager(certificate);
                        }
                    }
                }
                var provider = transport.tls(tls.build());
                FPTClientFactory.create(host, port, IRC.PROTOCOL).transport(provider).handler(new Handler()).connect();
                synchronized (this) {
                    connector = null;
                    if (closed) throw new EOFException("IRC connection closed");
                }
                ready.complete(null);
            } catch (Throwable failure) {
                close();
                ready.completeExceptionally(failure);
            }
        });
        return ready;
    }

    public CompletableFuture<Void> register(String username, String password, String email, String inviteCode) {
        if (!CredentialRules.validUsername(username) || !CredentialRules.validPassword(password)) {
            return invalid("username or password");
        }
        String address = Objects.requireNonNullElse(email, "").strip();
        String code = Objects.requireNonNullElse(inviteCode, "").strip();
        if (!RequestRules.validEmail(address)) return invalid("email");
        if (!RequestRules.validInviteCode(code)) return invalid("invite code");
        return send(new C2SRegisterMessage(username.toLowerCase(Locale.ROOT), password, address, code));
    }

    public CompletableFuture<Void> login(String username, String password) {
        if (!CredentialRules.validUsername(username) || !CredentialRules.validLoginPassword(password)) {
            return invalid("username or password");
        }
        return send(new C2SLoginMessage(username.toLowerCase(Locale.ROOT), password));
    }

    private static CompletableFuture<Void> invalid(String field) {
        return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid IRC " + field));
    }

    public CompletableFuture<Void> chat(String inGameName, String text) {
        String name = Objects.requireNonNullElse(inGameName, "");
        if (!RequestRules.validGameName(name)) return invalid("game name");
        if (!RequestRules.validText(text)) return invalid("chat text");
        return send(new C2SChatMessage(name, text));
    }

    public CompletableFuture<Void> moderate(C2SModMessage request) {
        if (request == null) return invalid("moderation request");
        var packet = new C2SModMessage(request.target, request.duration, request.reason, request.type);
        if (!RequestRules.validModeration(packet)) return invalid("moderation request");
        packet.target = packet.target.toLowerCase(Locale.ROOT);
        return send(packet);
    }

    public CompletableFuture<Void> logout() {
        return send(new C2SLogoutMessage());
    }

    private synchronized CompletableFuture<Void> send(C2SMessage request) {
        if (closed || connection == null || !connection.isActive()) {
            return CompletableFuture.failedFuture(new IllegalStateException("IRC not connected"));
        }
        var sent = connection.sendAsync(request).toCompletableFuture();
        if (request instanceof C2SLoginMessage login) {
            sent.whenComplete((ignored, _) -> login.password = null);
        } else if (request instanceof C2SRegisterMessage registration) {
            sent.whenComplete((ignored, _) -> {
                registration.password = null;
                registration.inviteCode = "";
            });
        }
        return sent;
    }

    private void startWatchdogLocked() {
        cancelWatchdogLocked();
        long periodMillis = Math.max(50L, Math.min(1_000L, keepAliveTimeoutMillis / 4L));
        watchdogTask = WATCHDOG.scheduleAtFixedRate(this::checkKeepAliveTimeout,
                periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }

    private void cancelWatchdogLocked() {
        if (watchdogTask != null) {
            watchdogTask.cancel(false);
            watchdogTask = null;
        }
    }

    private void checkKeepAliveTimeout() {
        Connection active;
        synchronized (this) {
            if (closed || connection == null) {
                cancelWatchdogLocked();
                return;
            }
            if (System.nanoTime() - lastActivityNanos < keepAliveTimeoutNanos) {
                return;
            }
            closed = true;
            active = connection;
            connection = null;
            cancelWatchdogLocked();
        }
        try {
            active.close();
        } finally {
            onDisconnect.accept(new SocketTimeoutException("IRC keep-alive timed out"));
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        cancelWatchdogLocked();
        if (connector != null && connector != Thread.currentThread()) connector.interrupt();
        connector = null;
        if (connection != null) connection.close();
        connection = null;
    }

    private final class Handler implements ClientHandler {
        private long lastKeepAliveId;

        @Override
        public void onConnectionActive(FPTClient client, Connection active) {
            synchronized (IRCClient.this) {
                if (closed) {
                    active.close();
                } else {
                    connection = active;
                    lastActivityNanos = System.nanoTime();
                    startWatchdogLocked();
                }
            }
        }

        @Override
        public void onConnectionInactive(FPTClient client, Connection inactive) {
            synchronized (IRCClient.this) {
                if (closed) return;
                closed = true;
                cancelWatchdogLocked();
                connection = null;
            }
            onDisconnect.accept(new EOFException("IRC peer disconnected"));
        }

        @Override
        public void onMessage(FPTClient client, Connection source, Message message) {
            if (message instanceof S2CKeepAliveMessage keepAlive) {
                replyKeepAlive(source, keepAlive.id);
            } else if (message instanceof S2CMessage response) {
                onResponse.accept(response);
            }
        }

        private synchronized void replyKeepAlive(Connection source, long id) {
            if (id <= 0 || id <= lastKeepAliveId) return;
            lastKeepAliveId = id;
            lastActivityNanos = System.nanoTime();
            try {
                source.sendAsync(new C2SKeepAliveMessage(id)).whenComplete((ignored, failure) -> {
                    if (failure != null) source.close();
                });
            } catch (RuntimeException failure) {
                source.close();
            }
        }
    }
}
