package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryPollerTest {

    private static final String A = "01m9v3g4s9b29kw8jwxbty9yn5";
    private static final String B = "01m9v3g4s9b29kw8jwxbty9yn6";
    private static final String C = "01m9v3g4s9b29kw8jwxbty9yn7";

    private FakeEdovia api;

    @BeforeEach
    void start() throws IOException {
        api = new FakeEdovia();
    }

    @AfterEach
    void stop() {
        api.close();
    }

    static String delivery(String id, String player, String source) {
        return "{\"id\":\"" + id + "\",\"player\":{\"id\":null,\"name\":\"" + player + "\"},\"label\":\"Reward\","
                + "\"items\":[{\"id\":\"995\",\"amount\":10}],\"source\":\"" + source + "\",\"ref\":"
                + ("store".equals(source) ? "\"01kstoreorder0000000000000\"" : "null")
                + ",\"status\":\"claimed\",\"attempts\":1,\"claimed_until\":null,\"delivered_at\":null,\"created_at\":null}";
    }

    static String list(String... deliveries) {
        return "{\"data\":[" + String.join(",", deliveries) + "]}";
    }

    private static void waitFor(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > until) {
                throw new AssertionError("Timed out");
            }
            Thread.sleep(10);
        }
    }

    @Test
    void claimsForEveryoneOnlineGivesConfirmsAndReturns() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        api.reply(200, list(delivery(A, "Zezima", "store"), delivery(B, "Woox", "vote"), delivery(C, "Lynx", "manual")))
                .always(200, "{\"data\":" + delivery(A, "Zezima", "store") + "}");
        List<Delivery> handled = new CopyOnWriteArrayList<>();

        DeliveryPoller poller = edovia.deliveries().poller()
                .onlinePlayers(() -> List.of(OnlinePlayer.of(1, "Zezima"), OnlinePlayer.named("Woox")))
                .handler(delivery -> {
                    handled.add(delivery);
                    switch (delivery.playerName()) {
                        case "Zezima": return DeliveryOutcome.delivered();
                        case "Woox": return DeliveryOutcome.retryLater("Inventory full");
                        default: return DeliveryOutcome.failed("No such item");
                    }
                })
                .initialDelay(Duration.ZERO)
                .every(Duration.ofSeconds(60))
                .start();
        waitFor(() -> api.requests.size() >= 4);
        poller.stop();

        FakeEdovia.Recorded claim = api.requests.get(0);
        assertEquals("/api/v1/deliveries/claim", claim.path());
        assertEquals("{\"players\":[{\"id\":\"1\",\"name\":\"Zezima\"},{\"name\":\"Woox\"}]}", claim.body());
        assertNotNull(claim.header("Idempotency-Key"));
        assertEquals(3, handled.size());
        assertTrue(handled.get(0).isPurchase());
        assertEquals("01kstoreorder0000000000000", handled.get(0).ref());
        assertEquals("/api/v1/deliveries/" + A + "/confirm", api.requests.get(1).path());
        assertEquals("/api/v1/deliveries/" + B + "/fail", api.requests.get(2).path());
        assertEquals("{\"reason\":\"Inventory full\",\"retry\":true}", api.requests.get(2).body());
        assertEquals("/api/v1/deliveries/" + C + "/fail", api.requests.get(3).path());
        assertEquals("{\"reason\":\"No such item\",\"retry\":false}", api.requests.get(3).body());
        assertEquals(1, poller.deliveredCount());
        assertFalse(poller.isRunning());
    }

    @Test
    void aDeliveryWhoseConfirmFailedIsOnlyConfirmedWhenItComesBack(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("data").resolve("given.txt");
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).maxRetries(0).build();
        api.reply(200, list(delivery(A, "Zezima", "vote")))
                .reply(500, "{\"error\":{\"code\":\"server_error\",\"message\":\"Down\"}}");
        List<Delivery> handled = new CopyOnWriteArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();

        DeliveryPoller first = edovia.deliveries().poller()
                .anyPlayer()
                .handler(delivery -> {
                    handled.add(delivery);
                    return DeliveryOutcome.delivered();
                })
                .remember(GivenDeliveries.file(file))
                .onError(errors::add)
                .initialDelay(Duration.ZERO)
                .start();
        waitFor(() -> api.requests.size() >= 2 && !errors.isEmpty());
        first.stop();
        assertEquals("limit=100", api.requests.get(0).query());
        assertEquals(List.of(A), Files.readAllLines(file));

        // After a restart, the same delivery comes back: it's confirmed, not given again.
        api.reply(200, list(delivery(A, "Zezima", "vote"))).always(200, "{\"data\":" + delivery(A, "Zezima", "vote") + "}");
        DeliveryPoller second = edovia.deliveries().poller()
                .anyPlayer()
                .handler(delivery -> {
                    handled.add(delivery);
                    return DeliveryOutcome.delivered();
                })
                .remember(GivenDeliveries.file(file))
                .initialDelay(Duration.ZERO)
                .start();
        waitFor(() -> api.requests.size() >= 4);
        second.stop();

        assertEquals(1, handled.size());
        assertEquals("/api/v1/deliveries/" + A + "/confirm", api.requests.get(3).path());
        waitFor(() -> {
            try {
                return Files.readAllLines(file).isEmpty();
            } catch (IOException e) {
                return false;
            }
        });
    }

    @Test
    void aThrowingHandlerMarksTheDeliveryFailed() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        api.reply(200, list(delivery(A, "Zezima", "vote"))).always(200, "{\"data\":" + delivery(A, "Zezima", "vote") + "}");
        List<Throwable> errors = new CopyOnWriteArrayList<>();

        DeliveryPoller poller = edovia.deliveries().poller()
                .anyPlayer()
                .handler(delivery -> {
                    throw new IllegalStateException("Boom");
                })
                .onError(errors::add)
                .initialDelay(Duration.ZERO)
                .start();
        waitFor(() -> api.requests.size() >= 2);
        poller.stop();

        assertEquals("/api/v1/deliveries/" + A + "/fail", api.requests.get(1).path());
        assertTrue(api.requests.get(1).body().contains("\"retry\":false"));
        assertTrue(api.requests.get(1).body().contains("Boom"));
        assertEquals("Boom", errors.get(0).getMessage());
    }

    @Test
    void handlerAndPlayerListRunOnTheCallbackExecutor() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "game"));
        try {
            EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
            api.reply(200, list(delivery(A, "Zezima", "vote"))).always(200, "{\"data\":" + delivery(A, "Zezima", "vote") + "}");
            AtomicReference<String> playersThread = new AtomicReference<>();
            AtomicReference<String> handlerThread = new AtomicReference<>();

            DeliveryPoller poller = edovia.deliveries().poller()
                    .onlinePlayers(() -> {
                        playersThread.set(Thread.currentThread().getName());
                        return List.of(OnlinePlayer.named("Zezima"));
                    })
                    .handler(delivery -> {
                        handlerThread.set(Thread.currentThread().getName());
                        return DeliveryOutcome.delivered();
                    })
                    .initialDelay(Duration.ZERO)
                    .start();
            waitFor(() -> api.requests.size() >= 2);
            edovia.close();

            assertEquals("game", playersThread.get());
            assertEquals("game", handlerThread.get());
            assertFalse(poller.isRunning());
        } finally {
            gameThread.shutdownNow();
        }
    }

    @Test
    void noOneOnlineMeansNoRequest() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        DeliveryPoller poller = edovia.deliveries().poller()
                .onlinePlayers(List::of)
                .handler(delivery -> DeliveryOutcome.delivered())
                .initialDelay(Duration.ZERO)
                .start();
        Thread.sleep(200);
        poller.pollNow();
        Thread.sleep(200);
        poller.stop();

        assertTrue(api.requests.isEmpty());
    }

    @Test
    void theBuilderChecksItsSettings() {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        assertThrows(IllegalStateException.class, () -> edovia.deliveries().poller().anyPlayer().start());
        assertThrows(IllegalStateException.class, () -> edovia.deliveries().poller().handler(d -> DeliveryOutcome.delivered()).start());
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().poller().every(Duration.ofSeconds(1)));
        EdoviaClient pub = api.client().build();
        assertThrows(IllegalStateException.class, () -> pub.deliveries().poller().anyPlayer().handler(d -> DeliveryOutcome.delivered()).start());
    }

    @Test
    void retriedClaimsKeepTheirIdempotencyKey() {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        api.reply(503, "{\"error\":{\"code\":\"unavailable\",\"message\":\"Busy\"}}")
                .reply(200, list(delivery(A, "Zezima", "vote")))
                .reply(200, list());

        assertEquals(1, edovia.deliveries().claim("1", "Zezima").size());
        edovia.deliveries().claimFor(List.of(OnlinePlayer.named("Zezima")));

        String first = api.requests.get(0).header("Idempotency-Key");
        assertNotNull(first);
        assertTrue(first.startsWith("claim-"));
        assertEquals(first, api.requests.get(1).header("Idempotency-Key"));
        assertNotEquals(first, api.requests.get(2).header("Idempotency-Key"));
        assertTrue(edovia.deliveries().claimFor(List.of()).isEmpty());
        assertEquals(3, api.requests.size());
    }
}
