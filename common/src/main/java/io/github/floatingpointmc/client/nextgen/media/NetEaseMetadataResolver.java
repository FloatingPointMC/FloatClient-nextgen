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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recovers full track duration, artists, and album from NetEase Cloud Music local data files. */
final class NetEaseMetadataResolver {
    record ResolvedTrack(long durationMs, String artists, String album) {}

    private record CachedTrack(
            String lowerName,
            String normalizedName,
            long durationMs,
            String joinedArtists,
            String lowerArtists,
            String album
    ) {}

    private static final class CachedFile {
        final Path path;
        long lastModifiedMs = -1L;
        long fileSize = -1L;
        List<CachedTrack> tracks = List.of();

        CachedFile(Path path) {
            this.path = path;
        }

        List<CachedTrack> get() {
            try {
                if (!Files.isRegularFile(path)) {
                    return List.of();
                }
                long mtime = Files.getLastModifiedTime(path).toMillis();
                long size = Files.size(path);
                if (mtime == lastModifiedMs && size == fileSize) {
                    return tracks;
                }
                String raw = Files.readString(path, StandardCharsets.UTF_8);
                List<CachedTrack> parsed = parse(raw);
                lastModifiedMs = mtime;
                fileSize = size;
                tracks = parsed;
                return parsed;
            } catch (Throwable _) {
                return tracks;
            }
        }
    }

    private static final CachedFile PLAYING_LIST = createCache("playingList");
    private static final CachedFile HISTORY = createCache("history");

    private NetEaseMetadataResolver() {}

    private static CachedFile createCache(String filename) {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = (localAppData == null || localAppData.isBlank())
                ? Path.of(".")
                : Path.of(localAppData, "NetEase", "CloudMusic", "webdata", "file", filename);
        return new CachedFile(base);
    }

    static @Nullable ResolvedTrack lookup(String title, String smtcArtist) {
        if (title == null || title.isBlank()) {
            return null;
        }
        String lowerTitle = title.strip().toLowerCase(Locale.ROOT);
        String normTitle = normalizeTitle(lowerTitle);
        String lowerArtist = smtcArtist == null ? "" : smtcArtist.strip().toLowerCase(Locale.ROOT);
        int slashIdx = lowerArtist.indexOf('/');
        String primaryArtist = (slashIdx > 0 ? lowerArtist.substring(0, slashIdx) : lowerArtist).strip();

        CachedTrack match = search(PLAYING_LIST.get(), lowerTitle, normTitle, primaryArtist);
        if (match == null) {
            match = search(HISTORY.get(), lowerTitle, normTitle, primaryArtist);
        }
        if (match == null) {
            return null;
        }
        return new ResolvedTrack(match.durationMs, match.joinedArtists, match.album);
    }

    private static @Nullable CachedTrack search(List<CachedTrack> tracks, String lowerTitle,
                                                String normTitle, String primaryArtist) {
        if (tracks.isEmpty()) {
            return null;
        }
        CachedTrack normArtistMatch = null;
        CachedTrack titleOnlyMatch = null;

        for (CachedTrack track : tracks) {
            boolean artistOk = primaryArtist.isEmpty() || track.lowerArtists.contains(primaryArtist);
            if (track.lowerName.equals(lowerTitle)) {
                if (artistOk) {
                    return track;
                }
                if (titleOnlyMatch == null) {
                    titleOnlyMatch = track;
                }
            } else if (normArtistMatch == null && artistOk) {
                if (track.normalizedName.equals(normTitle)
                        || track.lowerName.startsWith(lowerTitle)
                        || lowerTitle.startsWith(track.lowerName)) {
                    normArtistMatch = track;
                }
            }
        }
        return normArtistMatch != null ? normArtistMatch : titleOnlyMatch;
    }

    private static String normalizeTitle(String lowerTitle) {
        int paren = lowerTitle.indexOf('(');
        int fullParen = lowerTitle.indexOf('（');
        int cut = -1;
        if (paren > 0) cut = paren;
        if (fullParen > 0 && (cut < 0 || fullParen < cut)) cut = fullParen;
        return (cut > 0 ? lowerTitle.substring(0, cut) : lowerTitle).strip();
    }

    private static List<CachedTrack> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        JsonElement root = JsonParser.parseString(raw);
        JsonArray items;
        if (root.isJsonArray()) {
            items = root.getAsJsonArray();
        } else if (root.isJsonObject() && root.getAsJsonObject().has("list")
                && root.getAsJsonObject().get("list").isJsonArray()) {
            items = root.getAsJsonObject().getAsJsonArray("list");
        } else {
            return List.of();
        }

        List<CachedTrack> out = new ArrayList<>(items.size());
        for (JsonElement elem : items) {
            if (!elem.isJsonObject()) continue;
            JsonObject obj = elem.getAsJsonObject();
            JsonObject track = obj.has("track") && obj.get("track").isJsonObject()
                    ? obj.getAsJsonObject("track")
                    : obj;

            String name = readString(track, "name");
            if (name.isEmpty()) continue;

            long durationMs = readLong(track, "duration");
            String joinedArtists = readArtists(track);
            String album = "";
            if (track.has("album") && track.get("album").isJsonObject()) {
                album = readString(track.getAsJsonObject("album"), "name");
            }
            String lowerName = name.strip().toLowerCase(Locale.ROOT);
            out.add(new CachedTrack(
                    lowerName,
                    normalizeTitle(lowerName),
                    durationMs,
                    joinedArtists,
                    joinedArtists.toLowerCase(Locale.ROOT),
                    album
            ));
        }
        return out;
    }

    private static String readArtists(JsonObject track) {
        if (!track.has("artists") || !track.get("artists").isJsonArray()) {
            return "";
        }
        JsonArray artists = track.getAsJsonArray("artists");
        StringBuilder sb = new StringBuilder();
        for (JsonElement el : artists) {
            if (!el.isJsonObject()) continue;
            String artistName = readString(el.getAsJsonObject(), "name");
            if (artistName.isEmpty()) continue;
            if (!sb.isEmpty()) {
                sb.append(" / ");
            }
            sb.append(artistName);
        }
        return sb.toString();
    }

    private static String readString(JsonObject obj, String key) {
        if (!obj.has(key)) return "";
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) return "";
        try {
            return el.getAsString();
        } catch (Throwable _) {
            return "";
        }
    }

    private static long readLong(JsonObject obj, String key) {
        if (!obj.has(key)) return 0L;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) return 0L;
        try {
            return Math.max(0L, el.getAsLong());
        } catch (Throwable _) {
            return 0L;
        }
    }
}
