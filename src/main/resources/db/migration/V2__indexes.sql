CREATE INDEX idx_videos_added_by         ON videos(added_by);
CREATE INDEX idx_videos_platform         ON videos(platform);
CREATE INDEX idx_videos_last_fetched_at  ON videos(last_fetched_at NULLS FIRST);
CREATE INDEX idx_videos_added_at         ON videos(added_at DESC);

CREATE INDEX idx_stats_video_id          ON video_stats(video_id);
CREATE INDEX idx_stats_fetched_at        ON video_stats(fetched_at DESC);
