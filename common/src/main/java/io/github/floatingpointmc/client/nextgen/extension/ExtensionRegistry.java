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

package io.github.floatingpointmc.client.nextgen.extension;

import com.google.gson.*;
import io.github.floatingpointmc.client.nextgen.config.ConfigManager;
import it.unimi.dsi.fastutil.objects.*;
import lombok.extern.log4j.Log4j2;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Modifier;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

@Log4j2
public final class ExtensionRegistry {
    private static final @NotNull Object2ReferenceMap<String, Extension> extensions;

    static {
        File extensionsDir = new File(ConfigManager.directory(), "extensions");
        var loaded = new Object2ReferenceLinkedOpenHashMap<String, Extension>();
        URLClassLoader loader;

        if (!extensionsDir.exists()) {
            if (!extensionsDir.mkdirs()) {
                throw new RuntimeException("Unable to create extensions directory");
            }
        } else if (!extensionsDir.isDirectory()) {
            throw new RuntimeException("Extensions path is not a directory: " + extensionsDir.getAbsolutePath());
        } else {
            File[] jarFiles = extensionsDir.listFiles(file -> file.isFile() && file.getName().endsWith(".jar"));
            if (jarFiles == null) {
                throw new RuntimeException("Unable to list extensions directory: " + extensionsDir.getAbsolutePath());
            }

            if (jarFiles.length > 0) {
                Arrays.sort(jarFiles, Comparator.comparing(File::getName));
                List<PendingExtension> pending = new ArrayList<>(jarFiles.length);
                URL[] urls = new URL[jarFiles.length];
                for (int i = 0; i < jarFiles.length; i++) {
                    File file = jarFiles[i];
                    try (JarFile jarFile = new JarFile(file)) {
                        JarEntry entry = jarFile.getJarEntry("extension.json");
                        if (entry == null) {
                            throw new RuntimeException("Missing extension.json in " + file.getName());
                        }
                        String entrypoint = readEntrypoint(jarFile, entry, file.getName());
                        pending.add(new PendingExtension(file, entrypoint));
                    } catch (IOException e) {
                        throw new RuntimeException("Failed to read extension jar " + file.getName(), e);
                    }
                    try {
                        urls[i] = file.toURI().toURL();
                    } catch (MalformedURLException e) {
                        throw new RuntimeException("Failed to build URL for extension jar " + file.getName(), e);
                    }
                }

                loader = new URLClassLoader(urls, ExtensionRegistry.class.getClassLoader());
                try {
                    for (PendingExtension item : pending) {
                        Extension extension = instantiateExtension(item, loader);
                        String id = extension.getId();
                        if (loaded.containsKey(id)) {
                            throw new RuntimeException("Duplicate extension id '" + id + "' in " + item.file().getName());
                        }
                        loaded.put(id, extension);
                    }
                } catch (Throwable t) {
                    try {
                        loader.close();
                    } catch (IOException closeException) {
                        t.addSuppressed(closeException);
                    }
                    if (t instanceof RuntimeException runtimeException) {
                        throw runtimeException;
                    }
                    if (t instanceof Error error) {
                        throw error;
                    }
                    throw new RuntimeException("Failed to load extensions", t);
                }
            }
        }

        extensions = Object2ReferenceMaps.unmodifiable(loaded);
    }

    private static @NotNull String readEntrypoint(@NotNull JarFile jarFile, @NotNull JarEntry entry, @NotNull String jarName) {
        try (InputStreamReader reader = new InputStreamReader(jarFile.getInputStream(entry), StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                throw new RuntimeException("extension.json must be a JSON object in " + jarName);
            }
            JsonObject json = root.getAsJsonObject();
            JsonElement entrypointElement = json.get("entrypoint");
            if (!(entrypointElement instanceof JsonPrimitive primitive) || !primitive.isString()) {
                throw new RuntimeException("Missing or invalid 'entrypoint' string in extension.json of " + jarName);
            }
            String entrypoint = primitive.getAsString();
            if (entrypoint.isBlank()) {
                throw new RuntimeException("Blank 'entrypoint' in extension.json of " + jarName);
            }
            return entrypoint;
        } catch (JsonParseException | IOException e) {
            throw new RuntimeException("Failed to parse extension.json in " + jarName, e);
        }
    }

    private static @NotNull Extension instantiateExtension(@NotNull PendingExtension item, @NotNull URLClassLoader loader) {
        try {
            Class<?> rawClass = Class.forName(item.entrypoint(), true, loader);
            if (!Extension.class.isAssignableFrom(rawClass) || rawClass == Extension.class || Modifier.isAbstract(rawClass.getModifiers())) {
                throw new RuntimeException("Entrypoint '" + item.entrypoint() + "' in " + item.file().getName()
                        + " must be a concrete subclass of " + Extension.class.getName());
            }
            return rawClass.asSubclass(Extension.class).getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to instantiate extension entrypoint '" + item.entrypoint()
                    + "' from " + item.file().getName(), e);
        }
    }

    public static void init() {
        log.info("Loaded {} extensions.", extensions.size());
    }

    public static @NotNull Optional<Extension> get(@NotNull String id) {
        return Optional.ofNullable(extensions.get(id));
    }

    public static @NotNull ReferenceCollection<Extension> all() {
        return ReferenceCollections.unmodifiable(extensions.values());
    }

    private record PendingExtension(@NotNull File file, @NotNull String entrypoint) {
    }
}
