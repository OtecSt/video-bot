package ru.mephi.videobot.domain;

import java.time.Instant;

public record Video(
        long id,
        Platform platform,
        String externalId,
        String url,
        String title,
        String channel,
        long addedBy,
        Instant addedAt,
        long lastViews,
        Instant lastFetchedAt,
        FetchStatus lastStatus,
        String lastError
) {}
