package ru.mephi.videobot.domain;

public enum FetchStatus {
    /** Видео ещё ни разу не загружалось — только что добавлено. */
    PENDING,
    /** Успешно. */
    OK,
    /** Видео не найдено / удалено / приватное. */
    NOT_FOUND,
    /** Превышен квота / лимит запросов. */
    RATE_LIMITED,
    /** Платформа недоступна или вернула 5xx. */
    PLATFORM_ERROR,
    /** Невалидный/просроченный токен. */
    AUTH_ERROR;

    /** Терминальные ошибки, при которых не имеет смысла авторетраить часто. */
    public boolean isErrorState() {
        return this != OK && this != PENDING;
    }
}
