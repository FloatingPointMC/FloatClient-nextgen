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

package io.github.floatingpointmc.client.nextgen.ui.mainmenu;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import lombok.extern.log4j.Log4j2;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

@Log4j2
public final class UpdateChecker {
    private static final String LATEST_URL = "https://api.github.com/repos/FloatingPointMC/FloatClient-nextgen/releases/latest";
    private static final String RELEASES_URL = "https://api.github.com/repos/FloatingPointMC/FloatClient-nextgen/releases?per_page=1";
    private static final String FALLBACK_RELEASE_PAGE = "https://github.com/FloatingPointMC/FloatClient-nextgen/releases";

    public enum Status {
        CHECKING,
        LATEST,
        UPDATE_AVAILABLE,
        FAILED
    }

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    private static volatile Status status = Status.CHECKING;
    private static volatile @Nullable String releaseUrl;

    private UpdateChecker() {
    }

    public static Status status() {
        return status;
    }

    public static @Nullable String releaseUrl() {
        return releaseUrl;
    }

    public static void checkAsync() {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        Thread thread = new Thread(UpdateChecker::runCheck, "FloatClient-UpdateChecker");
        thread.setDaemon(true);
        thread.start();
    }

    private static void runCheck() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(6))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpResponse<String> response = sendGet(client, LATEST_URL);
            JsonObject release = null;
            if (response.statusCode() == 200) {
                JsonElement parsed = JsonParser.parseString(response.body());
                if (parsed.isJsonObject()) {
                    release = parsed.getAsJsonObject();
                }
            } else if (response.statusCode() == 404) {
                HttpResponse<String> fallback = sendGet(client, RELEASES_URL);
                if (fallback.statusCode() != 200) {
                    status = Status.FAILED;
                    return;
                }
                JsonElement parsed = JsonParser.parseString(fallback.body());
                if (!parsed.isJsonArray()) {
                    status = Status.FAILED;
                    return;
                }
                JsonArray arr = parsed.getAsJsonArray();
                if (arr.isEmpty()) {
                    releaseUrl = FALLBACK_RELEASE_PAGE;
                    status = Status.LATEST;
                    return;
                }
                for (JsonElement elem : arr) {
                    if (!elem.isJsonObject()) continue;
                    JsonObject obj = elem.getAsJsonObject();
                    if (obj.has("draft") && obj.get("draft").getAsBoolean()) continue;
                    release = obj;
                    break;
                }
                if (release == null) {
                    releaseUrl = FALLBACK_RELEASE_PAGE;
                    status = Status.LATEST;
                    return;
                }
            } else {
                status = Status.FAILED;
                return;
            }

            if (release == null) {
                status = Status.FAILED;
                return;
            }

            String tag = stringField(release, "tag_name");
            if (tag == null || tag.isBlank()) {
                tag = stringField(release, "name");
            }
            if (tag == null || tag.isBlank()) {
                status = Status.FAILED;
                return;
            }
            String htmlUrl = stringField(release, "html_url");
            releaseUrl = (htmlUrl == null || htmlUrl.isBlank()) ? FALLBACK_RELEASE_PAGE : htmlUrl;
            status = compareVersions(FloatClientNextgen.VERSION, tag) < 0
                    ? Status.UPDATE_AVAILABLE
                    : Status.LATEST;
        } catch (Exception e) {
            log.debug("Failed to check GitHub releases for updates", e);
            status = Status.FAILED;
        }
    }

    private static HttpResponse<String> sendGet(HttpClient client, String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "FloatClient-nextgen/" + FloatClientNextgen.VERSION)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static @Nullable String stringField(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    public static int compareVersions(String current, String remote) {
        String a = stripPrefix(current);
        String b = stripPrefix(remote);

        int aDash = a.indexOf('-');
        int bDash = b.indexOf('-');
        String aCore = aDash >= 0 ? a.substring(0, aDash) : a;
        String bCore = bDash >= 0 ? b.substring(0, bDash) : b;
        String aPre = aDash >= 0 ? a.substring(aDash + 1) : "";
        String bPre = bDash >= 0 ? b.substring(bDash + 1) : "";

        String[] aParts = aCore.split("\\.");
        String[] bParts = bCore.split("\\.");
        int len = Math.max(aParts.length, bParts.length);
        for (int i = 0; i < len; i++) {
            int av = i < aParts.length ? parseIntPrefix(aParts[i]) : 0;
            int bv = i < bParts.length ? parseIntPrefix(bParts[i]) : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }
        if (aPre.isEmpty() && !bPre.isEmpty()) return 1;
        if (!aPre.isEmpty() && bPre.isEmpty()) return -1;
        return aPre.compareToIgnoreCase(bPre);
    }

    private static String stripPrefix(String version) {
        if (version == null) return "0";
        String trimmed = version.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c >= '0' && c <= '9') {
                return trimmed.substring(i);
            }
        }
        return trimmed;
    }

    private static int parseIntPrefix(String part) {
        int end = 0;
        while (end < part.length() && part.charAt(end) >= '0' && part.charAt(end) <= '9') {
            end++;
        }
        if (end == 0) return 0;
        try {
            return Integer.parseInt(part.substring(0, end));
        } catch (NumberFormatException _) {
            return 0;
        }
    }
}
