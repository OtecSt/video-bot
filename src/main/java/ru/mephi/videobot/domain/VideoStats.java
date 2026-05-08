package ru.mephi.videobot.domain;

import java.time.Instant;

public record VideoStats(
        long id,
        long videoId,
        long views,
        FetchStatus status,
        String errorMessage,
        Instant fetchedAt
) {}
