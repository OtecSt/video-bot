package ru.mephi.videobot.repository;

import org.jdbi.v3.core.Handle;
import ru.mephi.videobot.domain.FetchStatus;
import ru.mephi.videobot.domain.VideoStats;

import java.util.List;

public class VideoStatsRepository {

    public long create(Handle h, long videoId, long views, FetchStatus status, String error) {
        return h.createUpdate("""
                INSERT INTO video_stats(video_id, views, status, error_message)
                VALUES (:vid, :views, :status, :err)
                RETURNING id
                """)
                .bind("vid", videoId)
                .bind("views", views)
                .bind("status", status.name())
                .bind("err", error)
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one();
    }

    public List<VideoStats> historyForVideo(Handle h, long videoId, int limit) {
        return h.createQuery("""
                SELECT * FROM video_stats
                 WHERE video_id = :vid
                 ORDER BY fetched_at DESC, id DESC
                 LIMIT :lim
                """)
                .bind("vid", videoId)
                .bind("lim", limit)
                .map(RowMappers.videoStats())
                .list();
    }
}
