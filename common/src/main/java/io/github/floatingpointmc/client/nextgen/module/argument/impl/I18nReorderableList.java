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

package io.github.floatingpointmc.client.nextgen.module.argument.impl;

import io.github.floatingpointmc.client.nextgen.util.container.I18nString;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class I18nReorderableList extends ReorderableList<Integer> {
    public final List<Element<I18nString>> values;

    public I18nReorderableList(@NotNull String identity, @NonNull List<Element<I18nString>> values) {
        super(identity, Integer.class, count(values), false, false);
        this.values = values;
    }

    public I18nReorderableList(@NotNull String identity, @NonNull List<Element<I18nString>> values, @NotNull Supplier<Boolean> displayable) {
        super(identity, Integer.class, count(values), displayable, false, false);
        this.values = values;
    }

    private static @NonNull List<Element<Integer>> count(@NonNull List<Element<I18nString>> values) {
        List<Element<Integer>> result = new ArrayList<>(values.size());
        for (int i = 0; i < values.size(); i++) {
            result.add(Element.of(i, values.get(i).isEnabled()));
        }
        return result;
    }

    public Element<I18nString> get(int index) {
        if (index < 0 || index >= values.size()) throw new IndexOutOfBoundsException();
        return values.get(index);
    }
}
