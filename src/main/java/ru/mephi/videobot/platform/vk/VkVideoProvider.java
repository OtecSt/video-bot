package ru.mephi.videobot.platform.vk;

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
 * VK API: video.get
 * https://dev.vk.com/method/video.get
 * Используется service-token приложения (не user). Версия API — стабильная 5.199.
 */
public class VkVideoProvider implements VideoStatsProvider {

    private static final Logger log = LoggerFactory.getLogger(VkVideoProvider.class);
    private static final String ENDPOINT = "https://api.vk.com/method/video.get";
    private static final String API_VERSION = "5.199";

    private final String accessToken;
    private final HttpClient http;
    private final ObjectMapper mapper;

    public VkVideoProvider(String accessToken) {
        this(accessToken, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), new ObjectMapper());
    }

    public VkVideoProvider(String accessToken, HttpClient http, ObjectMapper mapper) {
        this.accessToken = accessToken;
        this.http = http;
        this.mapper = mapper;
    }

    @Override public Platform platform() { return Platform.VK_VIDEO; }

    @Override public boolean isConfigured() { return accessToken != null && !accessToken.isBlank(); }

    @Override
    public FetchResult fetch(String externalId) {
        // externalId хранится как "ownerId_videoId" (например "-12345_67890")
        if (!isConfigured()) {
            return FetchResult.authError("VK_ACCESS_TOKEN is not configured");
        }
        try {
            String uri = ENDPOINT
                    + "?videos=" + URLEncoder.encode(externalId, StandardCharsets.UTF_8)
                    + "&access_token=" + URLEncoder.encode(accessToken, StandardCharsets.UTF_8)
                    + "&v=" + API_VERSION;

            HttpRequest req = HttpRequest.newBuilder(URI.create(uri))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            int code = resp.statusCode();
            if (code != 200) {
                if (code >= 500) return FetchResult.platformError("VK " + code);
                return FetchResult.platformError("VK unexpected " + code);
            }

            JsonNode root = mapper.readTree(resp.body());
            if (root.has("error")) {
                JsonNode err = root.get("error");
                int errorCode = err.path("error_code").asInt(-1);
                String msg = err.path("error_msg").asText("vk error");
                // Коды ошибок VK: https://dev.vk.com/reference/errors
                return switch (errorCode) {
                    case 5             -> FetchResult.authError("VK auth: " + msg);
                    case 6, 9, 29      -> FetchResult.rateLimited("VK rate-limit: " + msg);
                    case 100, 113, 125 -> FetchResult.notFound("VK not found: " + msg);
                    default            -> FetchResult.platformError("VK error " + errorCode + ": " + msg);
                };
            }

            JsonNode items = root.path("response").path("items");
            if (!items.isArray() || items.isEmpty()) {
                return FetchResult.notFound("video not found or hidden");
            }
            JsonNode first = items.get(0);
            long views = first.path("views").asLong(0);
            String title = first.path("title").asText(null);
            String channel = nullIfBlank(first.path("platform").asText(null));
            // VK не возвращает имя канала просто; используем поле "platform" если есть; иначе null
            return FetchResult.ok(views, title, channel);
        } catch (java.net.http.HttpTimeoutException e) {
            return FetchResult.platformError("VK timeout");
        } catch (java.net.ConnectException | java.net.UnknownHostException e) {
            return FetchResult.platformError("VK unreachable: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return FetchResult.platformError("interrupted");
        } catch (Exception e) {
            log.warn("VK fetch failed for id={}", externalId, e);
            return FetchResult.platformError("VK error: " + e.getClass().getSimpleName());
        }
    }

    private static String nullIfBlank(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
