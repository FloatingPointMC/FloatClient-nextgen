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

import lombok.extern.log4j.Log4j2;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;

@Log4j2
public class ConsoleThread extends Thread implements AutoCloseable {
    private final ConsoleCommands commands;
    private final CountDownLatch stop;
    private final Terminal terminal;
    private final LineReader reader;

    ConsoleThread(ServerMessageHandler handler, CountDownLatch stop) throws IOException {
        this(new ConsoleCommands(handler, stop), stop);
    }

    ConsoleThread(ConsoleCommands commands, CountDownLatch stop) throws IOException {
        super("Console Thread");
        this.commands = commands;
        this.stop = stop;
        setDaemon(true);
        terminal = TerminalBuilder.builder()
                .system(true)
                .encoding(StandardCharsets.UTF_8)
                .stdinEncoding(StandardCharsets.UTF_8)
                .stdoutEncoding(StandardCharsets.UTF_8)
                .stderrEncoding(StandardCharsets.UTF_8)
                .build();
        reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .build();
        JLineAppender.setReader(reader);
    }

    @Override
    public void run() {
        try {
            while (stop.getCount() != 0) {
                String line;
                try {
                    line = reader.readLine("> ");
                } catch (UserInterruptException e) {
                    continue;
                } catch (EndOfFileException e) {
                    break;
                }
                commands.execute(line);
            }
        } finally {
            JLineAppender.setReader(null);
        }
    }

    @Override
    public void close() throws IOException {
        JLineAppender.setReader(null);
        terminal.close();
    }
}
