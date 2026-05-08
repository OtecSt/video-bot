package ru.mephi.videobot.repository;

import org.jdbi.v3.core.mapper.RowMapper;
import ru.mephi.videobot.domain.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

public final class RowMappers {

    private RowMappers() {}

    public static RowMapper<User> user() {
        return (rs, ctx) -> new User(
                rs.getLong("id"),
                rs.getLong("chat_id"),
                rs.getString("username"),
                rs.getTimestamp("created_at").toInstant()
        );
    }

    public static RowMapper<Video> video() {
        return (rs, ctx) -> new Video(
                rs.getLong("id"),
                Platform.valueOf(rs.getString("platform")),
                rs.getString("external_id"),
                rs.getString("url"),
                rs.getString("title"),
                rs.getString("channel"),
                rs.getLong("added_by"),
                rs.getTimestamp("added_at").toInstant(),
                rs.getLong("last_views"),
                instantOrNull(rs, "last_fetched_at"),
                FetchStatus.valueOf(rs.getString("last_status")),
                rs.getString("last_error")
        );
    }

    public static RowMapper<VideoStats> videoStats() {
        return (rs, ctx) -> new VideoStats(
                rs.getLong("id"),
                rs.getLong("video_id"),
                rs.getLong("views"),
                FetchStatus.valueOf(rs.getString("status")),
                rs.getString("error_message"),
                rs.getTimestamp("fetched_at").toInstant()
        );
    }

    private static Instant instantOrNull(ResultSet rs, String column) throws SQLException {
        var ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
