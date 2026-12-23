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

import io.github.floatingpointmc.client.irc.common.IRC;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKeepAliveMessage;
import io.github.floatingpointmc.fpt.protocol.message.Message;
import io.github.floatingpointmc.fpt.server.FPTServer;
import io.github.floatingpointmc.fpt.server.FPTServerFactory;
import io.github.floatingpointmc.fpt.server.ServerHandler;
import io.github.floatingpointmc.fpt.transport.Connection;
import io.github.floatingpointmc.fpt.transport.netty.NettyProvider;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.MessageToMessageCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class IRCClientKeepAliveTest {
    private record TlsFixture(Path certFile, Path keyFile, X509Certificate certificate) {}

    private static TlsFixture generateSelfSignedTls(Path dir) throws Exception {
        Path p12 = dir.resolve("test.p12");
        Path certPem = dir.resolve("cert.pem");
        Path keyPem = dir.resolve("key.pem");
        String keytool = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win") ? "keytool.exe" : "keytool").toString();

        Process gen = new ProcessBuilder(keytool, "-genkeypair", "-alias", "irc", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", "7", "-storetype", "PKCS12", "-keystore", p12.toString(),
                "-storepass", "changeit", "-keypass", "changeit",
                "-dname", "CN=127.0.0.1", "-ext", "SAN=IP:127.0.0.1,DNS:localhost")
                .redirectErrorStream(true).start();
        assertEquals(0, gen.waitFor(), new String(gen.getInputStream().readAllBytes()));

        Process exp = new ProcessBuilder(keytool, "-exportcert", "-rfc", "-alias", "irc",
                "-keystore", p12.toString(), "-storepass", "changeit", "-file", certPem.toString())
                .redirectErrorStream(true).start();
        assertEquals(0, exp.waitFor(), new String(exp.getInputStream().readAllBytes()));

        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(p12)) {
            ks.load(in, "changeit".toCharArray());
        }
        Key key = ks.getKey("irc", "changeit".toCharArray());
        String b64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key.getEncoded());
        Files.writeString(keyPem, "-----BEGIN PRIVATE KEY-----\n" + b64 + "\n-----END PRIVATE KEY-----\n");

        X509Certificate cert;
        try (InputStream in = Files.newInputStream(certPem)) {
            cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
        return new TlsFixture(certPem, keyPem, cert);
    }

    private static FPTServer startPeer(TlsFixture tls, ServerHandler handler) throws Exception {
        var ws = new NettyProvider("websocket", (pipeline, client, host, port, secure, timeout) -> {
            var config = WebSocketServerProtocolConfig.newBuilder().websocketPath("/fpt")
                    .handshakeTimeoutMillis(timeout).forceCloseTimeoutMillis(timeout)
                    .maxFramePayloadLength(4096).build();
            pipeline.addLast(new HttpServerCodec(), new HttpObjectAggregator(4096),
                    new WebSocketServerProtocolHandler(config), new WebSocketFrameAggregator(4096),
                    new TestWebSocket());
        });
        var transport = ws.tls(SslContextBuilder.forServer(tls.certFile().toFile(), tls.keyFile().toFile())
                .sslProvider(SslProvider.JDK).protocols("TLSv1.3", "TLSv1.2").build());
        return FPTServerFactory.create("127.0.0.1", 0, IRC.PROTOCOL).transport(transport).handler(handler).run();
    }

    @Test
    void detectsSilentLinkAndTriggersDisconnectExactlyOnce(@TempDir Path dir) throws Exception {
        TlsFixture tls = generateSelfSignedTls(dir);
        CountDownLatch peerConnected = new CountDownLatch(1);
        FPTServer server = startPeer(tls, new ServerHandler() {
            @Override
            public void onConnectionActive(FPTServer s, Connection connection) {
                peerConnected.countDown();
            }

            @Override
            public void onConnectionInactive(FPTServer s, Connection connection) {}

            @Override
            public void onMessage(FPTServer s, Connection connection, Message message) {}
        });
        try {
            AtomicInteger disconnects = new AtomicInteger();
            CountDownLatch disconnected = new CountDownLatch(1);
            AtomicReference<Throwable> cause = new AtomicReference<>();
            try (IRCClient client = new IRCClient("127.0.0.1", server.getPort(),
                    msg -> {},
                    err -> {
                        cause.set(err);
                        disconnects.incrementAndGet();
                        disconnected.countDown();
                    },
                    600L, tls.certificate())) {
                client.connect().get(5, TimeUnit.SECONDS);
                assertTrue(peerConnected.await(5, TimeUnit.SECONDS));
                assertTrue(disconnected.await(3, TimeUnit.SECONDS),
                        "Client must detect silent link within keep-alive timeout");
                assertInstanceOf(SocketTimeoutException.class, cause.get());
                // Allow any trailing onConnectionInactive callback to fire if unguarded.
                Thread.sleep(250);
                assertEquals(1, disconnects.get(), "onDisconnect must fire exactly once");
            }
        } finally {
            server.stop();
        }
    }

    @Test
    void staysConnectedWhileReceivingKeepAlives(@TempDir Path dir) throws Exception {
        TlsFixture tls = generateSelfSignedTls(dir);
        ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor();
        AtomicLong seq = new AtomicLong();
        FPTServer server = startPeer(tls, new ServerHandler() {
            @Override
            public void onConnectionActive(FPTServer s, Connection connection) {
                sender.scheduleAtFixedRate(() -> {
                    if (connection.isActive()) {
                        connection.sendAsync(new S2CKeepAliveMessage(seq.incrementAndGet()));
                    }
                }, 100, 150, TimeUnit.MILLISECONDS);
            }

            @Override
            public void onConnectionInactive(FPTServer s, Connection connection) {}

            @Override
            public void onMessage(FPTServer s, Connection connection, Message message) {}
        });
        try {
            List<Throwable> disconnects = new CopyOnWriteArrayList<>();
            try (IRCClient client = new IRCClient("127.0.0.1", server.getPort(),
                    msg -> {}, disconnects::add, 600L, tls.certificate())) {
                client.connect().get(5, TimeUnit.SECONDS);
                Thread.sleep(1500);
                assertTrue(disconnects.isEmpty(), "Active keep-alives must prevent timeout disconnect: " + disconnects);
            }
            Thread.sleep(250);
            assertTrue(disconnects.isEmpty(), "Manual close must not trigger onDisconnect");
        } finally {
            sender.shutdownNow();
            server.stop();
        }
    }

    private static final class TestWebSocket extends MessageToMessageCodec<Object, ByteBuf> {
        private boolean upgraded;

        @Override
        public void channelActive(ChannelHandlerContext ctx) {}

        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
            if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                upgraded = true;
                ctx.fireChannelActive();
            }
            ctx.fireUserEventTriggered(evt);
        }

        @Override
        protected void encode(ChannelHandlerContext ctx, ByteBuf msg, List<Object> out) {
            out.add(new BinaryWebSocketFrame(msg.retain()));
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, Object msg, List<Object> out) throws Exception {
            if (!upgraded || !(msg instanceof BinaryWebSocketFrame frame)) {
                throw new CorruptedFrameException("Expected binary frame");
            }
            ByteBuf c = frame.content();
            var buf = c.nioBuffer(c.readerIndex(), Math.min(5, c.readableBytes()));
            int size = io.github.floatingpointmc.fpt.codec.VarInt.readVarInt(buf);
            out.add(c.skipBytes(buf.position()).readRetainedSlice(size));
        }
    }
}
