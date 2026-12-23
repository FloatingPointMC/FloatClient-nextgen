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

import org.apache.logging.log4j.core.*;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.config.plugins.Plugin;
import org.apache.logging.log4j.core.config.plugins.PluginAttribute;
import org.apache.logging.log4j.core.config.plugins.PluginElement;
import org.apache.logging.log4j.core.config.plugins.PluginFactory;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.jline.reader.LineReader;

import java.nio.charset.StandardCharsets;

@Plugin(
        name = "JLine",
        category = Core.CATEGORY_NAME,
        elementType = Appender.ELEMENT_TYPE,
        printObject = true
)
public final class JLineAppender extends AbstractAppender {
    private static volatile LineReader reader;
    private final StringLayout messageLayout;

    public JLineAppender(
            String name,
            Filter filter,
            StringLayout layout
    ) {
        super(name, filter, layout, true, Property.EMPTY_ARRAY);
        messageLayout = layout;
    }

    public static void setReader(LineReader reader) {
        JLineAppender.reader = reader;
    }

    @Override
    public void append(LogEvent event) {
        LineReader current = reader;
        String message = messageLayout.toSerializable(event);
        String trimmed = message.stripTrailing();
        WebConsoleLogHub.publish(trimmed);
        if (current == null) {
            System.out.writeBytes(message.getBytes(StandardCharsets.UTF_8));
            return;
        }

        synchronized (current) {
            current.printAbove(trimmed);
        }
    }

    @PluginFactory
    public static JLineAppender createAppender(
            @PluginAttribute("name") String name,
            @PluginElement("Filter") Filter filter,
            @PluginElement("Layout") StringLayout layout
    ) {
        if (name == null) {
            LOGGER.error("No name provided for JLineAppender");
            return null;
        }

        if (layout == null) {
            layout = PatternLayout.createDefaultLayout();
        }

        return new JLineAppender(name, filter, layout);
    }
}
