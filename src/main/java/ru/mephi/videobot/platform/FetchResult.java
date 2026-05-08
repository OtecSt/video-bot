package ru.mephi.videobot.platform;

import ru.mephi.videobot.domain.FetchStatus;

/**
 * Результат запроса статистики у внешней платформы.
 * Положительный исход: status=OK, заполнены views/title/channel.
 * Ошибочные исходы: status=ERROR-class, заполнен errorMessage.
 */
public record FetchResult(
        FetchStatus status,
        long views,
        String title,
        String channel,
        String errorMessage
) {
    public static FetchResult ok(long views, String title, String channel) {
        return new FetchResult(FetchStatus.OK, views, title, channel, null);
    }

    public static FetchResult notFound(String message) {
        return new FetchResult(FetchStatus.NOT_FOUND, 0, null, null, message);
    }

    public static FetchResult rateLimited(String message) {
        return new FetchResult(FetchStatus.RATE_LIMITED, 0, null, null, message);
    }

    public static FetchResult platformError(String message) {
        return new FetchResult(FetchStatus.PLATFORM_ERROR, 0, null, null, message);
    }

    public static FetchResult authError(String message) {
        return new FetchResult(FetchStatus.AUTH_ERROR, 0, null, null, message);
    }
}
