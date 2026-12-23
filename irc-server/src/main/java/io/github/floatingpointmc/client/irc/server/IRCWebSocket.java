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

import io.github.floatingpointmc.fpt.codec.VarInt;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.MessageToMessageCodec;
import io.netty.handler.codec.TooLongFrameException;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;

import java.util.List;

final class IRCWebSocket extends MessageToMessageCodec<Object, ByteBuf> {
    static final int MAX_PACKET_BYTES = 4096;
    private boolean upgraded;

    static void install(ChannelPipeline pipeline, boolean client, String host, int port, boolean secure, int timeout) {
        if (client || !secure) throw new IllegalArgumentException("Expected a TLS server");
        var config = WebSocketServerProtocolConfig.newBuilder().websocketPath("/fpt")
                .handshakeTimeoutMillis(timeout).forceCloseTimeoutMillis(timeout)
                .maxFramePayloadLength(MAX_PACKET_BYTES).build();
        pipeline.addLast(new HttpServerCodec(), new HttpObjectAggregator(MAX_PACKET_BYTES),
                new WebSocketServerProtocolHandler(config), new WebSocketFrameAggregator(MAX_PACKET_BYTES),
                new IRCWebSocket());
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (cause instanceof TooLongFrameException || cause instanceof CorruptedFrameException) {
            context.close();
        } else {
            context.fireExceptionCaught(cause);
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext context, Object event) {
        if (event instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
            upgraded = true;
            context.fireChannelActive();
        }
        context.fireUserEventTriggered(event);
    }

    @Override
    protected void encode(ChannelHandlerContext context, ByteBuf packet, List<Object> output) {
        if (!upgraded) throw new IllegalStateException("WebSocket upgrade incomplete");
        output.add(new BinaryWebSocketFrame(packet.retain()));
    }

    @Override
    protected void decode(ChannelHandlerContext context, Object input, List<Object> output) throws Exception {
        if (!upgraded || !(input instanceof BinaryWebSocketFrame frame)) {
            throw new CorruptedFrameException("Expected a binary IRC packet");
        }
        ByteBuf content = frame.content();
        var prefix = content.nioBuffer(content.readerIndex(), Math.min(5, content.readableBytes()));
        int size = VarInt.readVarInt(prefix);
        if (size <= 0 || prefix.position() != VarInt.varIntSize(size)
                || size != content.readableBytes() - prefix.position()) {
            throw new CorruptedFrameException("Invalid IRC packet length");
        }
        output.add(content.skipBytes(prefix.position()).readRetainedSlice(size));
    }
}
