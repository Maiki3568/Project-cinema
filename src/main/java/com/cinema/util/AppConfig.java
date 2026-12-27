package com.cinema.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Loads configuration from config.properties (environment variables CINEMA_DB_* take priority).
 */
public class AppConfig {
    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);
    public static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    public static final String DEFAULT_USER = "root";
    public static final String DEFAULT_PASSWORD = "";

    private static AppConfig instance;

    private final Path configPath;
    private String dbUrl;
    private String dbUser;
    private String dbPassword;
    private String theme = "dark";

    private AppConfig(Path configPath) {
        this.configPath = configPath;
        load();
    }

    public static synchronized AppConfig getInstance() {
        if (instance == null) {
            Path cwdConfig = Path.of("config.properties");
            Path path = Files.exists(cwdConfig) ? cwdConfig : cwdConfig.toAbsolutePath();
            instance = new AppConfig(path);
        }
        return instance;
    }

    public static AppConfig forTest(String url, String user, String password) {
        String envTestUrl = System.getenv("CINEMA_TEST_DB_URL");
        String effectiveUrl = (envTestUrl != null && !envTestUrl.isBlank()) ? envTestUrl.trim() : url;
        if (effectiveUrl == null || !effectiveUrl.contains("/cinema_desktop_test")) {
            throw new IllegalArgumentException("SAFETY ABORT: test DB URL must target cinema_desktop_test, got: " + effectiveUrl);
        }
        AppConfig cfg = new AppConfig(Path.of("target/test-config.properties"));
        cfg.dbUrl = effectiveUrl;
        cfg.dbUser = user;
        cfg.dbPassword = password;
        return cfg;
    }

    private void load() {
        Properties props = new Properties();
        if (Files.exists(configPath)) {
            try (InputStream in = Files.newInputStream(configPath)) {
                props.load(in);
                log.info("Đã đọc cấu hình từ {}", configPath.toAbsolutePath());
            } catch (IOException e) {
                log.warn("Không thể đọc {}: {}", configPath, e.getMessage());
            }
        }
        this.dbUrl = envOrProp("CINEMA_DB_URL", props.getProperty("db.url"), DEFAULT_URL);
        this.dbUser = envOrProp("CINEMA_DB_USER", props.getProperty("db.user"), DEFAULT_USER);
        this.dbPassword = envOrPropRaw("CINEMA_DB_PASSWORD", props.getProperty("db.password"), DEFAULT_PASSWORD);
        String loadedTheme = props.getProperty("ui.theme", "dark");
        this.theme = "light".equalsIgnoreCase(loadedTheme) ? "light" : "dark";
    }

    private String envOrProp(String envKey, String propVal, String fallback) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) return env.trim();
        if (propVal != null && !propVal.isBlank()) return propVal.trim();
        return fallback;
    }

    private String envOrPropRaw(String envKey, String propVal, String fallback) {
        String env = System.getenv(envKey);
        if (env != null) return env;
        if (propVal != null) return propVal;
        return fallback;
    }

    public void save() {
        Properties props = new Properties();
        props.setProperty("db.url", dbUrl != null ? dbUrl : DEFAULT_URL);
        props.setProperty("db.user", dbUser != null ? dbUser : DEFAULT_USER);
        props.setProperty("db.password", dbPassword != null ? dbPassword : "");
        props.setProperty("ui.theme", theme != null ? theme : "dark");
        try {
            if (configPath.getParent() != null) {
                Files.createDirectories(configPath.getParent());
            }
            try (OutputStream out = Files.newOutputStream(configPath)) {
                props.store(out, "Cinema Booking System Desktop Configuration");
            }
            log.info("Đã lưu cấu hình vào {}", configPath.toAbsolutePath());
        } catch (IOException e) {
            log.error("Không thể lưu cấu hình vào {}", configPath, e);
            throw new DataAccessException("Không thể lưu file cấu hình: " + e.getMessage(), e);
        }
    }

    public String getDbUrl() { return dbUrl; }
    public void setDbUrl(String dbUrl) { this.dbUrl = dbUrl; }

    public String getDbUser() { return dbUser; }
    public void setDbUser(String dbUser) { this.dbUser = dbUser; }

    public String getDbPassword() { return dbPassword; }
    public void setDbPassword(String dbPassword) { this.dbPassword = dbPassword; }

    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = "light".equalsIgnoreCase(theme) ? "light" : "dark"; }

    public boolean isDarkTheme() { return !"light".equalsIgnoreCase(theme); }
}
