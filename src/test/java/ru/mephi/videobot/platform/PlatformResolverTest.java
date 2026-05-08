package ru.mephi.videobot.platform;

import org.junit.jupiter.api.Test;
import ru.mephi.videobot.domain.Platform;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PlatformResolverTest {

    private final PlatformResolver r = new PlatformResolver();

    @Test
    void recognises_youtube_watch_url() {
        Optional<PlatformResolver.Resolved> out = r.resolve("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertTrue(out.isPresent());
        assertEquals(Platform.YOUTUBE, out.get().platform());
        assertEquals("dQw4w9WgXcQ", out.get().externalId());
    }

    @Test
    void recognises_youtube_short_url() {
        var out = r.resolve("https://youtu.be/dQw4w9WgXcQ");
        assertTrue(out.isPresent());
        assertEquals("dQw4w9WgXcQ", out.get().externalId());
    }

    @Test
    void recognises_youtube_shorts() {
        var out = r.resolve("https://www.youtube.com/shorts/abc12345_-Z");
        assertTrue(out.isPresent());
        assertEquals(Platform.YOUTUBE, out.get().platform());
        assertEquals("abc12345_-Z", out.get().externalId());
    }

    @Test
    void recognises_youtube_with_query_params() {
        var out = r.resolve("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s&list=ABC");
        assertTrue(out.isPresent());
        assertEquals("dQw4w9WgXcQ", out.get().externalId());
    }

    @Test
    void recognises_vk_video_with_negative_owner() {
        var out = r.resolve("https://vk.com/video-12345_67890");
        assertTrue(out.isPresent());
        assertEquals(Platform.VK_VIDEO, out.get().platform());
        assertEquals("-12345_67890", out.get().externalId());
    }

    @Test
    void recognises_vk_video_user_owner() {
        var out = r.resolve("https://vk.com/video123_456");
        assertTrue(out.isPresent());
        assertEquals(Platform.VK_VIDEO, out.get().platform());
        assertEquals("123_456", out.get().externalId());
    }

    @Test
    void recognises_vkvideo_ru_domain() {
        var out = r.resolve("https://vkvideo.ru/video-1_2");
        assertTrue(out.isPresent());
        assertEquals(Platform.VK_VIDEO, out.get().platform());
    }

    @Test
    void rejects_unknown_url() {
        assertTrue(r.resolve("https://rutube.ru/video/abcdef").isEmpty());
        assertTrue(r.resolve("not a url at all").isEmpty());
        assertTrue(r.resolve("").isEmpty());
        assertTrue(r.resolve(null).isEmpty());
    }

    @Test
    void normalizes_missing_scheme() {
        var out = r.resolve("youtube.com/watch?v=dQw4w9WgXcQ");
        assertTrue(out.isPresent());
        assertTrue(out.get().normalizedUrl().startsWith("https://"));
    }
}
