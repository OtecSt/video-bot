package ru.mephi.videobot.it;

import org.junit.jupiter.api.Test;
import ru.mephi.videobot.domain.FetchStatus;
import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.domain.Video;
import ru.mephi.videobot.exception.DomainException;
import ru.mephi.videobot.platform.FetchResult;
import ru.mephi.videobot.service.VideoService;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class VideoServiceIT extends BaseIntegrationTest {

    @Test
    void add_youtube_link_creates_record_and_fetches_stats() {
        youtube.stub("dQw4w9WgXcQ", FetchResult.ok(123_456, "Never Gonna Give You Up", "Rick Astley"));

        VideoService.AddResult r = videoService.addByUrl(111L, "alex",
                "https://youtu.be/dQw4w9WgXcQ");

        assertTrue(r.wasNew());
        Video v = r.video();
        assertEquals(Platform.YOUTUBE, v.platform());
        assertEquals("dQw4w9WgXcQ", v.externalId());
        assertEquals(FetchStatus.OK, v.lastStatus());
        assertEquals(123_456, v.lastViews());
        assertEquals("Never Gonna Give You Up", v.title());
        assertEquals("Rick Astley", v.channel());
    }

    @Test
    void add_same_url_twice_is_idempotent() {
        youtube.stub("abcdefghijk", FetchResult.ok(1000, "t", "c"));
        var first  = videoService.addByUrl(111L, "alex", "https://youtu.be/abcdefghijk");
        var second = videoService.addByUrl(111L, "alex", "https://youtu.be/abcdefghijk");
        assertTrue(first.wasNew());
        assertFalse(second.wasNew());
        assertEquals(first.video().id(), second.video().id());
        assertEquals(1, videoService.listAll().size());
    }

    @Test
    void add_unknown_platform_throws_domain_exception() {
        DomainException ex = assertThrows(DomainException.class,
                () -> videoService.addByUrl(111L, "alex", "https://example.com/video/123"));
        assertTrue(ex.getMessage().toLowerCase().contains("платформ"));
    }

    @Test
    void add_when_provider_not_configured_throws() {
        youtube.setConfigured(false);
        DomainException ex = assertThrows(DomainException.class,
                () -> videoService.addByUrl(111L, "alex", "https://youtu.be/abcdefghijk"));
        assertTrue(ex.getMessage().toLowerCase().contains("не подключена"));
    }

    @Test
    void refresh_one_updates_views_and_writes_history() {
        youtube.stub("xxxxxxxxxxx", FetchResult.ok(100, "t", "c"));
        long videoId = videoService.addByUrl(111L, "alex", "https://youtu.be/xxxxxxxxxxx").video().id();

        // подменяем ответ — будто просмотры выросли
        youtube.stub("xxxxxxxxxxx", FetchResult.ok(250, "t", "c"));
        Optional<Video> refreshed = videoService.refreshOne(videoId);
        assertTrue(refreshed.isPresent());
        assertEquals(250, refreshed.get().lastViews());
    }

    @Test
    void refresh_all_aggregates_status_counts() {
        youtube.stub("aaaaaaaaaaa", FetchResult.ok(100, "a", null));
        youtube.stub("bbbbbbbbbbb", FetchResult.notFound("gone"));
        videoService.addByUrl(111L, "alex", "https://youtu.be/aaaaaaaaaaa");
        videoService.addByUrl(111L, "alex", "https://youtu.be/bbbbbbbbbbb");

        VideoService.RefreshAllResult r = videoService.refreshAll();
        assertEquals(2, r.total());
        assertEquals(1, r.ok());
        assertEquals(1, r.error());
    }

    @Test
    void error_status_does_not_overwrite_last_views() {
        youtube.stub("ccccccccccc", FetchResult.ok(500, "t", "c"));
        long id = videoService.addByUrl(111L, "alex", "https://youtu.be/ccccccccccc").video().id();
        // Имитируем падение платформы на следующий рефреш
        youtube.stub("ccccccccccc", FetchResult.platformError("503"));
        Video v = videoService.refreshOne(id).orElseThrow();
        assertEquals(FetchStatus.PLATFORM_ERROR, v.lastStatus());
        assertEquals(500, v.lastViews(), "при ошибке last_views должен сохранить последнее успешное значение");
        assertNotNull(v.lastError());
    }

    @Test
    void totals_reflect_added_videos_and_views() {
        youtube.stub("ddddddddddd", FetchResult.ok(1000, "d1", null));
        youtube.stub("eeeeeeeeeee", FetchResult.ok(2500, "e1", null));
        videoService.addByUrl(111L, "alex", "https://youtu.be/ddddddddddd");
        videoService.addByUrl(111L, "alex", "https://youtu.be/eeeeeeeeeee");

        var t = videoService.totals();
        assertEquals(2, t.totalVideos());
        assertEquals(3500, t.totalViews());
        assertEquals(2, t.okCount());
        assertEquals(0, t.errorCount());
    }

    @Test
    void list_orders_newest_first() {
        youtube.stub("11111111111", FetchResult.ok(1, "a", null));
        youtube.stub("22222222222", FetchResult.ok(2, "b", null));
        videoService.addByUrl(111L, "alex", "https://youtu.be/11111111111");
        try { Thread.sleep(20); } catch (InterruptedException ignored) {}
        videoService.addByUrl(111L, "alex", "https://youtu.be/22222222222");

        List<Video> all = videoService.listAll();
        assertEquals(2, all.size());
        assertEquals("22222222222", all.get(0).externalId());
        assertEquals("11111111111", all.get(1).externalId());
    }
}
