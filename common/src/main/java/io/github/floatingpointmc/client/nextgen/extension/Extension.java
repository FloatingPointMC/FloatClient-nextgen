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

import io.github.floatingpointmc.client.nextgen.module.Module;
import lombok.Getter;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@ApiStatus.OverrideOnly
@SuppressWarnings("unused")
public class Extension {
    @Getter
    private final @NotNull String id;
    private final ArrayList<Module> modules;
    private boolean locked;

    public Extension(@NotNull String id) {
        if (!Identifier.isValidNamespace(id)) {
            throw new IllegalArgumentException("Non [a-z0-9_.-] character in namespace of identifier: " + id);
        }
        this.id = id;
        modules = new ArrayList<>();
        locked = false;
    }

    protected void registerModule(@NotNull Module @NotNull ... module) {
        if (locked) {
            throw new IllegalStateException("Cannot register modules after extension has been locked");
        }
        modules.addAll(List.of(module));
    }

    public List<Module> readAndLock() {
        if (locked) {
            throw new IllegalStateException("Cannot reuse modules after extension has been locked");
        }
        locked = true;
        return modules;
    }
}



