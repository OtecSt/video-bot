package ru.mephi.videobot.service;

import org.jdbi.v3.core.Jdbi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.mephi.videobot.domain.FetchStatus;
import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.domain.Video;
import ru.mephi.videobot.exception.DomainException;
import ru.mephi.videobot.platform.FetchResult;
import ru.mephi.videobot.platform.PlatformResolver;
import ru.mephi.videobot.platform.ProviderRegistry;
import ru.mephi.videobot.platform.VideoStatsProvider;
import ru.mephi.videobot.repository.UserRepository;
import ru.mephi.videobot.repository.VideoRepository;
import ru.mephi.videobot.repository.VideoStatsRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class VideoService {

    private static final Logger log = LoggerFactory.getLogger(VideoService.class);

    private final Jdbi jdbi;
    private final UserRepository users;
    private final VideoRepository videos;
    private final VideoStatsRepository stats;
    private final PlatformResolver resolver;
    private final ProviderRegistry providers;

    public VideoService(Jdbi jdbi,
                        UserRepository users,
                        VideoRepository videos,
                        VideoStatsRepository stats,
                        PlatformResolver resolver,
                        ProviderRegistry providers) {
        this.jdbi = jdbi;
        this.users = users;
        this.videos = videos;
        this.stats = stats;
        this.resolver = resolver;
        this.providers = providers;
    }

    /**
     * Добавляет видео в библиотеку. Идемпотентно по (platform, external_id):
     * если видео уже было добавлено — возвращаем существующую запись без дубля.
     * Сразу после insert делает первый fetch статистики.
     */
    public AddResult addByUrl(long chatId, String username, String rawUrl) {
        var resolved = resolver.resolve(rawUrl)
                .orElseThrow(() -> new DomainException("не удалось распознать платформу. Поддерживаются ссылки YouTube и VK Video."));

        if (!providers.isConfigured(resolved.platform())) {
            throw new DomainException("платформа " + resolved.platform().displayName()
                    + " пока не подключена. Обратитесь к администратору.");
        }

        Video saved = jdbi.inTransaction(h -> {
            long userId = users.upsertByChatId(h, chatId, username);
            Optional<Video> existing = videos.findByPlatformAndExternalId(h, resolved.platform(), resolved.externalId());
            if (existing.isPresent()) return existing.get();
            long id = videos.create(h, resolved.platform(), resolved.externalId(),
                    resolved.normalizedUrl(), null, null, userId);
            return videos.findById(h, id).orElseThrow();
        });

        boolean wasNew = saved.lastStatus() == FetchStatus.PENDING && saved.lastFetchedAt() == null;
        // первый fetch (синхронный, чтобы пользователь увидел результат сразу)
        Video refreshed = refreshOne(saved.id()).orElse(saved);
        return new AddResult(refreshed, wasNew);
    }

    public List<Video> listAll() {
        return jdbi.withHandle(videos::findAll);
    }

    public Optional<Video> get(long id) {
        return jdbi.withHandle(h -> videos.findById(h, id));
    }

    public VideoRepository.TotalsRow totals() {
        return jdbi.withHandle(videos::totals);
    }

    /**
     * Обновляет статистику одного видео. Никогда не бросает исключение — все ошибки
     * упаковывает в last_status / last_error. Возвращает обновлённую запись или
     * Optional.empty(), если видео исчезло между запросами.
     */
    public Optional<Video> refreshOne(long videoId) {
        Optional<Video> opt = jdbi.withHandle(h -> videos.findById(h, videoId));
        if (opt.isEmpty()) return Optional.empty();
        Video v = opt.get();

        VideoStatsProvider provider = providers.find(v.platform()).orElse(null);
        FetchResult result;
        if (provider == null) {
            result = FetchResult.authError("provider " + v.platform() + " not configured");
        } else {
            result = provider.fetch(v.externalId());
        }
        Instant now = Instant.now();

        jdbi.useTransaction(h -> {
            videos.updateStats(h, videoId, result.views(), result.status(),
                    result.errorMessage(), now, result.title(), result.channel());
            stats.create(h, videoId, result.views(), result.status(), result.errorMessage());
        });
        return jdbi.withHandle(h -> videos.findById(h, videoId));
    }

    /**
     * Bulk-обновление: вызывается фоновым планировщиком и админ-эндпоинтом.
     * Не падает, агрегирует результаты по статусам.
     */
    public RefreshAllResult refreshAll() {
        List<Video> all = listAll();
        int ok = 0, error = 0;
        for (Video v : all) {
            try {
                Video refreshed = refreshOne(v.id()).orElse(v);
                if (refreshed.lastStatus() == FetchStatus.OK) ok++; else error++;
            } catch (Exception e) {
                log.warn("refresh failed for video id={}", v.id(), e);
                error++;
            }
        }
        return new RefreshAllResult(all.size(), ok, error);
    }

    public boolean delete(long id) {
        return jdbi.inTransaction(h -> videos.delete(h, id));
    }

    public record AddResult(Video video, boolean wasNew) {}
    public record RefreshAllResult(int total, int ok, int error) {}
}
