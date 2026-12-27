package com.cinema.util;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Manages HikariCP connection pool, auto-creates the database & schema on first launch,
 * and supports testing/reconfiguring database settings at runtime.
 */
public final class DatabaseManager {
    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);
    private static final Pattern JDBC_DB_PATTERN = Pattern.compile("^(jdbc:mysql://[^/?]+)/([^?]+)(\\?.*)?$");

    private static volatile HikariDataSource dataSource;
    private static volatile AppConfig activeConfig;

    private DatabaseManager() {}

    public static synchronized void initialize(AppConfig config) throws SQLException {
        activeConfig = config;
        ensureDatabaseExists(config.getDbUrl(), config.getDbUser(), config.getDbPassword());

        HikariDataSource newDs = buildPool(config.getDbUrl(), config.getDbUser(), config.getDbPassword());
        try (Connection conn = newDs.getConnection()) {
            runSchemaSql(conn);
        } catch (SQLException e) {
            newDs.close();
            throw e;
        }

        HikariDataSource oldDs = dataSource;
        dataSource = newDs;
        if (oldDs != null && !oldDs.isClosed()) {
            oldDs.close();
        }
        log.info("Kết nối cơ sở dữ liệu thành công: {}", config.getDbUrl());
    }

    public static synchronized void reinitialize(AppConfig config) throws SQLException {
        initialize(config);
    }

    public static Connection getConnection() throws SQLException {
        HikariDataSource ds = dataSource;
        if (ds == null || ds.isClosed()) {
            throw new SQLException("Kết nối cơ sở dữ liệu chưa được khởi tạo.");
        }
        return ds.getConnection();
    }

    public static boolean isInitialized() {
        return dataSource != null && !dataSource.isClosed();
    }

    public static boolean isDatabaseEmpty() {
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            return rs.next() && rs.getInt(1) == 0;
        } catch (SQLException e) {
            throw new DataAccessException("Không thể kiểm tra dữ liệu ban đầu: " + e.getMessage(), e);
        }
    }

    public static String testConnection(String url, String user, String password) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            String serverUrl = extractServerUrl(url);
            try (Connection conn = DriverManager.getConnection(serverUrl, user, password != null ? password : "");
                 Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT VERSION()")) {
                if (rs.next()) {
                    return "Kết nối thành công! Phiên bản server: " + rs.getString(1);
                }
                return "Kết nối thành công!";
            }
        } catch (Exception e) {
            return "Lỗi: " + e.getMessage();
        }
    }

    public static boolean canConnect(String url, String user, String password) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            String serverUrl = extractServerUrl(url);
            try (Connection conn = DriverManager.getConnection(serverUrl, user, password != null ? password : "")) {
                return conn.isValid(3);
            }
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            log.info("Đã đóng HikariCP connection pool.");
        }
    }

    public static AppConfig getActiveConfig() {
        return activeConfig;
    }

    private static HikariDataSource buildPool(String url, String user, String password) {
        HikariConfig hc = new HikariConfig();
        hc.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hc.setJdbcUrl(url);
        hc.setUsername(user);
        hc.setPassword(password != null ? password : "");
        hc.setMaximumPoolSize(12);
        hc.setMinimumIdle(2);
        hc.setConnectionTimeout(8000);
        hc.setIdleTimeout(300_000);
        hc.setPoolName("cinema-desktop-pool");
        hc.setConnectionInitSql("SET SESSION time_zone = '+07:00'");
        hc.addDataSourceProperty("cachePrepStmts", "true");
        hc.addDataSourceProperty("prepStmtCacheSize", "250");
        hc.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        return new HikariDataSource(hc);
    }

    private static void ensureDatabaseExists(String url, String user, String password) throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("Thiếu driver MySQL Connector/J", e);
        }
        Matcher m = JDBC_DB_PATTERN.matcher(url.trim());
        if (!m.matches()) {
            return;
        }
        String serverBase = m.group(1);
        String dbName = m.group(2);
        String params = m.group(3) != null ? m.group(3) : "";
        if (!dbName.matches("[a-zA-Z0-9_]+")) {
            throw new SQLException("Tên database không hợp lệ: " + dbName);
        }
        String serverUrl = serverBase + "/" + params;
        try (Connection conn = DriverManager.getConnection(serverUrl, user, password != null ? password : "");
             Statement st = conn.createStatement()) {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + dbName
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            log.info("Đã kiểm tra/tạo database `{}`.", dbName);
        }
    }

    private static String extractServerUrl(String url) {
        Matcher m = JDBC_DB_PATTERN.matcher(url.trim());
        if (m.matches()) {
            return m.group(1) + "/" + (m.group(3) != null ? m.group(3) : "");
        }
        return url;
    }

    public static void runSchemaSql(Connection conn) throws SQLException {
        InputStream in = DatabaseManager.class.getResourceAsStream("/db/schema.sql");
        if (in == null) {
            throw new SQLException("Không tìm thấy file /db/schema.sql trong resources.");
        }
        List<String> statements = parseSqlStatements(in);
        try (Statement st = conn.createStatement()) {
            for (String sql : statements) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
        }
        log.info("Đã chạy {} câu lệnh khởi tạo schema.", statements.size());
    }

    private static List<String> parseSqlStatements(InputStream in) throws SQLException {
        List<String> result = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                    continue;
                }
                sb.append(line).append('\n');
                if (trimmed.endsWith(";")) {
                    String stmt = sb.toString().trim();
                    if (stmt.endsWith(";")) {
                        stmt = stmt.substring(0, stmt.length() - 1);
                    }
                    result.add(stmt);
                    sb.setLength(0);
                }
            }
        } catch (Exception e) {
            throw new SQLException("Lỗi đọc file schema.sql: " + e.getMessage(), e);
        }
        return result;
    }
}
