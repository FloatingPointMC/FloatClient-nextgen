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

package io.github.floatingpointmc.client.nextgen.language;

import it.unimi.dsi.fastutil.objects.*;
import org.jetbrains.annotations.NotNull;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class Language {
    public final String identity;
    private final Object2ReferenceMap<String, String> map;

    public Language(String identity) {
        this.identity = identity;
        map = loadLanguage(identity);
    }

    public @NotNull String get(@NotNull String key) {
        return map.getOrDefault(key, key);
    }

    private Object2ReferenceMap<String, String> loadLanguage(@NotNull String identity) {
        var res = new Object2ReferenceOpenHashMap<String, String>();
        String path = "/assets/floatclient_nextgen/lang/" + identity + ".lang";
        try (var stream = Objects.requireNonNull(Language.class.getResourceAsStream(path), path);
             var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#")) continue;
                int idx = line.indexOf('=');
                if (idx != -1) {
                    String key = line.substring(0, idx);
                    if (res.containsKey(key)) {
                        throw new IllegalArgumentException("Duplicate key found: " + key);
                    }
                    res.put(key, line.substring(idx + 1));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return Object2ReferenceMaps.unmodifiable(res);
    }
}
