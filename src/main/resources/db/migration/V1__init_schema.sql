-- Telegram users (allowlist по chat_id)
CREATE TABLE users (
    id          BIGSERIAL PRIMARY KEY,
    chat_id     BIGINT       NOT NULL UNIQUE,
    username    VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Видео: одно физическое видео = одна строка
CREATE TABLE videos (
    id                BIGSERIAL PRIMARY KEY,
    platform          VARCHAR(16)   NOT NULL,
    external_id       VARCHAR(128)  NOT NULL,
    url               TEXT          NOT NULL,
    title             VARCHAR(512),
    channel           VARCHAR(255),
    added_by          BIGINT        NOT NULL REFERENCES users(id),
    added_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    last_views        BIGINT        NOT NULL DEFAULT 0,
    last_fetched_at   TIMESTAMPTZ,
    last_status       VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    last_error        TEXT,
    CONSTRAINT chk_videos_platform CHECK (platform IN ('YOUTUBE','VK_VIDEO')),
    CONSTRAINT chk_videos_status   CHECK (last_status IN ('PENDING','OK','NOT_FOUND','RATE_LIMITED','PLATFORM_ERROR','AUTH_ERROR')),
    CONSTRAINT chk_videos_views    CHECK (last_views >= 0),
    CONSTRAINT uq_videos_platform_external UNIQUE (platform, external_id)
);

-- История обновлений просмотров: для аналитики и дополнительных баллов
CREATE TABLE video_stats (
    id            BIGSERIAL PRIMARY KEY,
    video_id      BIGINT        NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    views         BIGINT        NOT NULL DEFAULT 0,
    status        VARCHAR(16)   NOT NULL,
    error_message TEXT,
    fetched_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_stats_status CHECK (status IN ('OK','NOT_FOUND','RATE_LIMITED','PLATFORM_ERROR','AUTH_ERROR')),
    CONSTRAINT chk_stats_views  CHECK (views >= 0)
);
