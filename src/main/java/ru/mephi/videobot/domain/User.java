package ru.mephi.videobot.domain;

import java.time.Instant;

public record User(
        long id,
        long chatId,
        String username,
        Instant createdAt
) {}
