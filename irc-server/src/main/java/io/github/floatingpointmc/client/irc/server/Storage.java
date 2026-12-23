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

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

public final class Storage implements AutoCloseable {
    public record Account(long id, String username, String passwordHash) {
    }

    private final HikariDataSource dataSource;

    public Storage(String dbUrl, String dbUser, String dbPass) {
        var config = new HikariConfig();
        config.setJdbcUrl(dbUrl);
        config.setUsername(dbUser);
        config.setPassword(dbPass);
        config.setMaximumPoolSize(8);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(1000);
        config.addDataSourceProperty("connectTimeout", "3000");
        config.addDataSourceProperty("socketTimeout", "5000");
        dataSource = new HikariDataSource(config);
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS irc_accounts (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        username VARCHAR(64) NOT NULL UNIQUE,
                        password_hash VARCHAR(512) NOT NULL,
                        email VARCHAR(254) NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin
                    """);
            ensureEmailColumn(connection);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS irc_operator_overrides (
                        account_id BIGINT NOT NULL PRIMARY KEY,
                        enabled BOOLEAN NOT NULL,
                        FOREIGN KEY (account_id) REFERENCES irc_accounts(id) ON DELETE CASCADE
                    ) ENGINE=InnoDB
                    """);
        } catch (SQLException exception) {
            dataSource.close();
            throw new IllegalStateException("Cannot initialize IRC account table", exception);
        } catch (RuntimeException | Error failure) {
            dataSource.close();
            throw failure;
        }
    }

    private static void ensureEmailColumn(java.sql.Connection connection) throws SQLException {
        String check = """
                SELECT 1 FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'irc_accounts' AND COLUMN_NAME = 'email'
                """;
        try (var statement = connection.prepareStatement(check);
             var rows = statement.executeQuery()) {
            if (rows.next()) return;
        }
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE irc_accounts ADD COLUMN email VARCHAR(254) NULL");
        }
    }

    Set<Long> loadAdminIds() {
        var ids = new HashSet<Long>();
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT account_id FROM irc_operator_overrides WHERE enabled = TRUE")) {
            while (rows.next()) ids.add(rows.getLong(1));
            return ids;
        } catch (SQLException exception) {
            throw new IllegalStateException("Cannot load IRC operators", exception);
        }
    }

    void setOperator(long accountId, boolean enabled) {
        String sql = """
                INSERT INTO irc_operator_overrides (account_id, enabled) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE enabled = VALUES(enabled)
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, accountId);
            statement.setBoolean(2, enabled);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Cannot update IRC operator", exception);
        }
    }

    public Account find(String username) {
        String sql = "SELECT id, username, password_hash FROM irc_accounts WHERE username = ?";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? new Account(rows.getLong(1), rows.getString(2), rows.getString(3)) : null;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Cannot query IRC account", exception);
        }
    }

    public boolean create(String username, String passwordHash, String email) {
        String sql = "INSERT INTO irc_accounts (username, password_hash, email) VALUES (?, ?, ?)";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, passwordHash);
            statement.setString(3, email);
            statement.executeUpdate();
            return true;
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062) {
                return false;
            }
            throw new IllegalStateException("Cannot create IRC account", exception);
        }
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
