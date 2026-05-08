package ru.mephi.videobot.config;

import java.time.Duration;

public record AppConfig(
        // db
        String dbHost, int dbPort, String dbName, String dbUser, String dbPassword,
        // http
        int appPort, String adminToken,
        // telegram
        String telegramBotToken, String telegramBotUsername, String allowedChatIds,
        // platforms
        String youtubeApiKey, String vkAccessToken,
        // refresh
        Duration refreshPeriod
) {
    public static AppConfig fromEnv() {
        return new AppConfig(
                env("DB_HOST", "localhost"),
                Integer.parseInt(env("DB_PORT", "5432")),
                env("DB_NAME", "videobot"),
                env("DB_USER", "videobot"),
                env("DB_PASSWORD", "videobot"),
                Integer.parseInt(env("APP_PORT", "8080")),
                env("ADMIN_TOKEN", ""),
                env("TELEGRAM_BOT_TOKEN", ""),
                env("TELEGRAM_BOT_USERNAME", ""),
                env("ALLOWED_CHAT_IDS", ""),
                env("YOUTUBE_API_KEY", ""),
                env("VK_ACCESS_TOKEN", ""),
                Duration.ofMinutes(Long.parseLong(env("REFRESH_PERIOD_MINUTES", "30")))
        );
    }

    public String jdbcUrl() {
        return "jdbc:postgresql://" + dbHost + ":" + dbPort + "/" + dbName;
    }

    public boolean botEnabled() {
        return telegramBotToken != null && !telegramBotToken.isBlank()
                && telegramBotUsername != null && !telegramBotUsername.isBlank();
    }

    private static String env(String key, String dflt) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? dflt : v;
    }
}
