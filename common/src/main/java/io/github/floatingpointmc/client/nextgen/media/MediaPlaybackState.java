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

public enum MediaPlaybackState {
    NONE(0),
    PLAYING(1),
    PAUSED(2),
    STOPPED(3);

    private final int nativeCode;

    MediaPlaybackState(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    public int nativeCode() {
        return nativeCode;
    }

    public static MediaPlaybackState fromNative(int code) {
        return switch (code) {
            case 1 -> PLAYING;
            case 2 -> PAUSED;
            case 3 -> STOPPED;
            default -> NONE;
        };
    }
}
