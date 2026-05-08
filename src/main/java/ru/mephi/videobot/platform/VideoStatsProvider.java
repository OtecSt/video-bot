package ru.mephi.videobot.platform;

import ru.mephi.videobot.domain.Platform;

public interface VideoStatsProvider {

    Platform platform();

    /** Включён ли провайдер (т.е. сконфигурирован токен). */
    boolean isConfigured();

    /** Запросить актуальную статистику по externalId. Не должен бросать исключения. */
    FetchResult fetch(String externalId);
}
