package ru.mephi.videobot.it;

import ru.mephi.videobot.domain.Platform;
import ru.mephi.videobot.platform.FetchResult;
import ru.mephi.videobot.platform.VideoStatsProvider;

import java.util.HashMap;
import java.util.Map;

/** Тестовый провайдер с детерминированными ответами по externalId. */
public class FakeProvider implements VideoStatsProvider {

    private final Platform platform;
    private final Map<String, FetchResult> responses = new HashMap<>();
    private boolean configured = true;

    public FakeProvider(Platform platform) { this.platform = platform; }

    public FakeProvider stub(String externalId, FetchResult result) {
        responses.put(externalId, result);
        return this;
    }

    public FakeProvider setConfigured(boolean v) {
        this.configured = v;
        return this;
    }

    @Override public Platform platform() { return platform; }
    @Override public boolean isConfigured() { return configured; }

    @Override
    public FetchResult fetch(String externalId) {
        return responses.getOrDefault(externalId, FetchResult.notFound("no stub for " + externalId));
    }
}
