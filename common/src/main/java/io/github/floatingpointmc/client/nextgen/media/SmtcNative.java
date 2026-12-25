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

package io.github.floatingpointmc.client.nextgen.media;

import lombok.extern.log4j.Log4j2;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

@Log4j2
final class SmtcNative implements AutoCloseable {
    static final int SMTC_OK = 0;
    static final int SMTC_ERR_NO_SESSION = -4;
    static final int SMTC_ERR_UNSUPPORTED = -8;
    static final int SMTC_CMD_PLAY_PAUSE = 1;
    static final int SMTC_CMD_NEXT = 2;
    static final int SMTC_CMD_PREVIOUS = 3;

    private static final int MAX_THUMBNAIL_BYTES = 16 * 1024 * 1024;

    private static final StructLayout SNAPSHOT_LAYOUT = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("has_session"),        // 0
            ValueLayout.JAVA_INT.withName("playback_state"),     // 4
            ValueLayout.JAVA_LONG.withName("position_ms"),       // 8
            ValueLayout.JAVA_LONG.withName("duration_ms"),       // 16
            ValueLayout.JAVA_LONG.withName("last_updated_ms"),   // 24
            ValueLayout.JAVA_LONG.withName("track_fingerprint"), // 32
            ValueLayout.JAVA_INT.withName("can_play_pause"),     // 40
            ValueLayout.JAVA_INT.withName("can_next"),           // 44
            ValueLayout.JAVA_INT.withName("can_previous"),       // 48
            ValueLayout.JAVA_INT.withName("has_thumbnail"),      // 52
            MemoryLayout.sequenceLayout(128, ValueLayout.JAVA_BYTE).withName("app_id"), // 56
            MemoryLayout.sequenceLayout(256, ValueLayout.JAVA_BYTE).withName("title"),  // 184
            MemoryLayout.sequenceLayout(256, ValueLayout.JAVA_BYTE).withName("artist"), // 440
            MemoryLayout.sequenceLayout(256, ValueLayout.JAVA_BYTE).withName("album")   // 696
    );

    private static final long OFF_HAS_SESSION = 0;
    private static final long OFF_PLAYBACK_STATE = 4;
    private static final long OFF_POSITION_MS = 8;
    private static final long OFF_DURATION_MS = 16;
    private static final long OFF_LAST_UPDATED_MS = 24;
    private static final long OFF_TRACK_FINGERPRINT = 32;
    private static final long OFF_CAN_PLAY_PAUSE = 40;
    private static final long OFF_CAN_NEXT = 44;
    private static final long OFF_CAN_PREVIOUS = 48;
    private static final long OFF_HAS_THUMBNAIL = 52;
    private static final long OFF_APP_ID = 56;
    private static final int LEN_APP_ID = 128;
    private static final long OFF_TITLE = 184;
    private static final int LEN_TITLE = 256;
    private static final long OFF_ARTIST = 440;
    private static final int LEN_ARTIST = 256;
    private static final long OFF_ALBUM = 696;
    private static final int LEN_ALBUM = 256;

    static {
        if (SNAPSHOT_LAYOUT.byteSize() != 952L) {
            throw new AssertionError("Unexpected SmtcSnapshot layout size: " + SNAPSHOT_LAYOUT.byteSize());
        }
    }

    private final Arena arena;
    private final MethodHandle fnInit;
    private final MethodHandle fnShutdown;
    private final MethodHandle fnPoll;
    private final MethodHandle fnControl;
    private final MethodHandle fnReadThumbnail;
    private final MethodHandle fnFreeBytes;
    private final MemorySegment pollBuffer;
    private final MemorySegment outThumbPtr;
    private final MemorySegment outThumbSize;
    private final byte[] textScratch = new byte[256];
    private boolean initialized;
    private boolean closed;

    private SmtcNative(Arena arena,
                       MethodHandle fnInit,
                       MethodHandle fnShutdown,
                       MethodHandle fnPoll,
                       MethodHandle fnControl,
                       MethodHandle fnReadThumbnail,
                       MethodHandle fnFreeBytes) {
        this.arena = arena;
        this.fnInit = fnInit;
        this.fnShutdown = fnShutdown;
        this.fnPoll = fnPoll;
        this.fnControl = fnControl;
        this.fnReadThumbnail = fnReadThumbnail;
        this.fnFreeBytes = fnFreeBytes;
        this.pollBuffer = arena.allocate(SNAPSHOT_LAYOUT);
        this.outThumbPtr = arena.allocate(ValueLayout.ADDRESS);
        this.outThumbSize = arena.allocate(ValueLayout.JAVA_INT);
    }

    static @NotNull SmtcNative load(Path dllPath) {
        Arena arena = Arena.ofShared();
        try {
            SymbolLookup lookup = SymbolLookup.libraryLookup(dllPath, arena);
            Linker linker = Linker.nativeLinker();
            MethodHandle init = downcall(linker, lookup, "smtc_init", FunctionDescriptor.of(ValueLayout.JAVA_INT));
            MethodHandle shutdown = downcall(linker, lookup, "smtc_shutdown", FunctionDescriptor.ofVoid());
            MethodHandle poll = downcall(linker, lookup, "smtc_poll", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            MethodHandle control = downcall(linker, lookup, "smtc_control", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            MethodHandle readThumb = downcall(linker, lookup, "smtc_read_thumbnail",
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle freeBytes = downcall(linker, lookup, "smtc_free_bytes", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
            return new SmtcNative(arena, init, shutdown, poll, control, readThumb, freeBytes);
        } catch (Throwable t) {
            try {
                arena.close();
            } catch (Throwable _) {
            }
            throw new IllegalStateException("Failed to load SMTC native library: " + dllPath, t);
        }
    }

    private static MethodHandle downcall(Linker linker, SymbolLookup lookup, String name, FunctionDescriptor desc) {
        MemorySegment symbol = lookup.find(name)
                .orElseThrow(() -> new UnsatisfiedLinkError("Missing native symbol: " + name));
        return linker.downcallHandle(symbol, desc);
    }

    void init() {
        if (closed) {
            throw new IllegalStateException("SMTC native bridge is closed");
        }
        if (initialized) return;
        try {
            int rc = (int) fnInit.invokeExact();
            if (rc != SMTC_OK) {
                throw new IllegalStateException("smtc_init failed with code " + rc);
            }
            initialized = true;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to invoke smtc_init", t);
        }
    }

    MediaSnapshot poll() {
        if (closed || !initialized) {
            throw new IllegalStateException("SMTC native bridge is not initialized");
        }
        try {
            pollBuffer.fill((byte) 0);
            int rc = (int) fnPoll.invokeExact(pollBuffer);
            if (rc != SMTC_OK) {
                throw new IllegalStateException("smtc_poll failed with code " + rc);
            }
            boolean hasSession = pollBuffer.get(ValueLayout.JAVA_INT, OFF_HAS_SESSION) != 0;
            if (!hasSession) {
                return new MediaSnapshot(
                        true, false, MediaPlaybackState.NONE, 0L, 0L, 0L, 0L,
                        false, false, false, false, "", "", "", ""
                );
            }
            MediaPlaybackState state = MediaPlaybackState.fromNative(pollBuffer.get(ValueLayout.JAVA_INT, OFF_PLAYBACK_STATE));
            long positionMs = pollBuffer.get(ValueLayout.JAVA_LONG, OFF_POSITION_MS);
            long durationMs = pollBuffer.get(ValueLayout.JAVA_LONG, OFF_DURATION_MS);
            long lastUpdatedMs = pollBuffer.get(ValueLayout.JAVA_LONG, OFF_LAST_UPDATED_MS);
            long fingerprint = pollBuffer.get(ValueLayout.JAVA_LONG, OFF_TRACK_FINGERPRINT);
            boolean canPlayPause = pollBuffer.get(ValueLayout.JAVA_INT, OFF_CAN_PLAY_PAUSE) != 0;
            boolean canNext = pollBuffer.get(ValueLayout.JAVA_INT, OFF_CAN_NEXT) != 0;
            boolean canPrev = pollBuffer.get(ValueLayout.JAVA_INT, OFF_CAN_PREVIOUS) != 0;
            boolean hasThumb = pollBuffer.get(ValueLayout.JAVA_INT, OFF_HAS_THUMBNAIL) != 0;
            String appId = readUtf8(OFF_APP_ID, LEN_APP_ID);
            String title = readUtf8(OFF_TITLE, LEN_TITLE);
            String artist = readUtf8(OFF_ARTIST, LEN_ARTIST);
            String album = readUtf8(OFF_ALBUM, LEN_ALBUM);
            return new MediaSnapshot(
                    true, true, state, positionMs, durationMs, lastUpdatedMs, fingerprint,
                    canPlayPause, canNext, canPrev, hasThumb, appId, title, artist, album
            );
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to invoke smtc_poll", t);
        }
    }

    int control(int command) {
        if (closed || !initialized) {
            throw new IllegalStateException("SMTC native bridge is not initialized");
        }
        try {
            int rc = (int) fnControl.invokeExact(command);
            if (rc != SMTC_OK && rc != SMTC_ERR_NO_SESSION && rc != SMTC_ERR_UNSUPPORTED) {
                throw new IllegalStateException("smtc_control(" + command + ") failed with code " + rc);
            }
            return rc;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to invoke smtc_control(" + command + ")", t);
        }
    }

    byte @Nullable [] readThumbnailBytes() {
        if (closed || !initialized) return null;
        MemorySegment dataPtr = MemorySegment.NULL;
        try {
            outThumbPtr.set(ValueLayout.ADDRESS, 0, MemorySegment.NULL);
            outThumbSize.set(ValueLayout.JAVA_INT, 0, 0);
            int rc = (int) fnReadThumbnail.invokeExact(outThumbPtr, outThumbSize);
            dataPtr = outThumbPtr.get(ValueLayout.ADDRESS, 0);
            int size = outThumbSize.get(ValueLayout.JAVA_INT, 0);
            if (rc != SMTC_OK || dataPtr.equals(MemorySegment.NULL) || size <= 0 || size > MAX_THUMBNAIL_BYTES) {
                return null;
            }
            MemorySegment view = dataPtr.reinterpret(size);
            byte[] copy = new byte[size];
            MemorySegment.copy(view, ValueLayout.JAVA_BYTE, 0, copy, 0, size);
            return copy;
        } catch (Throwable t) {
            log.debug("smtc_read_thumbnail failed: {}", t.toString());
            return null;
        } finally {
            if (!dataPtr.equals(MemorySegment.NULL)) {
                try {
                    fnFreeBytes.invokeExact(dataPtr);
                } catch (Throwable _) {
                }
            }
        }
    }

    private String readUtf8(long offset, int maxLen) {
        MemorySegment.copy(pollBuffer, ValueLayout.JAVA_BYTE, offset, textScratch, 0, maxLen);
        int len = 0;
        while (len < maxLen && textScratch[len] != 0) {
            len++;
        }
        return len == 0 ? "" : new String(textScratch, 0, len, StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            if (initialized) {
                initialized = false;
                fnShutdown.invokeExact();
            }
        } catch (Throwable t) {
            log.debug("smtc_shutdown failed: {}", t.toString());
        } finally {
            try {
                arena.close();
            } catch (Throwable _) {
            }
        }
    }
}
