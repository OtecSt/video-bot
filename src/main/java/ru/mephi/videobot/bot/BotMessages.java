package ru.mephi.videobot.bot;

import ru.mephi.videobot.domain.FetchStatus;
import ru.mephi.videobot.domain.Video;
import ru.mephi.videobot.repository.VideoRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Форматирование сообщений бота. Тексты в одном месте — легко править.
 * Все тексты используют HTML-форматирование Telegram (parseMode = HTML).
 */
public final class BotMessages {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneOffset.UTC);

    private BotMessages() {}

    public static String help() {
        return """
                <b>Видео-агрегатор статистики</b>
                Команды:
                /add &lt;ссылка&gt; — добавить видео в библиотеку
                /list — показать все добавленные видео и их просмотры
                /help — это сообщение

                Поддерживаемые платформы: YouTube, VK Video.
                """;
    }

    public static String accessDenied() {
        return "Доступ закрыт. Этот бот обслуживает ограниченный список владельцев.";
    }

    public static String addUsage() {
        return "Использование: <code>/add &lt;ссылка&gt;</code>\n"
             + "Например: <code>/add https://youtu.be/dQw4w9WgXcQ</code>";
    }

    public static String addError(String reason) {
        return "Не удалось добавить видео: " + reason;
    }

    public static String added(Video v, boolean wasNew) {
        StringBuilder sb = new StringBuilder();
        sb.append(wasNew ? "✓ Видео добавлено\n\n" : "ℹ️ Видео уже было в библиотеке\n\n");
        sb.append(formatVideoLine(v));
        return sb.toString();
    }

    public static String list(List<Video> videos, VideoRepository.TotalsRow totals) {
        if (videos.isEmpty()) {
            return "В библиотеке пока нет видео. Добавьте первое: <code>/add &lt;ссылка&gt;</code>";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<b>Библиотека видео</b>\n\n");
        int i = 1;
        for (Video v : videos) {
            sb.append(i++).append(". ").append(formatVideoLine(v)).append("\n\n");
        }
        sb.append("<b>Всего:</b> ").append(totals.totalVideos()).append(" видео, ")
          .append("<b>суммарно просмотров:</b> ").append(formatNumber(totals.totalViews()));
        if (totals.errorCount() > 0) {
            sb.append("\n⚠️ С ошибкой: ").append(totals.errorCount());
        }
        return sb.toString();
    }

    public static String videoCard(Video v) {
        return formatVideoLine(v);
    }

    public static String refreshAllSummary(VideoService_RefreshAllResult result) {
        return "Обновление завершено: всего " + result.total()
                + ", успешно " + result.ok()
                + ", с ошибкой " + result.error();
    }

    /** Один элемент списка / карточка. */
    private static String formatVideoLine(Video v) {
        StringBuilder sb = new StringBuilder();
        String title = v.title() == null || v.title().isBlank() ? "(без названия)" : v.title();
        sb.append("<b>").append(escape(title)).append("</b>\n");
        if (v.channel() != null && !v.channel().isBlank()) {
            sb.append("📺 ").append(escape(v.channel())).append("\n");
        }
        sb.append("🔗 <a href=\"").append(escape(v.url())).append("\">").append(v.platform().displayName()).append("</a>\n");
        sb.append("👁 ").append(statusIcon(v.lastStatus())).append(" ");
        if (v.lastStatus() == FetchStatus.OK) {
            sb.append(formatNumber(v.lastViews())).append(" просмотров");
        } else if (v.lastStatus() == FetchStatus.PENDING) {
            sb.append("ожидает первого обновления");
        } else {
            sb.append(humanStatus(v.lastStatus()));
            if (v.lastViews() > 0) {
                sb.append(" (последние данные: ").append(formatNumber(v.lastViews())).append(")");
            }
        }
        if (v.lastFetchedAt() != null) {
            sb.append(" · обновлено ").append(humanizeAgo(v.lastFetchedAt()));
        }
        return sb.toString();
    }

    private static String statusIcon(FetchStatus s) {
        return switch (s) {
            case OK             -> "✅";
            case PENDING        -> "⏳";
            case NOT_FOUND      -> "❌";
            case RATE_LIMITED   -> "⏱️";
            case PLATFORM_ERROR -> "⚠️";
            case AUTH_ERROR     -> "🔑";
        };
    }

    private static String humanStatus(FetchStatus s) {
        return switch (s) {
            case OK             -> "ok";
            case PENDING        -> "ожидает";
            case NOT_FOUND      -> "видео недоступно";
            case RATE_LIMITED   -> "лимит запросов";
            case PLATFORM_ERROR -> "платформа недоступна";
            case AUTH_ERROR     -> "ошибка авторизации API";
        };
    }

    public static String formatNumber(long n) {
        // 12 345 678 — пробелы как разделители тысяч
        StringBuilder s = new StringBuilder(Long.toString(n));
        for (int i = s.length() - 3; i > 0; i -= 3) s.insert(i, ' ');
        return s.toString();
    }

    private static String humanizeAgo(Instant ts) {
        long seconds = Duration.between(ts, Instant.now()).getSeconds();
        if (seconds < 0) seconds = 0;
        if (seconds < 60)         return seconds + " сек назад";
        if (seconds < 3600)       return (seconds / 60) + " мин назад";
        if (seconds < 86400)      return (seconds / 3600) + " ч назад";
        if (seconds < 86400 * 7)  return (seconds / 86400) + " дн назад";
        return TS.format(ts);
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Имитация record прямо в этом файле, чтобы не плодить классы. */
    public record VideoService_RefreshAllResult(int total, int ok, int error) {
        public static VideoService_RefreshAllResult of(ru.mephi.videobot.service.VideoService.RefreshAllResult r) {
            return new VideoService_RefreshAllResult(r.total(), r.ok(), r.error());
        }
    }
}
