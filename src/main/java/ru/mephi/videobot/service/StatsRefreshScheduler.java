package ru.mephi.videobot.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Периодический фоновый рефреш всей библиотеки. Запускается раз в N минут.
 * Если предыдущий цикл ещё не завершён — следующий тик ждёт его (single-thread).
 */
public class StatsRefreshScheduler {

    private static final Logger log = LoggerFactory.getLogger(StatsRefreshScheduler.class);

    private final VideoService videoService;
    private final Duration period;
    private final ScheduledExecutorService executor;

    public StatsRefreshScheduler(VideoService videoService, Duration period) {
        this.videoService = videoService;
        this.period = period;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "stats-refresh");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        long initialDelay = Math.min(60, period.toSeconds());
        executor.scheduleWithFixedDelay(this::tick, initialDelay, period.toSeconds(), TimeUnit.SECONDS);
        log.info("Stats refresh scheduler started, period={}s", period.toSeconds());
    }

    private void tick() {
        try {
            VideoService.RefreshAllResult result = videoService.refreshAll();
            if (result.total() > 0) {
                log.info("Refresh tick: total={}, ok={}, errors={}", result.total(), result.ok(), result.error());
            }
        } catch (Throwable t) {
            // важно ловить throwable, иначе ScheduledExecutor молча перестаёт планировать
            log.error("Refresh tick failed", t);
        }
    }

    public void stop() {
        executor.shutdownNow();
    }
}
