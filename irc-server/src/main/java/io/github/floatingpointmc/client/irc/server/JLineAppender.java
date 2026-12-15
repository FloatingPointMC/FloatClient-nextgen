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

import java.io.Serializable;
import java.nio.charset.StandardCharsets;

@Plugin(
        name = "JLine",
        category = Core.CATEGORY_NAME,
        elementType = Appender.ELEMENT_TYPE,
        printObject = true
)
public final class JLineAppender extends AbstractAppender {
    private static volatile LineReader reader;

    public JLineAppender(
            String name,
            Filter filter,
            Layout<? extends Serializable> layout
    ) {
        super(name, filter, layout, true, Property.EMPTY_ARRAY);
    }

    public static void setReader(LineReader reader) {
        JLineAppender.reader = reader;
    }

    @Override
    public void append(LogEvent event) {
        LineReader current = reader;

        if (current == null) {
            return;
        }

        String message = new String(
                getLayout().toByteArray(event),
                StandardCharsets.UTF_8
        );

        synchronized (current) {
            current.printAbove(message.stripTrailing());
        }
    }

    @PluginFactory
    public static JLineAppender createAppender(
            @PluginAttribute("name") String name,
            @PluginElement("Filter") Filter filter,
            @PluginElement("Layout") Layout<? extends Serializable> layout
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