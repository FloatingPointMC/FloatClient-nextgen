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

package io.github.floatingpointmc.client.nextgen;

import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

public final class FloatMetadataResources implements PackMetadataResources {
    @Override
    public @NotNull PackLocationInfo location() {
        throw new UnsupportedOperationException();
    }

    @Override
    @SuppressWarnings("all")
    public @Nullable IoSupplier<InputStream> getRootResource(String @NotNull ... path) {
        Path p = Path.of("/assets/floatclient_nextgen", path);
        InputStream in = FloatMetadataResources.class.getResourceAsStream(p.toString().replace('\\', '/'));
        if (in == null) return null;
        return () -> in;
    }

    @Override
    public @Nullable <T> T getMetadataSection(@NotNull MetadataSectionType<T> metadataSerializer) throws IOException {
        return null;
    }

    @Override
    public void close() {

    }
}