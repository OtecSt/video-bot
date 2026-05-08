package ru.mephi.videobot.platform;

import ru.mephi.videobot.domain.Platform;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Реестр сконфигурированных провайдеров. Если по платформе нет провайдера или
 * он не настроен — возвращаем Optional.empty(), вызывающий код решает что делать.
 */
public class ProviderRegistry {

    private final Map<Platform, VideoStatsProvider> byPlatform = new EnumMap<>(Platform.class);

    public ProviderRegistry register(VideoStatsProvider provider) {
        byPlatform.put(provider.platform(), provider);
        return this;
    }

    public Optional<VideoStatsProvider> find(Platform platform) {
        VideoStatsProvider p = byPlatform.get(platform);
        if (p == null || !p.isConfigured()) return Optional.empty();
        return Optional.of(p);
    }

    public boolean isConfigured(Platform platform) {
        return find(platform).isPresent();
    }
}
