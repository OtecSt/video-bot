package ru.mephi.videobot.bot;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Простой whitelist по chat_id. Для 1–2 авторизованных пользователей этого достаточно
 * согласно условию кейса.
 *
 *   ALLOWED_CHAT_IDS=12345,67890
 *
 * Если переменная пуста — бот доступен всем (режим "open"), что удобно для отладки,
 * но в продакшене должен быть задан явный список.
 */
public class BotAccessControl {

    private final Set<Long> allowed;

    public BotAccessControl(String csv) {
        this.allowed = parse(csv);
    }

    public boolean isAllowed(long chatId) {
        return allowed.isEmpty() || allowed.contains(chatId);
    }

    public boolean isOpen() { return allowed.isEmpty(); }

    public Set<Long> allowed() { return Collections.unmodifiableSet(allowed); }

    private static Set<Long> parse(String csv) {
        if (csv == null || csv.isBlank()) return Set.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .collect(Collectors.toUnmodifiableSet());
    }
}
