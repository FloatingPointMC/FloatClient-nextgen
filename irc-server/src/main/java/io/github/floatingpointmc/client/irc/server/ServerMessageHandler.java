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

package io.github.floatingpointmc.client.irc.server;

import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.irc.common.c2s.C2SChatMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLoginMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLogoutMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage.Type;
import io.github.floatingpointmc.client.irc.common.c2s.C2SRegisterMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.fpt.protocol.message.Message;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import io.github.floatingpointmc.fpt.server.FPTServer;
import io.github.floatingpointmc.fpt.server.ServerHandler;
import io.github.floatingpointmc.fpt.transport.Connection;
import lombok.extern.log4j.Log4j2;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

@Log4j2
public final class ServerMessageHandler implements ServerHandler, AutoCloseable {
    private record Invalid(S2CDeniedMessage.Type error) implements Message {}
    private record PendingCleanup(long accountId, String username, long banEpoch, long createdNanos) {}
    record ModerationResult(S2CDeniedMessage.Type denial, String warning) {}
    record ConsoleOutcome(String error, String warning) {}
    record OnlineUser(String username, boolean admin) {}
    record OnlineSnapshot(int onlineCount, List<OnlineUser> users) {}
    private static final int KEEP_ALIVE_TICKS = 20;
    private static final int MAX_MISSED_REPLIES = 15;
    private static final int SESSION_CHECK_TICKS = 100;
    private static final long CLEANUP_RETRY_MAX_AGE_NANOS = TimeUnit.SECONDS.toNanos(65);
    private final Storage storage;
    private final SessionStore sessions;
    private final Sanctions sanctions;
    private final ConcurrentHashMap<Connection, Peer> peers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Peer> online = new ConcurrentHashMap<>();
    private final Object[] locks = new Object[1024];
    private final Set<Long> adminIds = ConcurrentHashMap.newKeySet();
    private final AtomicLong sessionEpochCounter = new AtomicLong();
    private final ConcurrentHashMap<Long, Long> sessionEpochs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, PendingCleanup> pendingCleanups = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<OnlineSnapshot>> onlineListeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean cleanupRunning = new AtomicBoolean();
    private final Object crossAccountLock = new Object();
    private final Semaphore work = new Semaphore(8, true);
    private final ExecutorService workers = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("IRC peer ", 1).factory());
    private volatile boolean closed;
    private long ticks;

    public ServerMessageHandler(Storage storage, Sessions sessions, Sanctions sanctions) {
        this(storage, (SessionStore) sessions, sanctions);
    }

    ServerMessageHandler(Storage storage, SessionStore sessions, Sanctions sanctions) {
        this.storage = storage;
        this.sessions = sessions;
        this.sanctions = sanctions;
        adminIds.addAll(storage.loadAdminIds());
        Arrays.setAll(locks, index -> new Object());
    }

    private int lockIndex(String name) {
        return Math.floorMod(name.hashCode(), locks.length);
    }

    private Object lock(String name) {
        return locks[lockIndex(name)];
    }

    @Override
    public synchronized void onConnectionActive(@NotNull FPTServer server, @NotNull Connection connection) {
        if (closed || peers.size() >= 512) {
            connection.close();
            return;
        }
        var peer = new Peer(connection);
        if (peers.putIfAbsent(connection, peer) == null) workers.execute(peer);
    }

    @Override
    public void onConnectionInactive(@NotNull FPTServer server, @NotNull Connection connection) {
        var peer = peers.get(connection);
        if (peer != null) peer.stop();
    }

    @Override
    public void onMessage(@NotNull FPTServer server, @NotNull Connection connection, @NotNull Message message) {
        var peer = peers.get(connection);
        if (peer == null || peer.stopped) {
            clearCredentials(message);
            return;
        }
        if (message instanceof C2SKeepAliveMessage keepAlive) {
            peer.acknowledge(keepAlive.id);
            return;
        }
        Message request = preprocess(message);
        clearCredentials(message);
        if (!peer.enqueue(request)) {
            clearCredentials(request);
            peer.disconnect();
        }
    }

    private static Message preprocess(Message message) {
        if (message instanceof C2SLoginMessage login) {
            if (!CredentialRules.validUsername(login.username) || !CredentialRules.validLoginPassword(login.password)) {
                return new C2SLoginMessage();
            }
            return new C2SLoginMessage(login.username, login.password);
        }
        if (message instanceof C2SRegisterMessage register) {
            if (!CredentialRules.validUsername(register.username) || !CredentialRules.validPassword(register.password)) {
                return new C2SRegisterMessage();
            }
            return new C2SRegisterMessage(register.username, register.password,
                    RequestRules.validEmail(register.email) ? register.email : null,
                    RequestRules.validInviteCode(register.inviteCode) ? "" : null);
        }
        if (message instanceof C2SChatMessage chat) {
            if (!RequestRules.validText(chat.text)) return new Invalid(S2CDeniedMessage.Type.INVALID_CHAT);
            if (!RequestRules.validGameName(chat.inGameName)) return new Invalid(S2CDeniedMessage.Type.INVALID_GAME_NAME);
            return new C2SChatMessage(chat.inGameName, chat.text);
        }
        if (message instanceof C2SModMessage mod) return new Moderation(mod);
        if (message instanceof C2SLogoutMessage) return message;
        return new Invalid(S2CDeniedMessage.Type.INVALID_REQUEST);
    }

    private static void clearCredentials(Message message) {
        if (message instanceof C2SLoginMessage login) login.password = null;
        if (message instanceof C2SRegisterMessage register) {
            register.password = null;
            register.inviteCode = "";
        }
    }

    void tick() {
        long currentTick = ++ticks;
        boolean heartbeat = currentTick % KEEP_ALIVE_TICKS == 0;
        for (Peer peer : peers.values()) {
            try {
                peer.tick(heartbeat);
            } catch (RuntimeException failure) {
                log.warn("IRC tick failed for connection", failure);
                peer.stop();
            }
        }
        if (!closed && currentTick % SESSION_CHECK_TICKS == 0 && !pendingCleanups.isEmpty()
                && cleanupRunning.compareAndSet(false, true)) {
            workers.execute(() -> {
                try {
                    retryPendingCleanups();
                } finally {
                    cleanupRunning.set(false);
                }
            });
        }
    }

    int pendingCleanupCount() {
        return pendingCleanups.size();
    }

    void retryPendingCleanups() {
        long now = System.nanoTime();
        for (var entry : pendingCleanups.entrySet()) {
            PendingCleanup pending = entry.getValue();
            if (now - pending.createdNanos >= CLEANUP_RETRY_MAX_AGE_NANOS) {
                pendingCleanups.remove(entry.getKey(), pending);
                continue;
            }
            synchronized (lock(pending.username)) {
                if (pendingCleanups.get(pending.accountId) != pending) continue;
                long currentEpoch = sessionEpochs.getOrDefault(pending.accountId, 0L);
                if (currentEpoch != pending.banEpoch || online.get(pending.username) != null) {
                    // A newer legitimate session was issued (e.g. after unban and re-login); never revoke it.
                    pendingCleanups.remove(pending.accountId, pending);
                    continue;
                }
                try {
                    sessions.invalidate(pending.accountId);
                    pendingCleanups.remove(pending.accountId, pending);
                    log.info("已完成账号 {} 的延迟会话清理", pending.username);
                } catch (RuntimeException failure) {
                    log.warn("延迟会话清理仍失败（账号 {}）：{}", pending.username, failure.getClass().getSimpleName());
                }
            }
        }
    }

    @Override
    public void close() {
        synchronized (this) {
            closed = true;
            workers.shutdown();
        }
        peers.values().forEach(Peer::disconnect);
        workers.close();
    }

    OnlineSnapshot onlineSnapshot() {
        List<OnlineUser> users = new ArrayList<>();
        for (Peer peer : online.values()) {
            String username = peer.name;
            if (username != null && !peer.stopped) {
                users.add(new OnlineUser(username, adminIds.contains(peer.id)));
            }
        }
        users.sort(Comparator.comparing(OnlineUser::admin).reversed().thenComparing(OnlineUser::username));
        return new OnlineSnapshot(users.size(), List.copyOf(users));
    }

    AutoCloseable addOnlineListener(Consumer<OnlineSnapshot> listener) {
        onlineListeners.add(listener);
        return () -> onlineListeners.remove(listener);
    }

    private void notifyOnlineChanged() {
        if (onlineListeners.isEmpty()) return;
        OnlineSnapshot snapshot = onlineSnapshot();
        for (Consumer<OnlineSnapshot> listener : onlineListeners) {
            try {
                listener.accept(snapshot);
            } catch (RuntimeException ignored) {
                // Never let a web console subscriber disrupt IRC traffic.
            }
        }
    }

    String setOperator(String username, boolean enabled) {
        if (!CredentialRules.validUsername(username)) return "用户名无效";
        String name = username.toLowerCase(Locale.ROOT);
        boolean changed;
        synchronized (lock(name)) {
            if (closed) throw new IllegalStateException("服务已关闭");
            var account = storage.find(name);
            if (account == null) return "账号不存在";
            storage.setOperator(account.id(), enabled);
            changed = enabled ? adminIds.add(account.id()) : adminIds.remove(account.id());
        }
        if (changed && online.containsKey(name)) {
            notifyOnlineChanged();
        }
        return null;
    }

    public void moderate(String username, boolean ban, boolean revoke, long seconds, String reason) {
        var action = ban ? (revoke ? Type.UNBAN : Type.BAN) : (revoke ? Type.UNMUTE : Type.MUTE);
        var failure = moderate(new Moderation(action, username, seconds, reason));
        if (failure != null) throw new IllegalArgumentException(failure);
    }

    String moderate(Moderation command) {
        return moderateForConsole(command).error();
    }

    ConsoleOutcome moderateForConsole(Moderation command) {
        var result = moderateWithOutcome(command, null);
        if (result.denial() == null) {
            return new ConsoleOutcome(null, result.warning());
        }
        String error = switch (result.denial()) {
            case INVALID_USERNAME -> "用户名无效";
            case INVALID_DURATION -> command.type() == Type.BAN || command.type() == Type.MUTE
                    ? "时长需为 -1（永久）或 1–315360000 秒" : "该操作的时长必须为 0";
            case INVALID_REASON -> "原因需为 1–256 个有效字符";
            case PLAYER_NOT_FOUND -> "账号不存在";
            case PLAYER_OFFLINE -> "目标不在线";
            case TARGET_CHANGED -> "目标账号已变更";
            case SELF_TARGET -> "不能对自己执行管理操作";
            case SESSION_EXPIRED -> "会话已失效";
            default -> "管理操作无效";
        };
        return new ConsoleOutcome(error, null);
    }

    private ModerationResult moderateWithOutcome(Moderation command, Peer actor) {
        if (command.error() != null) return new ModerationResult(command.error(), null);
        String name = command.username().toLowerCase(Locale.ROOT);
        int targetIndex = lockIndex(name);
        int actorIndex = actor == null ? targetIndex : lockIndex(actor.name);
        synchronized (locks[Math.min(actorIndex, targetIndex)]) {
            if (actorIndex == targetIndex) return moderateLocked(command, actor, name);
            synchronized (locks[Math.max(actorIndex, targetIndex)]) {
                return moderateLocked(command, actor, name);
            }
        }
    }

    private ModerationResult moderateLocked(Moderation command, Peer actor, String name) {
        if (closed) throw new IllegalStateException("服务已关闭");
        if (actor != null && !actor.current()) return new ModerationResult(S2CDeniedMessage.Type.SESSION_EXPIRED, null);
        // The console can revoke permissions between the initial check and acquiring both account locks.
        if (actor != null && !adminIds.contains(actor.id)) return new ModerationResult(S2CDeniedMessage.Type.MOD_PERMISSION_DENIED, null);
        long seconds = command.seconds();
        var action = command.type();
        boolean revoke = action == Type.UNBAN || action == Type.UNMUTE;
        boolean ban = action == Type.BAN || action == Type.UNBAN;
        String detail = command.reason();
        var account = storage.find(name);
        if (account == null) return new ModerationResult(S2CDeniedMessage.Type.PLAYER_NOT_FOUND, null);
        long id = account.id();
        if (actor != null && actor.id == id) return new ModerationResult(S2CDeniedMessage.Type.SELF_TARGET, null);
        var peer = online.get(name);
        if (peer != null && peer.id != id) return new ModerationResult(S2CDeniedMessage.Type.TARGET_CHANGED, null);
        if (action == Type.KICK && (peer == null || !peer.current())) return new ModerationResult(S2CDeniedMessage.Type.PLAYER_OFFLINE, null);
        if (actor != null && !actor.current()) return new ModerationResult(S2CDeniedMessage.Type.SESSION_EXPIRED, null);
        if (action == Type.KICK) {
            peer.terminate(new S2CKickMessage(S2CKickMessage.Type.KICKED, 0, detail));
            return new ModerationResult(null, null);
        }
        long operator = actor == null ? 0 : actor.id;
        if (revoke) sanctions.revoke(id, ban, operator);
        else sanctions.apply(id, ban, seconds == -1 ? 0 : seconds, detail, operator);
        String warning = null;
        if (ban && !revoke) {
            if (peer != null) peer.checkBan();
            long banEpoch = sessionEpochs.getOrDefault(id, 0L);
            try {
                sessions.invalidate(id);
                pendingCleanups.remove(id);
            } catch (RuntimeException failure) {
                PendingCleanup cleanup = new PendingCleanup(id, name, banEpoch, System.nanoTime());
                pendingCleanups.merge(id, cleanup, (existing, replacement) ->
                        replacement.banEpoch >= existing.banEpoch ? replacement : existing);
                warning = "封禁已在数据库生效，但 Redis 会话清理失败（" + failure.getClass().getSimpleName()
                        + "）；无需重复封禁，已加入待重试清理";
                if (actor != null) log.warn("{}", warning);
            }
        } else if (!ban && peer != null && peer.current()) {
            peer.setMuted(sanctions.status(id, false), true);
        }
        return new ModerationResult(null, warning);
    }

    private final class Peer implements Runnable {
        private final Connection connection;
        private final ArrayDeque<Message> queue = new ArrayDeque<>(16);
        private int ready;
        private int idleTicks;
        private long sent;
        private long acknowledged;
        private final AtomicInteger pendingWrites = new AtomicInteger();
        private volatile boolean stopped;
        private volatile String name;
        private long id;
        private String token;
        private boolean muted;

        Peer(Connection connection) {
            this.connection = connection;
        }

        private boolean active() {
            return !closed && !stopped && connection.isActive();
        }

        private synchronized boolean enqueue(Message message) {
            return !stopped && queue.size() < 16 && queue.offer(message);
        }

        private synchronized void acknowledge(long reply) {
            if (reply > acknowledged && reply <= sent) acknowledged = reply;
        }

        private void tick(boolean heartbeat) {
            long challenge = 0;
            synchronized (this) {
                if (stopped) return;
                ready = queue.size();
                if (ready > 0 || (name != null && ++idleTicks >= SESSION_CHECK_TICKS)) notifyAll();
                if (heartbeat && sent - acknowledged < MAX_MISSED_REPLIES) challenge = ++sent;
            }
            if (heartbeat) {
                if (challenge == 0) disconnect();
                else send(new S2CKeepAliveMessage(challenge));
            }
        }

        private synchronized Message nextMessage() throws InterruptedException {
            while (!stopped && ready == 0 && (name == null || idleTicks < SESSION_CHECK_TICKS)) wait();
            idleTicks = 0;
            if (stopped || ready == 0) return null;
            ready--;
            return queue.remove();
        }

        private void stop() {
            boolean removed;
            synchronized (this) {
                stopped = true;
                String username = name;
                removed = username != null && online.remove(username, this);
                queue.forEach(ServerMessageHandler::clearCredentials);
                queue.clear();
                notifyAll();
            }
            if (removed) notifyOnlineChanged();
        }

        private void disconnect() {
            stop();
            connection.close();
        }

        private void send(S2CMessage response) {
            if (!active()) return;
            if (pendingWrites.incrementAndGet() > 64) {
                pendingWrites.decrementAndGet();
                disconnect();
                return;
            }
            try {
                connection.sendAsync(response).whenComplete((ignored, failure) -> {
                    pendingWrites.decrementAndGet();
                    if (failure != null) disconnect();
                });
            } catch (RuntimeException failure) {
                pendingWrites.decrementAndGet();
                disconnect();
            }
        }

        private void terminate(S2CKickMessage.Type type) {
            terminate(new S2CKickMessage(type));
        }

        private void terminate(S2CKickMessage result) {
            stop();
            try {
                connection.sendAsync(result).toCompletableFuture().orTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                        .whenComplete((ignored, _) -> connection.close());
            } catch (RuntimeException failure) {
                connection.close();
            }
        }

        @Override
        public void run() {
            try {
                while (active()) {
                    Message message = nextMessage();
                    if (!active()) {
                        clearCredentials(message);
                        break;
                    }
                    if (name != null && (message instanceof C2SChatMessage
                            || message instanceof Moderation && adminIds.contains(id))) {
                        synchronized (crossAccountLock) {
                            execute(message);
                        }
                    } else {
                        execute(message);
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException failure) {
                log.warn("IRC request failed: {}", failure.getClass().getSimpleName());
                if (active()) terminate(S2CKickMessage.Type.SERVICE_UNAVAILABLE);
            } finally {
                stop();
                try {
                    if (name != null) {
                        synchronized (lock(name)) {
                            unbind();
                        }
                    }
                } catch (RuntimeException failure) {
                    log.warn("IRC session cleanup failed");
                } finally {
                    peers.remove(connection, this);
                }
            }
        }

        private void execute(Message message) throws InterruptedException {
            try {
                if (!active()) return;
                work.acquire();
                try {
                    if (active()) process(message);
                } finally {
                    work.release();
                }
            } finally {
                clearCredentials(message);
            }
        }

        private void process(Message message) {
            if (name == null) {
                if (message instanceof C2SLoginMessage login) {
                    authenticate(login.username, login.password, null);
                } else if (message instanceof C2SRegisterMessage register) {
                    authenticate(register.username, register.password, register);
                } else {
                    send(new S2CDeniedMessage(S2CDeniedMessage.Type.LOGIN_REQUIRED));
                }
                return;
            }
            if (message instanceof Moderation command) {
                handleModeration(command);
                return;
            }
            synchronized (lock(name)) {
                if (!current()) return;
                switch (message) {
                    case C2SChatMessage chat -> chat(chat.inGameName, chat.text);
                    case C2SLogoutMessage _ -> {
                        unbind();
                        send(new S2CAcceptedMessage(S2CAcceptedMessage.Type.LOGOUT));
                    }
                    case Invalid(S2CDeniedMessage.Type error) -> send(new S2CDeniedMessage(error));
                    case null -> setMuted(sanctions.status(id, false), false);
                    default -> send(new S2CDeniedMessage(S2CDeniedMessage.Type.ALREADY_LOGGED_IN));
                }
            }
        }

        private void handleModeration(Moderation command) {
            synchronized (lock(name)) {
                if (!current()) return;
                if (!sessions.allow("moderation:" + id, 5, 10)) {
                    send(new S2CDeniedMessage(S2CDeniedMessage.Type.MOD_RATE_LIMITED));
                    return;
                }
                if (!adminIds.contains(id)) {
                    send(new S2CDeniedMessage(S2CDeniedMessage.Type.MOD_PERMISSION_DENIED));
                    return;
                }
            }
            var result = moderateWithOutcome(command, this);
            if (result.denial() != null) send(new S2CDeniedMessage(result.denial()));
            else send(new S2CAcceptedMessage(S2CAcceptedMessage.Type.MOD));
        }

        private void authenticate(String accountName, String password, C2SRegisterMessage registration) {
            var address = connection.getRemoteAddress();
            String ip = address instanceof InetSocketAddress socket && socket.getAddress() != null
                    ? socket.getAddress().getHostAddress() : "unknown";
            if (!sessions.allow("auth:ip:" + ip, 20, 60)) {
                terminate(S2CKickMessage.Type.AUTH_RATE_LIMITED);
                return;
            }
            if (accountName == null || password == null) {
                terminate(S2CKickMessage.Type.INVALID_CREDENTIALS);
                return;
            }
            String username = accountName.toLowerCase(Locale.ROOT);
            if (!sessions.allow("auth:name:" + username, 8, 60)
                    || registration != null && !sessions.allow("register:ip:" + ip, 5, 600)) {
                terminate(S2CKickMessage.Type.AUTH_RATE_LIMITED);
                return;
            }
            if (registration != null && registration.email == null) {
                send(new S2CDeniedMessage(S2CDeniedMessage.Type.REGISTER_ILLEGAL_EMAIL));
                return;
            }
            if (registration != null && registration.inviteCode == null) {
                send(new S2CDeniedMessage(S2CDeniedMessage.Type.INVALID_INVITE_CODE));
                return;
            }
            synchronized (lock(username)) {
                if (!active()) return;
                if (registration != null) {
                    String hash = Auth.hash(password);
                    if (!active()) return;
                    if (storage.create(username, hash, registration.email)) {
                        send(new S2CAcceptedMessage(S2CAcceptedMessage.Type.REGISTER));
                    } else {
                        send(new S2CDeniedMessage(S2CDeniedMessage.Type.REGISTER_DUPLICATED));
                    }
                    return;
                }
                var account = storage.find(username);
                if (account == null || !Auth.verify(password, account.passwordHash())) {
                    send(new S2CDeniedMessage(S2CDeniedMessage.Type.LOGIN_WRONG_CREDENTIALS));
                    return;
                }
                long accountId = account.id();
                var ban = sanctions.status(accountId, true);
                if (ban.seconds() != 0) {
                    send(new S2CDeniedMessage(S2CDeniedMessage.Type.LOGIN_BANNED, ban.seconds()));
                    return;
                }
                var initialMute = sanctions.status(accountId, false);
                if (!active()) return;
                String issuedToken = sessions.issue(accountId);
                if (issuedToken == null || issuedToken.isBlank()) throw new IllegalStateException("Missing session");
                long newEpoch = sessionEpochCounter.incrementAndGet();
                sessionEpochs.put(accountId, newEpoch);
                pendingCleanups.computeIfPresent(accountId, (_, pending) -> pending.banEpoch < newEpoch ? null : pending);
                id = accountId;
                token = issuedToken;
                name = username;
                Peer previous;
                synchronized (this) {
                    if (!active()) return;
                    previous = online.put(name, this);
                }
                if (previous != null) previous.terminate(S2CKickMessage.Type.REPLACED);
                notifyOnlineChanged();
                send(new S2CAcceptedMessage(S2CAcceptedMessage.Type.LOGIN));
                setMuted(initialMute, false);
            }
        }

        private boolean checkBan() {
            var ban = sanctions.status(id, true);
            if (ban.seconds() == 0) return false;
            terminate(new S2CKickMessage(S2CKickMessage.Type.BANNED, ban.seconds(), ban.reason()));
            return true;
        }

        private boolean current() {
            if (!active() || online.get(name) != this || checkBan()) return false;
            if (!sessions.valid(id, token)) {
                terminate(S2CKickMessage.Type.SESSION_EXPIRED);
                return false;
            }
            return active();
        }

        private void setMuted(Sanctions.Status mute, boolean force) {
            boolean blocked = mute.seconds() != 0;
            if (!force && muted == blocked) return;
            muted = blocked;
            if (blocked) send(new S2CDeniedMessage(S2CDeniedMessage.Type.MUTE_APPLIED, mute.seconds(), mute.reason()));
            else send(new S2CAcceptedMessage(S2CAcceptedMessage.Type.UNMUTED));
        }

        private void chat(String inGameName, String text) {
            var mute = sanctions.status(id, false);
            if (mute.seconds() != 0) {
                muted = true;
                send(new S2CDeniedMessage(S2CDeniedMessage.Type.MUTED, mute.seconds()));
                return;
            }
            setMuted(mute, false);
            if (!sessions.allow("chat:" + id, 5, 10)) {
                send(new S2CDeniedMessage(S2CDeniedMessage.Type.CHAT_RATE_LIMITED));
                return;
            }
            var rank = adminIds.contains(id) ? S2CChatMessage.UserRank.ADMIN : S2CChatMessage.UserRank.USER;
            var response = new S2CChatMessage(rank, name, inGameName, text);
            String gameName = inGameName.isEmpty() || inGameName.equalsIgnoreCase(name) ? "" : "[" + inGameName + "] ";
            log.info("[IRC] {}<{}> {}{}", rank == S2CChatMessage.UserRank.ADMIN ? "[Admin] " : "", name, gameName, text);
            for (Peer recipient : peers.values()) {
                recipient.send(response);
            }
        }

        private void unbind() {
            String currentName = name;
            boolean removed = currentName != null && online.remove(currentName, this);
            name = null;
            muted = false;
            String previous = token;
            token = null;
            sessions.revoke(id, previous);
            id = 0;
            if (removed) notifyOnlineChanged();
        }
    }
}
