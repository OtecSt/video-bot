package ru.mephi.videobot.repository;

import org.jdbi.v3.core.Handle;
import ru.mephi.videobot.domain.FetchStatus;
import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.domain.Video;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class VideoRepository {

    public Optional<Video> findById(Handle h, long id) {
        return h.createQuery("SELECT * FROM videos WHERE id = :id")
                .bind("id", id)
                .map(RowMappers.video())
                .findOne();
    }

    public Optional<Video> findByPlatformAndExternalId(Handle h, Platform platform, String externalId) {
        return h.createQuery("SELECT * FROM videos WHERE platform = :p AND external_id = :ext")
                .bind("p", platform.name())
                .bind("ext", externalId)
                .map(RowMappers.video())
                .findOne();
    }

    public List<Video> findAll(Handle h) {
        return h.createQuery("SELECT * FROM videos ORDER BY added_at DESC, id DESC")
                .map(RowMappers.video())
                .list();
    }

    public List<Video> findByAddedBy(Handle h, long userId) {
        return h.createQuery("""
                SELECT * FROM videos WHERE added_by = :uid
                ORDER BY added_at DESC, id DESC
                """)
                .bind("uid", userId)
                .map(RowMappers.video())
                .list();
    }

    public long create(Handle h, Platform platform, String externalId, String url,
                       String title, String channel, long addedBy) {
        return h.createUpdate("""
                INSERT INTO videos(platform, external_id, url, title, channel, added_by, last_status)
                VALUES (:p, :ext, :url, :title, :channel, :added_by, 'PENDING')
                RETURNING id
                """)
                .bind("p", platform.name())
                .bind("ext", externalId)
                .bind("url", url)
                .bind("title", title)
                .bind("channel", channel)
                .bind("added_by", addedBy)
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one();
    }

    public int updateStats(Handle h, long videoId, long views, FetchStatus status,
                           String error, Instant fetchedAt, String title, String channel) {
        return h.createUpdate("""
                UPDATE videos
                   SET last_views = CASE WHEN :status = 'OK' THEN :views ELSE last_views END,
                       last_fetched_at = :ts,
                       last_status = :status,
                       last_error  = :err,
                       title   = COALESCE(:title,   title),
                       channel = COALESCE(:channel, channel)
                 WHERE id = :id
                """)
                .bind("id", videoId)
                .bind("views", views)
                .bind("status", status.name())
                .bind("err", error)
                .bind("ts", fetchedAt)
                .bind("title", title)
                .bind("channel", channel)
                .execute();
    }

    public TotalsRow totals(Handle h) {
        return h.createQuery("""
                SELECT COUNT(*)            AS total_videos,
                       COALESCE(SUM(last_views), 0) AS total_views,
                       SUM(CASE WHEN last_status = 'OK'             THEN 1 ELSE 0 END) AS ok_count,
                       SUM(CASE WHEN last_status = 'PENDING'        THEN 1 ELSE 0 END) AS pending_count,
                       SUM(CASE WHEN last_status NOT IN ('OK','PENDING') THEN 1 ELSE 0 END) AS error_count
                  FROM videos
                """)
                .map((rs, ctx) -> new TotalsRow(
                        rs.getLong("total_videos"),
                        rs.getLong("total_views"),
                        rs.getLong("ok_count"),
                        rs.getLong("pending_count"),
                        rs.getLong("error_count")
                ))
                .one();
    }

    public boolean delete(Handle h, long id) {
        return h.createUpdate("DELETE FROM videos WHERE id = :id")
                .bind("id", id)
                .execute() == 1;
    }

    public record TotalsRow(long totalVideos, long totalViews,
                            long okCount, long pendingCount, long errorCount) {}
}
