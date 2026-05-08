package ru.mephi.videobot;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.postgres.PostgresPlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;
import ru.mephi.videobot.bot.BotAccessControl;
import ru.mephi.videobot.bot.VideoStatsBot;
import ru.mephi.videobot.config.AppConfig;
import ru.mephi.videobot.platform.PlatformResolver;
import ru.mephi.videobot.platform.ProviderRegistry;
import ru.mephi.videobot.platform.vk.VkVideoProvider;
import ru.mephi.videobot.platform.youtube.YouTubeProvider;
import ru.mephi.videobot.repository.UserRepository;
import ru.mephi.videobot.repository.VideoRepository;
import ru.mephi.videobot.repository.VideoStatsRepository;
import ru.mephi.videobot.service.StatsRefreshScheduler;
import ru.mephi.videobot.service.VideoService;
import ru.mephi.videobot.web.ApiServer;

import javax.sql.DataSource;

public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        AppConfig cfg = AppConfig.fromEnv();
        log.info("Starting video-stats-bot, db={}@{}:{}/{}",
                cfg.dbUser(), cfg.dbHost(), cfg.dbPort(), cfg.dbName());

        DataSource ds = buildDataSource(cfg);
        runMigrations(ds);

        Jdbi jdbi = Jdbi.create(ds).installPlugin(new PostgresPlugin());

        // platform providers
        var youtube = new YouTubeProvider(cfg.youtubeApiKey());
        var vk      = new VkVideoProvider(cfg.vkAccessToken());
        var registry = new ProviderRegistry().register(youtube).register(vk);
        log.info("Providers configured: youtube={}, vk={}", youtube.isConfigured(), vk.isConfigured());

        // services
        VideoService videoService = new VideoService(
                jdbi,
                new UserRepository(),
                new VideoRepository(),
                new VideoStatsRepository(),
                new PlatformResolver(),
                registry
        );

        // background refresh
        StatsRefreshScheduler scheduler = new StatsRefreshScheduler(videoService, cfg.refreshPeriod());
        scheduler.start();

        // HTTP server
        ApiServer api = new ApiServer(cfg.appPort(), cfg.adminToken(), videoService);
        var http = api.start();

        // Telegram bot
        VideoStatsBot bot = null;
        if (cfg.botEnabled()) {
            try {
                BotAccessControl access = new BotAccessControl(cfg.allowedChatIds());
                if (access.isOpen()) {
                    log.warn("ALLOWED_CHAT_IDS is empty — bot is open to ANY chat. Set ALLOWED_CHAT_IDS in production.");
                }
                bot = new VideoStatsBot(cfg.telegramBotToken(), cfg.telegramBotUsername(), access, videoService);
                TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
                botsApi.registerBot(bot);
                log.info("Telegram bot @{} registered, allowed chats: {}",
                        cfg.telegramBotUsername(),
                        access.isOpen() ? "ALL (open mode)" : access.allowed());
            } catch (TelegramApiException e) {
                log.error("Failed to register Telegram bot — приложение продолжит работать без бота", e);
            }
        } else {
            log.warn("TELEGRAM_BOT_TOKEN/USERNAME не заданы — Telegram-бот не запущен. HTTP API доступен по /healthz и /admin/*");
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down...");
            try { scheduler.stop(); } catch (Exception ignored) {}
            try { http.stop(); } catch (Exception ignored) {}
            if (ds instanceof HikariDataSource hd) hd.close();
        }, "shutdown-hook"));
    }

    private static DataSource buildDataSource(AppConfig cfg) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(cfg.jdbcUrl());
        hc.setUsername(cfg.dbUser());
        hc.setPassword(cfg.dbPassword());
        hc.setMaximumPoolSize(8);
        hc.setMinimumIdle(2);
        hc.setPoolName("videobot-pool");
        hc.setConnectionTimeout(10_000);
        return new HikariDataSource(hc);
    }

    private static void runMigrations(DataSource ds) {
        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .load();
        flyway.migrate();
        log.info("Flyway migrations applied");
    }

    private Main() {}
}
