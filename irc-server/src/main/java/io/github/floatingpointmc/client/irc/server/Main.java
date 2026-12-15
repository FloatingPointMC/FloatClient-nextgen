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

import java.io.IOException;

@Log4j2
public class Main {
    static void main() {
        String portStr = System.getProperty("floatserver.port");
        String dbUrl = System.getProperty("floatserver.dburl");
        String dbUser = System.getProperty("floatserver.dbuser");
        String dbPass = System.getProperty("floatserver.dbpass");
        if (portStr == null || dbUrl == null || dbUser == null || dbPass == null) {
            log.error("Required properties are missing, port={}, dbUrl={}, dbUser={}, dbPass={}", portStr, dbUrl, dbUser, dbPass);
            return;
        }
        try {
            new IRCServer(portStr, dbUrl, dbUser, dbPass).run();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
