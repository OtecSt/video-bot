package ru.mephi.videobot.platform;

import ru.mephi.videobot.domain.Platform;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Распознаёт платформу и извлекает идентификатор видео из произвольной ссылки.
 * Не делает сетевых запросов.
 */
public class PlatformResolver {

    // YouTube: 11-символьный videoId, [A-Za-z0-9_-]
    private static final Pattern YT_WATCH = Pattern.compile(
            "(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|v/)|youtu\\.be/)([A-Za-z0-9_-]{11})");

    // VK Video: video<ownerId>_<videoId>, ownerId может быть отрицательным (паблик)
    private static final Pattern VK_VIDEO = Pattern.compile(
            "(?:vk\\.com|vkvideo\\.ru|m\\.vk\\.com)/video(-?\\d+_\\d+)");

    public Optional<Resolved> resolve(String rawUrl) {
        if (rawUrl == null) return Optional.empty();
        String url = rawUrl.trim();
        if (url.isEmpty()) return Optional.empty();

        Matcher yt = YT_WATCH.matcher(url);
        if (yt.find()) {
            return Optional.of(new Resolved(Platform.YOUTUBE, yt.group(1), normalize(url)));
        }
        Matcher vk = VK_VIDEO.matcher(url);
        if (vk.find()) {
            return Optional.of(new Resolved(Platform.VK_VIDEO, vk.group(1), normalize(url)));
        }
        return Optional.empty();
    }

    private static String normalize(String url) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return "https://" + url;
        }
        return url;
    }

    public record Resolved(Platform platform, String externalId, String normalizedUrl) {}
}
