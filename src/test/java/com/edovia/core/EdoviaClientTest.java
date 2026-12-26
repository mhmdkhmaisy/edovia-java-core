package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EdoviaClientTest {

    private FakeEdovia api;

    @BeforeEach
    void start() throws IOException {
        api = new FakeEdovia();
    }

    @AfterEach
    void stop() {
        api.close();
    }

    @Test
    void heartbeatSendsThePlayerCountWithTheKey() {
        api.reply(200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}");
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();

        ServerStatus status = edovia.heartbeat(Heartbeat.of(42).withMaxPlayers(500).withVersion("1.0"));

        FakeEdovia.Recorded request = api.requests.get(0);
        assertEquals("POST", request.method());
        assertEquals("/api/v1/server/heartbeat", request.path());
        assertEquals("Bearer " + FakeEdovia.KEY, request.header("Authorization"));
        assertEquals("application/json", request.header("Content-Type"));
        assertTrue(request.header("User-Agent").startsWith("edovia-java-core/"));
        assertEquals("{\"online_players\":42,\"max_players\":500,\"version\":\"1.0\"}", request.body());

        assertTrue(status.online());
        assertEquals(42, status.onlinePlayers());
        assertEquals(500, status.maxPlayers());
        assertEquals(Instant.parse("2026-12-14T17:00:11Z"), status.lastHeartbeatAt());
    }

    @Test
    void heartbeatWithOnlyACountSendsOnlyTheCount() {
        api.reply(200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}");
        api.client().serverKey(FakeEdovia.KEY).build().heartbeat(7);

        assertEquals("{\"online_players\":7}", api.requests.get(0).body());
    }

    @Test
    void serverReturnsTheKeysServer() {
        api.reply(200, FakeEdovia.SERVER_JSON);
        Server server = api.client().serverKey(FakeEdovia.KEY).build().server();

        assertEquals("GET", api.requests.get(0).method());
        assertEquals("/api/v1/server", api.requests.get(0).path());
        assertEquals("01m9tn7kdztthj0zpnt5z3af5g", server.id());
        assertEquals("Shadow Realm", server.name());
        assertEquals("shadow-realm", server.slug());
        assertNull(server.description());
        assertEquals("https://shadow-realm.edovia.com", server.websiteUrl());
        assertEquals(42, server.status().onlinePlayers());
    }

    @Test
    void publicServerNeedsNoKey() {
        api.reply(200, FakeEdovia.SERVER_JSON);
        Server server = api.client().build().publicServer("01M9TN7KDZTTHJ0ZPNT5Z3AF5G");

        FakeEdovia.Recorded request = api.requests.get(0);
        assertEquals("/api/v1/servers/01m9tn7kdztthj0zpnt5z3af5g", request.path());
        assertNull(request.header("Authorization"));
        assertEquals("Shadow Realm", server.name());
    }

    @Test
    void publicServerRejectsAnIdThatIsntAUlid() {
        EdoviaClient edovia = api.client().build();
        assertThrows(IllegalArgumentException.class, () -> edovia.publicServer("../server"));
        assertThrows(IllegalArgumentException.class, () -> edovia.publicServer(null));
        assertTrue(api.requests.isEmpty());
    }

    @Test
    void notFoundIsAnApiException() {
        api.reply(404, "{\"error\":{\"code\":\"not_found\",\"message\":\"Not found.\"}}");
        EdoviaApiException e = assertThrows(EdoviaApiException.class,
                () -> api.client().build().publicServer("01m9tn7kdztthj0zpnt5z3af5g"));

        assertEquals(404, e.statusCode());
        assertEquals(EdoviaApiException.NOT_FOUND, e.errorCode());
    }

    @Test
    void aRejectedKeyIsAnAuthExceptionThatDoesntLeakTheKey() {
        api.reply(401, "{\"error\":{\"code\":\"unauthenticated\",\"message\":\"Invalid API key.\"}}");
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();

        EdoviaAuthException e = assertThrows(EdoviaAuthException.class, () -> edovia.heartbeat(1));
        assertEquals(401, e.statusCode());
        assertEquals(EdoviaApiException.UNAUTHENTICATED, e.errorCode());
        assertFalse(e.getMessage().contains(FakeEdovia.KEY));
        assertFalse(edovia.toString().contains(FakeEdovia.KEY));
        assertEquals(1, api.requests.size(), "auth errors are not retried");
    }

    @Test
    void validationErrorsCarryDetails() {
        api.reply(422, "{\"error\":{\"code\":\"validation_failed\",\"message\":\"The given data was invalid.\","
                + "\"details\":{\"online_players\":[\"Too many.\"]}}}");

        EdoviaApiException e = assertThrows(EdoviaApiException.class,
                () -> api.client().serverKey(FakeEdovia.KEY).build().heartbeat(1));
        assertEquals(FakeEdovia.map("online_players", Arrays.asList("Too many.")), e.details());
    }

    @Test
    void serverErrorsAreRetried() {
        api.reply(503, "Service Unavailable")
                .reply(502, "")
                .reply(200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}");

        ServerStatus status = api.client().serverKey(FakeEdovia.KEY).build().heartbeat(42);

        assertEquals(42, status.onlinePlayers());
        assertEquals(3, api.requests.size());
    }

    @Test
    void retriesStopAfterTheLimit() {
        api.always(500, "{\"error\":{\"code\":\"server_error\",\"message\":\"Boom.\"}}");

        EdoviaApiException e = assertThrows(EdoviaApiException.class,
                () -> api.client().serverKey(FakeEdovia.KEY).maxRetries(1).build().heartbeat(1));
        assertEquals(500, e.statusCode());
        assertEquals(2, api.requests.size());
    }

    @Test
    void shortRateLimitsAreWaitedOut() {
        api.reply(429, "{\"error\":{\"code\":\"rate_limited\",\"message\":\"Too many requests.\"}}", FakeEdovia.map("Retry-After", "0"))
                .reply(200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}");

        api.client().serverKey(FakeEdovia.KEY).build().heartbeat(1);
        assertEquals(2, api.requests.size());
    }

    @Test
    void longRateLimitsAreThrownWithRetryAfter() {
        api.reply(429, "{\"error\":{\"code\":\"rate_limited\",\"message\":\"Too many requests.\"}}", FakeEdovia.map("Retry-After", "45"));

        EdoviaRateLimitException e = assertThrows(EdoviaRateLimitException.class,
                () -> api.client().serverKey(FakeEdovia.KEY).build().heartbeat(1));
        assertEquals(Duration.ofSeconds(45), e.retryAfter());
        assertEquals(1, api.requests.size());
    }

    @Test
    void networkErrorsBecomeEdoviaExceptions() {
        String url = api.url();
        api.close();
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY)
                .retryBackoff(Duration.ofMillis(5)).build();

        EdoviaException e = assertThrows(EdoviaException.class, () -> edovia.heartbeat(1));
        assertTrue(e.getMessage().startsWith("Couldn't reach Edovia"));
        assertFalse(e.getMessage().contains(FakeEdovia.KEY));
    }

    @Test
    void asyncCallsCompleteWithTheSameExceptions() {
        api.reply(403, "{\"error\":{\"code\":\"forbidden\",\"message\":\"This key can't do that.\"}}");

        CompletionException e = assertThrows(CompletionException.class,
                () -> api.client().serverKey(FakeEdovia.KEY).build().serverAsync().join());
        assertInstanceOf(EdoviaAuthException.class, e.getCause());
    }

    @Test
    void keyedCallsNeedAKey() {
        EdoviaClient edovia = api.client().build();
        assertFalse(edovia.hasServerKey());
        assertThrows(IllegalStateException.class, () -> edovia.heartbeat(1));
        assertThrows(IllegalStateException.class, edovia::server);
        assertThrows(IllegalStateException.class, () -> edovia.startHeartbeats(() -> 1));
    }

    @Test
    void badKeysAreRejectedWithoutEchoingThem() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> EdoviaClient.create("sk_live_secret"));
        assertFalse(e.getMessage().contains("sk_live_secret"));
        assertThrows(IllegalArgumentException.class, () -> EdoviaClient.create(""));
        assertThrows(IllegalArgumentException.class, () -> EdoviaClient.create(null));
    }

    @Test
    void baseUrlMayAlreadyEndInTheApiPath() {
        api.reply(200, FakeEdovia.SERVER_JSON);
        EdoviaClient.builder().baseUrl(api.url() + "/api/v1/").build().publicServer("01m9tn7kdztthj0zpnt5z3af5g");

        assertEquals("/api/v1/servers/01m9tn7kdztthj0zpnt5z3af5g", api.requests.get(0).path());
    }

    @Test
    void heartbeatValuesAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> Heartbeat.of(-1));
        assertThrows(IllegalArgumentException.class, () -> Heartbeat.of(1).withMaxPlayers(Heartbeat.MAX_PLAYERS_LIMIT + 1));
        assertThrows(IllegalArgumentException.class, () -> Heartbeat.of(1).withVersion(FakeEdovia.repeat("x", 51)));
        assertEquals(Heartbeat.of(3).withMaintenance(true), Heartbeat.of(3).withMaintenance(true));
    }

    @Test
    void heartbeatTasksSendInTheBackgroundAndStop() throws Exception {
        api.always(200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}");
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        CountDownLatch sent = new CountDownLatch(1);

        HeartbeatTask task = edovia.heartbeats()
                .onlinePlayers(() -> 12)
                .onSuccess(status -> sent.countDown())
                .start();

        assertTrue(sent.await(5, TimeUnit.SECONDS));
        assertEquals("{\"online_players\":12}", api.requests.get(0).body());
        assertTrue(task.lastStatus().isPresent());
        assertEquals(0, task.consecutiveFailures());

        edovia.close();
        assertFalse(task.isRunning());
    }

    @Test
    void heartbeatTaskFailuresGoToTheErrorHandler() throws Exception {
        api.always(401, "{\"error\":{\"code\":\"unauthenticated\",\"message\":\"Invalid API key.\"}}");
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch failed = new CountDownLatch(1);

        HeartbeatTask task = edovia.heartbeats()
                .onlinePlayers(() -> 1)
                .onError(e -> {
                    error.set(e);
                    failed.countDown();
                })
                .start();

        assertTrue(failed.await(5, TimeUnit.SECONDS));
        assertInstanceOf(EdoviaAuthException.class, error.get());
        assertEquals(1, task.consecutiveFailures());
        assertTrue(task.isRunning(), "a failure doesn't stop the task");
        task.stop();
        assertFalse(task.isRunning());
    }

    @Test
    void heartbeatIntervalsHaveAMinimum() {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        assertThrows(IllegalArgumentException.class, () -> edovia.heartbeats().every(Duration.ofSeconds(1)));
        assertThrows(IllegalStateException.class, () -> edovia.heartbeats().start());
    }

    @Test
    void versionIsFilledInAtBuildTime() {
        assertFalse(EdoviaClient.version().contains("${"));
    }
}
