package ru.mephi.videobot.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.mephi.videobot.service.VideoService;

/**
 * Минимальный HTTP-слой: healthcheck + JSON-эндпоинты для отладки и smoke-проверки
 * без захода в Telegram. Защищены простым admin-token заголовком.
 */
public class ApiServer {

    private static final Logger log = LoggerFactory.getLogger(ApiServer.class);

    private final int port;
    private final String adminToken;
    private final VideoService videos;

    public ApiServer(int port, String adminToken, VideoService videos) {
        this.port = port;
        this.adminToken = adminToken;
        this.videos = videos;
    }

    public Javalin start() {
        ObjectMapper om = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        Javalin app = Javalin.create(cfg -> {
            cfg.jsonMapper(new JavalinJackson(om, true));
            cfg.showJavalinBanner = false;
        });

        app.get("/healthz", ctx -> ctx.result("ok"));

        app.before("/admin/*", ctx -> {
            if (adminToken == null || adminToken.isBlank()) {
                ctx.status(503).json(java.util.Map.of("error", "admin endpoints disabled (ADMIN_TOKEN not set)"));
                return;
            }
            String hdr = ctx.header("X-Admin-Token");
            if (!adminToken.equals(hdr)) {
                ctx.status(401).json(java.util.Map.of("error", "invalid admin token"));
            }
        });

        app.get("/admin/videos", ctx -> ctx.json(videos.listAll()));
        app.get("/admin/totals", ctx -> ctx.json(videos.totals()));
        app.post("/admin/refresh", ctx -> ctx.json(videos.refreshAll()));
        app.post("/admin/videos/{id}/refresh", ctx -> {
            long id = Long.parseLong(ctx.pathParam("id"));
            ctx.json(videos.refreshOne(id).orElseThrow(() -> new IllegalArgumentException("video not found")));
        });

        app.exception(IllegalArgumentException.class, (ex, ctx) ->
                ctx.status(400).json(java.util.Map.of("error", ex.getMessage())));
        app.exception(Exception.class, (ex, ctx) -> {
            log.error("Unhandled exception on {} {}", ctx.method(), ctx.path(), ex);
            ctx.status(500).json(java.util.Map.of("error", "internal server error"));
        });

        app.start(port);
        log.info("HTTP server started on port {}", port);
        return app;
    }
}
