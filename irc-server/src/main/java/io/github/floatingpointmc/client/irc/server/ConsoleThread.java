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

@Log4j2
public class ConsoleThread extends Thread {
    private final Terminal terminal;
    private final LineReader reader;

    public ConsoleThread() throws IOException {
        super("Console Thread");
        setDaemon(true);
        terminal = TerminalBuilder.builder()
                .system(true)
                .build();
        reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .build();
        JLineAppender.setReader(reader);
    }

    @Override
    public void run() {
        while (true) {
            String line;
            try {
                line = reader.readLine("> ");
            } catch (UserInterruptException e) {
                continue;
            } catch (EndOfFileException e) {
                break;
            }
            handleCommand(line);
        }
    }

    private void handleCommand(String line) {
        if (line.isBlank()) return;
        String[] args = line.split(" ");
        switch (args[0]) {
            case "stop", "end", "exit" -> {
                IRCServer.INSTANCE.stopServer();
                while (true) {
                    Thread.onSpinWait();
                }
            }
            default -> log.info("Unknown command: {}", args[0]);
        }
    }
}
