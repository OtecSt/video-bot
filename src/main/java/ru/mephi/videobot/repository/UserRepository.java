package ru.mephi.videobot.repository;

import org.jdbi.v3.core.Handle;
import ru.mephi.videobot.domain.User;

import java.util.Optional;

public class UserRepository {

    public Optional<User> findByChatId(Handle h, long chatId) {
        return h.createQuery("SELECT * FROM users WHERE chat_id = :chat_id")
                .bind("chat_id", chatId)
                .map(RowMappers.user())
                .findOne();
    }

    public long upsertByChatId(Handle h, long chatId, String username) {
        return h.createUpdate("""
                INSERT INTO users(chat_id, username)
                VALUES (:chat_id, :username)
                ON CONFLICT (chat_id) DO UPDATE
                  SET username = COALESCE(EXCLUDED.username, users.username)
                RETURNING id
                """)
                .bind("chat_id", chatId)
                .bind("username", username)
                .executeAndReturnGeneratedKeys("id")
                .mapTo(Long.class)
                .one();
    }
}
