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

import java.util.Locale;

public record MediaSnapshot(
        boolean available,
        boolean hasSession,
        MediaPlaybackState playbackState,
        long positionMs,
        long durationMs,
        long lastUpdatedMs,
        long trackFingerprint,
        boolean canPlayPause,
        boolean canNext,
        boolean canPrevious,
        boolean hasThumbnail,
        String appId,
        String title,
        String artist,
        String album
) {
    public static final MediaSnapshot EMPTY = new MediaSnapshot(
            false, false, MediaPlaybackState.NONE, 0L, 0L, 0L, 0L,
            false, false, false, false, "", "", "", ""
    );

    public boolean hasTrack() {
        return hasSession && (!title.isEmpty() || !artist.isEmpty() || !album.isEmpty());
    }

    public boolean isPlaying() {
        return playbackState == MediaPlaybackState.PLAYING;
    }

    public long interpolatedPositionMs(long nowMs) {
        long pos = Math.max(0L, positionMs);
        if (playbackState == MediaPlaybackState.PLAYING && lastUpdatedMs > 0L) {
            long delta = nowMs - lastUpdatedMs;
            if (delta > 0L) {
                long cap = durationMs > 0L ? durationMs : 3_600_000L;
                pos += Math.min(delta, cap);
            }
        }
        if (durationMs > 0L) {
            return Math.clamp(pos, 0L, durationMs);
        }
        return pos;
    }

    public String displayAppName() {
        if (appId == null || appId.isEmpty()) return "";
        String lower = appId.toLowerCase(Locale.ROOT);
        if (lower.contains("spotify")) return "Spotify";
        if (lower.contains("cloudmusic") || lower.contains("netease")) return "NetEase Music";
        if (lower.contains("qqmusic")) return "QQ Music";
        if (lower.contains("kugou")) return "Kugou";
        if (lower.contains("kuwo")) return "Kuwo";
        if (lower.contains("applemusic") || lower.contains("itunes")) return "Apple Music";
        if (lower.contains("zunemusic")) return "Media Player";
        if (lower.contains("chrome")) return "Chrome";
        if (lower.contains("msedge") || lower.contains("edge")) return "Edge";
        if (lower.contains("firefox")) return "Firefox";
        if (lower.contains("vlc")) return "VLC";
        if (lower.contains("foobar")) return "foobar2000";

        String cleaned = appId;
        int bang = cleaned.indexOf('!');
        if (bang >= 0 && bang + 1 < cleaned.length()) {
            cleaned = cleaned.substring(bang + 1);
        }
        int underscore = cleaned.indexOf('_');
        if (underscore > 0) {
            cleaned = cleaned.substring(0, underscore);
        }
        int dot = cleaned.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < cleaned.length()) {
            cleaned = cleaned.substring(dot + 1);
        }
        if (cleaned.toLowerCase(Locale.ROOT).endsWith(".exe")) {
            cleaned = cleaned.substring(0, cleaned.length() - 4);
        }
        return cleaned;
    }
}
