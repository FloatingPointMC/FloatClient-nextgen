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
import java.util.Locale;
import java.util.concurrent.CountDownLatch;

@Log4j2
public class ConsoleThread extends Thread implements AutoCloseable {
    private final ServerMessageHandler handler;
    private final CountDownLatch stop;
    private final Terminal terminal;
    private final LineReader reader;

    ConsoleThread(ServerMessageHandler handler, CountDownLatch stop) throws IOException {
        super("Console Thread");
        this.handler = handler;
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
        while (stop.getCount() != 0) {
            String line;
            try {
                line = reader.readLine("> ");
            } catch (UserInterruptException e) {
                continue;
            } catch (EndOfFileException e) {
                break;
            }
            try {
                handleCommand(line);
            } catch (IllegalArgumentException invalid) {
                log.warn("用法：ban|mute <账号> <秒数，-1 表示永久> <原因>，unban|unmute <账号> 或 kick <账号> [原因]");
            } catch (Exception failure) {
                log.error("管理操作失败：{}", failure.getClass().getSimpleName());
            }
        }
    }

    private void handleCommand(String line) {
        if (line.isBlank()) return;
        line = line.strip();
        String[] parts = line.split("\\s+", 2);
        String verb = parts[0].toLowerCase(Locale.ROOT);
        switch (verb) {
            case "stop", "end", "exit" -> stop.countDown();
            case "op", "deop" -> {
                if (parts.length != 2 || parts[1].chars().anyMatch(Character::isWhitespace)) {
                    log.warn("用法：{} <账号>", verb);
                    return;
                }
                boolean enabled = verb.equals("op");
                String failure = handler.setOperator(parts[1], enabled);
                if (failure != null) log.warn("{} 失败：{}", verb, failure);
                else log.info("已{}账号 {} 的管理员权限", enabled ? "授予" : "撤销", parts[1]);
            }
            case "ban", "mute", "unban", "unmute", "kick" -> {
                var command = Moderation.parse(line);
                var failure = handler.moderate(command);
                if (failure != null) log.warn("{}", failure);
                else log.info("已对账号 {} 执行 {}", command.username(), verb);
            }
            default -> log.info("可用命令：op, deop, ban, mute, unban, unmute, kick, stop");
        }
    }

    @Override
    public void close() throws IOException {
        JLineAppender.setReader(null);
        terminal.close();
    }
}
