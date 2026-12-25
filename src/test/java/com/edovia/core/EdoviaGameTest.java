package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EdoviaGameTest {

    private static final String A = "01m9v3g4s9b29kw8jwxbty9yn5";
    private static final String SYNCED = "{\"data\":{\"online\":0,\"logged_in\":0,\"logged_out\":0}}";
    private static final String WAITING = DeliveryPollerTest.list(DeliveryPollerTest.delivery(A, "zezima", "vote"));

    private FakeEdovia api;
    private EdoviaGame game;

    @BeforeEach
    void start() throws IOException {
        api = new FakeEdovia();
        api.on("/server/heartbeat", 200, "{\"data\":" + FakeEdovia.STATUS_JSON + "}")
                .on("/players/online", 200, SYNCED)
                .on("/players/login", 200, "{\"data\":{\"name\":\"Zezima\",\"online\":true}}")
                .on("/players/logout", 200, "{\"data\":{\"name\":\"Zezima\",\"online\":false}}")
                .on("/deliveries/claim", 200, WAITING)
                .on("/deliveries/start", 200, WAITING)
                .on("/deliveries/results", 200, "{\"data\":{\"recorded\":1}}");
    }

    @AfterEach
    void stop() {
        if (game != null) {
            game.close();
        }
        api.close();
    }

    private void start(RewardHandler rewards) throws InterruptedException {
        game = EdoviaGame.start(api.client().serverKey(FakeEdovia.KEY).maxRetries(0), rewards);
        waitFor(() -> !bodies("/players/online").isEmpty() && !bodies("/server/heartbeat").isEmpty());
        Thread.sleep(50); // the first sync's answer arrives
    }

    private void waitFor(BooleanSupplier condition) throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > until) {
                throw new AssertionError("Timed out");
            }
            Thread.sleep(5);
        }
    }

    private List<String> bodies(String path) {
        return api.requests.stream().filter(r -> r.path().equals("/api/v1" + path))
                .map(FakeEdovia.Recorded::body).collect(Collectors.toList());
    }

    @Test
    void reportsStatusAndPlayersInOrder() throws Exception {
        start((player, reward) -> true);
        assertEquals("{\"players\":[]}", bodies("/players/online").get(0));

        for (int i = 0; i < 5; i++) {
            game.login("Zezima");
            game.logout("Zezima");
        }
        game.login("Zezima");
        waitFor(() -> bodies("/players/login").size() == 6);

        List<String> order = api.requests.stream().map(FakeEdovia.Recorded::path).filter(p -> p.contains("/players/log"))
                .collect(Collectors.toList());
        for (int i = 0; i < order.size(); i++) {
            assertEquals(i % 2 == 0 ? "/api/v1/players/login" : "/api/v1/players/logout", order.get(i));
        }
        assertEquals("{\"name\":\"Zezima\"}", bodies("/players/login").get(0));
        assertEquals(1, game.onlineCount());
    }

    @Test
    void givesRewardsToOnlinePlayersOnTheTickThread() throws Exception {
        List<String> given = new CopyOnWriteArrayList<>();
        start((player, reward) -> given.add(player + " " + reward.items().get(0).amount() + " " + Thread.currentThread().getName()));
        game.login("Zezima");

        // Nothing is claimed for the poller until the game loop runs.
        waitFor(() -> {
            game.tick();
            return !bodies("/deliveries/results").isEmpty();
        });

        assertEquals("{\"players\":[{\"name\":\"Zezima\"}]}", bodies("/deliveries/claim").get(0));
        assertEquals("Zezima 10 " + Thread.currentThread().getName(), given.get(0));
        assertTrue(bodies("/deliveries/results").get(0).contains("\"outcome\":\"delivered\""));
    }

    @Test
    void checkGivesNowAndJoinsARunningCheck() throws Exception {
        start((player, reward) -> false);
        game.login("Zezima");

        CompletableFuture<GiveResult> first = game.check("Zezima");
        assertSame(first, game.check("ZEZIMA"));
        waitFor(() -> {
            game.tick();
            return first.isDone();
        });
        assertFalse(first.get().isEmpty());
        assertEquals(0, first.get().given());
        waitFor(() -> !bodies("/deliveries/results").isEmpty());
        assertTrue(bodies("/deliveries/results").get(0).contains("\"outcome\":\"retry\""));
        assertEquals(1, bodies("/deliveries/claim").size());
    }

    @Test
    void aPlayerWhoLeftKeepsTheirRewardForLater() throws Exception {
        List<String> given = new CopyOnWriteArrayList<>();
        start((player, reward) -> given.add(player));
        game.login("Zezima");
        game.check("Zezima");
        waitFor(() -> !bodies("/deliveries/start").isEmpty());
        game.logout("Zezima");
        waitFor(() -> {
            game.tick();
            return !bodies("/deliveries/results").isEmpty();
        });
        assertTrue(given.isEmpty());
        assertTrue(bodies("/deliveries/results").get(0).contains("Logged out"));
    }

    @Test
    void closingPutsRewardsBackAndLogsEveryoneOut() throws Exception {
        List<String> given = new CopyOnWriteArrayList<>();
        start((player, reward) -> given.add(player));
        game.login("Zezima");
        game.check("Zezima");
        waitFor(() -> !bodies("/deliveries/start").isEmpty());
        game.close();
        game.close();

        waitFor(() -> !bodies("/deliveries/results").isEmpty());
        assertTrue(given.isEmpty());
        assertTrue(bodies("/deliveries/results").get(0).contains("\"outcome\":\"retry\""));
        assertEquals("{\"players\":[]}", bodies("/players/online").get(bodies("/players/online").size() - 1));
        assertEquals(2, bodies("/players/online").size());
        game.login("Woox"); // harmless after closing
    }

    @Test
    void badNamesNeverBreakTheLoginCode() throws Exception {
        start((player, reward) -> true);
        game.login(null);
        game.login("  ");
        game.logout(null);
        assertEquals(0, game.onlineCount());
    }

    @Test
    void usesTheGamesOwnExecutorWhenSet() throws Exception {
        List<String> given = new CopyOnWriteArrayList<>();
        game = EdoviaGame.start(api.client().serverKey(FakeEdovia.KEY).callbackExecutor(Runnable::run),
                (player, reward) -> given.add(player));
        game.login("Zezima");
        assertEquals(1, game.check("Zezima").get().given()); // no tick() needed
        assertEquals("Zezima", given.get(0));
    }

    @Test
    void needsAKey() {
        assertThrows(IllegalArgumentException.class, () -> EdoviaGame.start((String) null, (player, reward) -> true));
        assertThrows(IllegalStateException.class, () -> EdoviaGame.start(EdoviaClient.builder(), (player, reward) -> true));
    }

    @Test
    void sendsTheOptionalDetails() throws Exception {
        game = EdoviaGame.start(api.client().serverKey(FakeEdovia.KEY), (player, reward) -> true)
                .maxPlayers(2000).version("1.4.2").maintenance(true);
        assertThrows(IllegalArgumentException.class, () -> game.maxPlayers(-1));
        game.login("Zezima");
        assertEquals(Heartbeat.of(1).withMaxPlayers(2000).withVersion("1.4.2").withMaintenance(true), game.heartbeat());
    }
}
