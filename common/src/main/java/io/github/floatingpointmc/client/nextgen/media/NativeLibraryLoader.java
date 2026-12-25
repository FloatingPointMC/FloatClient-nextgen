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

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class NativeLibraryLoader {
    private static final String RESOURCE_PATH = "/META-INF/float_smtc.dll";

    private NativeLibraryLoader() {}

    public static boolean isSupportedPlatform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return os.contains("win") && (arch.equals("amd64") || arch.equals("x86_64"));
    }

    public static @Nullable Path extract(Path gameDir) throws IOException {
        if (!isSupportedPlatform()) {
            return null;
        }
        byte[] bytes;
        try (InputStream in = NativeLibraryLoader.class.getResourceAsStream(RESOURCE_PATH)) {
            if (in == null) {
                return null;
            }
            bytes = in.readAllBytes();
        }
        if (bytes.length == 0) {
            return null;
        }

        String hash12 = sha256Hex(bytes).substring(0, 12);
        Path base = gameDir == null ? Path.of(".") : gameDir;
        Path nativeDir = base.resolve("config").resolve("floatclient").resolve("natives");
        Files.createDirectories(nativeDir);

        Path target = nativeDir.resolve("float_smtc-" + hash12 + ".dll");
        if (Files.isRegularFile(target) && Files.size(target) == bytes.length) {
            return target;
        }

        Path tmp = Files.createTempFile(nativeDir, "float_smtc-" + hash12 + "-", ".tmp");
        try {
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException _) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException _) {
            }
            if (Files.isRegularFile(target) && Files.size(target) == bytes.length) {
                return target;
            }
            throw ex;
        }
        return target;
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
