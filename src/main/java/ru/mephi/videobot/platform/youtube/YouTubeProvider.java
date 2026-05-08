package ru.mephi.videobot.platform.youtube;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.platform.FetchResult;
import ru.mephi.videobot.platform.VideoStatsProvider;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * YouTube Data API v3 — videos.list?part=statistics,snippet&id=...&key=...
 * Документация: https://developers.google.com/youtube/v3/docs/videos/list
 */
public class YouTubeProvider implements VideoStatsProvider {

    private static final Logger log = LoggerFactory.getLogger(YouTubeProvider.class);
    private static final String ENDPOINT = "https://www.googleapis.com/youtube/v3/videos";

    private final String apiKey;
    private final HttpClient http;
    private final ObjectMapper mapper;

    public YouTubeProvider(String apiKey) {
        this(apiKey, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), new ObjectMapper());
    }

    public YouTubeProvider(String apiKey, HttpClient http, ObjectMapper mapper) {
        this.apiKey = apiKey;
        this.http = http;
        this.mapper = mapper;
    }

    @Override public Platform platform() { return Platform.YOUTUBE; }

    @Override public boolean isConfigured() { return apiKey != null && !apiKey.isBlank(); }

    @Override
    public FetchResult fetch(String videoId) {
        if (!isConfigured()) {
            return FetchResult.authError("YOUTUBE_API_KEY is not configured");
        }
        try {
            String uri = ENDPOINT + "?part=statistics,snippet"
                    + "&id=" + URLEncoder.encode(videoId, StandardCharsets.UTF_8)
                    + "&key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);

            HttpRequest req = HttpRequest.newBuilder(URI.create(uri))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            int code = resp.statusCode();

            if (code == 403) {
                JsonNode err = mapper.readTree(resp.body()).path("error");
                String reason = err.path("errors").path(0).path("reason").asText("");
                if (reason.equals("quotaExceeded") || reason.equals("rateLimitExceeded")
                        || reason.equals("userRateLimitExceeded")) {
                    return FetchResult.rateLimited("YouTube quota: " + reason);
                }
                return FetchResult.authError("YouTube 403: " + err.path("message").asText("forbidden"));
            }
            if (code == 400) {
                return FetchResult.platformError("YouTube 400: " + truncate(resp.body(), 200));
            }
            if (code >= 500) {
                return FetchResult.platformError("YouTube " + code);
            }
            if (code != 200) {
                return FetchResult.platformError("YouTube unexpected " + code);
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode items = root.path("items");
            if (!items.isArray() || items.isEmpty()) {
                return FetchResult.notFound("video not found or private");
            }
            JsonNode first = items.get(0);
            long views = first.path("statistics").path("viewCount").asLong(0);
            String title = first.path("snippet").path("title").asText(null);
            String channel = first.path("snippet").path("channelTitle").asText(null);
            return FetchResult.ok(views, title, channel);
        } catch (java.net.http.HttpTimeoutException e) {
            return FetchResult.platformError("YouTube timeout");
        } catch (java.net.ConnectException | java.net.UnknownHostException e) {
            return FetchResult.platformError("YouTube unreachable: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return FetchResult.platformError("interrupted");
        } catch (Exception e) {
            log.warn("YouTube fetch failed for id={}", videoId, e);
            return FetchResult.platformError("YouTube error: " + e.getClass().getSimpleName());
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
