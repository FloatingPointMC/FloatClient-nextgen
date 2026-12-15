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

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.util.container.I18nString;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMaps;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

@Getter
public class ReorderableList<T> extends Argument<List<ReorderableList.Element<T>>> implements Iterable<T>{
    private static final Reference2ReferenceMap<Class<?>, Function<String, ?>> validators;
    private static final Reference2ReferenceMap<Class<?>, Supplier<?>> defaultValues;

    private final Class<T> elementClass;
    private final boolean resizable;
    private final boolean editable;

    static {
        var validatorImplements = new Reference2ReferenceOpenHashMap<Class<?>, Function<String, ?>>();
        validatorImplements.put(String.class, s -> s);
        validatorImplements.put(I18nString.class, _ -> {
            throw new UnsupportedOperationException("I18n Should not be modified.");
        });
        validatorImplements.put(Integer.class, s -> {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                return null;
            }
        });
        validatorImplements.put(Double.class, s -> {
            try {
                double val = Double.parseDouble(s.trim());
                return Double.isFinite(val) ? val : null;
            } catch (NumberFormatException e) {
                return null;
            }
        });
        validators = Reference2ReferenceMaps.unmodifiable(validatorImplements);

        var defaultValuesImplements = new Reference2ReferenceOpenHashMap<Class<?>, Supplier<?>>();
        defaultValuesImplements.put(String.class, () -> LanguageManager.get("default_string"));
        defaultValuesImplements.put(I18nString.class, () -> {
            throw new UnsupportedOperationException("I18n Should not be added or removed.");
        });
        defaultValuesImplements.put(Integer.class, () -> 0);
        defaultValuesImplements.put(Double.class, () -> 0.0);
        defaultValues = Reference2ReferenceMaps.unmodifiable(defaultValuesImplements);
    }

    public ReorderableList(
            @NotNull String identity,
            @NotNull Class<T> elementClass,
            @NonNull List<Element<T>> value,
            boolean resizable,
            boolean editable
    ) {
        super(identity, value, () -> true);
        this.resizable = resizable;
        this.editable = editable;
        this.elementClass = Objects.requireNonNull(elementClass, "elementClass");
    }

    public ReorderableList(
            @NotNull String identity,
            @NotNull Class<T> elementClass,
            @NonNull List<Element<T>> value,
            @NotNull Supplier<Boolean> displayable,
            boolean resizable,
            boolean editable
    ) {
        super(identity, value, displayable);
        this.resizable = resizable;
        this.editable = editable;
        this.elementClass = Objects.requireNonNull(elementClass, "elementClass");
    }

    /**
     * Returns an iterator over elements of type {@code T}.
     *
     * @return an Iterator.
     */
    @Override
    public @NotNull Iterator<T> iterator() {
        return getValue().stream().map(Element::getValue).iterator();
    }

    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static class Element<T> {
        private @NotNull T value;
        private @NotNull String raw;
        @Setter
        private boolean enabled;

        public static <T> Element<T> of(@NotNull T value, boolean enabled) {
            return new Element<>(value, value.toString(), enabled);
        }

        @SuppressWarnings("unchecked")
        public static <T> Element<T> newElement(@NotNull Class<T> valueClass) {
            Supplier<?> supplier = defaultValues.get(valueClass);
            if (supplier == null) {
                throw new IllegalArgumentException("No default value supplier registered for: " + valueClass.getName());
            }
            T value = (T) supplier.get();
            Objects.requireNonNull(value, "Supplied default value is null for: " + valueClass.getName());
            return new Element<>(value, value.toString(), true);
        }

        @SuppressWarnings("unchecked")
        public void setValue(@NotNull String rawInput) {
            Function<String, ?> parser = validators.get(this.value.getClass());
            if (parser == null) {
                throw new IllegalStateException("No parser registered for type: " + this.value.getClass().getName());
            }
            T newVal = (T) parser.apply(rawInput);
            if (newVal != null) {
                this.value = newVal;
                this.raw = rawInput;
            }
        }
    }
}