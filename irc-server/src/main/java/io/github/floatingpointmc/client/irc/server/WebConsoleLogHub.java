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

package io.github.floatingpointmc.client.irc.server;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

final class WebConsoleLogHub {
    private static final int MAX_LINES = 500;
    private static final ArrayDeque<String> BUFFER = new ArrayDeque<>(MAX_LINES);
    private static final CopyOnWriteArrayList<Consumer<String>> LISTENERS = new CopyOnWriteArrayList<>();

    private WebConsoleLogHub() {
    }

    static void publish(String line) {
        if (line == null) return;
        synchronized (BUFFER) {
            if (BUFFER.size() >= MAX_LINES) {
                BUFFER.removeFirst();
            }
            BUFFER.addLast(line);
        }
        for (Consumer<String> listener : LISTENERS) {
            try {
                listener.accept(line);
            } catch (RuntimeException ignored) {
                // Never let a web console subscriber disrupt logging.
            }
        }
    }

    static List<String> snapshot() {
        synchronized (BUFFER) {
            return new ArrayList<>(BUFFER);
        }
    }

    static AutoCloseable subscribe(Consumer<String> listener) {
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    static void clearForTest() {
        synchronized (BUFFER) {
            BUFFER.clear();
        }
        LISTENERS.clear();
    }
}
