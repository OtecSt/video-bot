package ru.mephi.videobot.it;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.postgres.PostgresPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.platform.PlatformResolver;
import ru.mephi.videobot.platform.ProviderRegistry;
import ru.mephi.videobot.repository.UserRepository;
import ru.mephi.videobot.repository.VideoRepository;
import ru.mephi.videobot.repository.VideoStatsRepository;
import ru.mephi.videobot.service.VideoService;

import javax.sql.DataSource;

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class BaseIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    protected static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("videobot")
            .withUsername("videobot")
            .withPassword("videobot");

    protected DataSource dataSource;
    protected Jdbi jdbi;

    protected UserRepository userRepo = new UserRepository();
    protected VideoRepository videoRepo = new VideoRepository();
    protected VideoStatsRepository statsRepo = new VideoStatsRepository();

    protected FakeProvider youtube;
    protected FakeProvider vk;
    protected ProviderRegistry registry;
    protected VideoService videoService;

    @BeforeAll
    void initInfrastructure() {
        if (!PG.isRunning()) PG.start();

        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(PG.getJdbcUrl());
        hc.setUsername(PG.getUsername());
        hc.setPassword(PG.getPassword());
        hc.setMaximumPoolSize(4);
        dataSource = new HikariDataSource(hc);

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();

        jdbi = Jdbi.create(dataSource).installPlugin(new PostgresPlugin());
    }

    @BeforeEach
    void cleanTables() {
        jdbi.useHandle(h -> h.execute("TRUNCATE video_stats, videos, users RESTART IDENTITY CASCADE"));
        // фрешные fake-провайдеры на каждый тест
        youtube = new FakeProvider(Platform.YOUTUBE);
        vk      = new FakeProvider(Platform.VK_VIDEO);
        registry = new ProviderRegistry().register(youtube).register(vk);
        videoService = new VideoService(jdbi, userRepo, videoRepo, statsRepo,
                new PlatformResolver(), registry);
    }
}
