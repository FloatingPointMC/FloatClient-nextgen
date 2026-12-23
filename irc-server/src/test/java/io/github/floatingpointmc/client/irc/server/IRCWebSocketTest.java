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
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.ContinuationWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class IRCWebSocketTest {
    private static EmbeddedChannel newUpgradedChannel() {
        var channel = new EmbeddedChannel();
        ChannelPipeline p = channel.pipeline();
        p.addLast(new WebSocketFrameAggregator(IRCWebSocket.MAX_PACKET_BYTES));
        p.addLast(new IRCWebSocket());
        p.fireUserEventTriggered(new WebSocketServerProtocolHandler.HandshakeComplete("/fpt", null, null));
        return channel;
    }

    private static ByteBuf framedPacket(int payloadSize) {
        int prefixSize = VarInt.varIntSize(payloadSize);
        ByteBuffer prefix = ByteBuffer.allocate(prefixSize);
        VarInt.writeVarInt(prefix, payloadSize);
        prefix.flip();
        ByteBuf buf = Unpooled.buffer(prefixSize + payloadSize);
        buf.writeBytes(prefix);
        buf.writeZero(payloadSize);
        return buf;
    }

    @Test
    void acceptsExactMaxFrameAndFragmentedPacketWithinLimit() {
        // Maximum 4096 bytes total: VarInt(4094) takes 2 bytes + 4094 payload = 4096
        EmbeddedChannel exact = newUpgradedChannel();
        assertTrue(exact.writeInbound(new BinaryWebSocketFrame(framedPacket(4094))));
        ByteBuf decoded = exact.readInbound();
        assertNotNull(decoded);
        assertEquals(4094, decoded.readableBytes());
        decoded.release();
        assertTrue(exact.isOpen());
        exact.finishAndReleaseAll();

        // Fragmented within 4096 total
        EmbeddedChannel frag = newUpgradedChannel();
        ByteBuf full = framedPacket(2000);
        int mid = 1000;
        assertFalse(frag.writeInbound(new BinaryWebSocketFrame(false, 0, full.readRetainedSlice(mid))));
        assertTrue(frag.writeInbound(new ContinuationWebSocketFrame(true, 0, full.readRetainedSlice(full.readableBytes()))));
        full.release();
        ByteBuf fragOut = frag.readInbound();
        assertNotNull(fragOut);
        assertEquals(2000, fragOut.readableBytes());
        fragOut.release();
        frag.finishAndReleaseAll();
    }

    @Test
    void rejectsOversizedTextAndMalformedFrames() {
        // 4097 bytes total (2 byte VarInt + 4095 payload) exceeds MAX_PACKET_BYTES.
        // In production WebSocketServerProtocolHandler enforces maxFramePayloadLength on single frames,
        // while WebSocketFrameAggregator enforces it on fragmented frames; test both explicitly.
        EmbeddedChannel oversizedSingle = new EmbeddedChannel();
        oversizedSingle.pipeline().addLast(new io.netty.handler.codec.http.websocketx.WebSocket13FrameDecoder(true, false, IRCWebSocket.MAX_PACKET_BYTES));
        oversizedSingle.pipeline().addLast(new WebSocketFrameAggregator(IRCWebSocket.MAX_PACKET_BYTES));
        oversizedSingle.pipeline().addLast(new IRCWebSocket());
        oversizedSingle.pipeline().fireUserEventTriggered(new WebSocketServerProtocolHandler.HandshakeComplete("/fpt", null, null));
        ByteBuf rawFrame = Unpooled.buffer();
        rawFrame.writeByte(0x82); // FIN + binary opcode
        rawFrame.writeByte(0xFE); // masked + 126 (16-bit extended length)
        rawFrame.writeShort(4097);
        rawFrame.writeZero(4); // masking key = 0
        rawFrame.writeBytes(framedPacket(4095));
        try {
            oversizedSingle.writeInbound(rawFrame);
        } catch (io.netty.handler.codec.TooLongFrameException expected) {
            // Depending on handler propagation, TooLongFrameException may either escape or be caught to close the channel.
        }
        assertFalse(oversizedSingle.isOpen(), "Oversized single frame must close connection");
        assertNull(oversizedSingle.readInbound(), "Oversized single frame must not reach decoder output");

        // Fragmented exceeding 4096 bytes must close via WebSocketFrameAggregator + IRCWebSocket
        EmbeddedChannel fragOver = newUpgradedChannel();
        ByteBuf big = framedPacket(4095);
        fragOver.writeInbound(new BinaryWebSocketFrame(false, 0, big.readRetainedSlice(2048)));
        fragOver.writeInbound(new ContinuationWebSocketFrame(true, 0, big.readRetainedSlice(big.readableBytes())));
        big.release();
        assertFalse(fragOver.isOpen(), "Oversized fragmented frame must close connection");

        // Text frame must close
        EmbeddedChannel text = newUpgradedChannel();
        text.writeInbound(new TextWebSocketFrame("hello"));
        assertFalse(text.isOpen(), "Text frame must close connection");

        // VarInt length mismatch / trailing byte must close
        EmbeddedChannel trailing = newUpgradedChannel();
        ByteBuf bad = framedPacket(10);
        bad.writeByte(0x01);
        trailing.writeInbound(new BinaryWebSocketFrame(bad));
        assertFalse(trailing.isOpen(), "Trailing byte after VarInt payload must close connection");
    }
}
