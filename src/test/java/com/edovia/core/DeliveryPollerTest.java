package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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

    private static final String RECORDED = "{\"data\":{\"recorded\":1}}";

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
        long until = System.nanoTime() + Duration.ofSeconds(15).toNanos();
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
                .reply(200, list(delivery(A, "Zezima", "store"), delivery(B, "Woox", "vote"), delivery(C, "Lynx", "manual")))
                .always(200, RECORDED);
        List<Delivery> handled = new CopyOnWriteArrayList<>();

        DeliveryPoller poller = edovia.deliveries().poller()
                .onlinePlayers(() -> Arrays.asList(OnlinePlayer.of(1, "Zezima"), OnlinePlayer.named("Woox")))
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
        waitFor(() -> api.requests.size() >= 3);
        poller.stop();

        FakeEdovia.Recorded claim = api.requests.get(0);
        assertEquals("/api/v1/deliveries/claim", claim.path());
        assertEquals("{\"players\":[{\"id\":\"1\",\"name\":\"Zezima\"},{\"name\":\"Woox\"}]}", claim.body());
        assertNotNull(claim.header("Idempotency-Key"));
        assertEquals(3, handled.size());
        assertTrue(handled.get(0).isPurchase());
        assertEquals("01kstoreorder0000000000000", handled.get(0).ref());
        String key = claim.header("Idempotency-Key");
        assertEquals("/api/v1/deliveries/start", api.requests.get(1).path());
        assertEquals("{\"claim\":\"" + key + "\",\"ids\":[\"" + A + "\",\"" + B + "\",\"" + C + "\"]}", api.requests.get(1).body());
        assertEquals("/api/v1/deliveries/results", api.requests.get(2).path());
        assertEquals("{\"claim\":\"" + key + "\",\"results\":[{\"id\":\"" + A + "\",\"outcome\":\"delivered\"},"
                + "{\"id\":\"" + B + "\",\"outcome\":\"retry\",\"reason\":\"Inventory full\"},"
                + "{\"id\":\"" + C + "\",\"outcome\":\"failed\",\"reason\":\"No such item\"}]}", api.requests.get(2).body());
        assertEquals(1, poller.deliveredCount());
        assertFalse(poller.isRunning());
    }

    @Test
    void resultsThatDontGetThroughAreSentAgainAndTheHandlerRunsOnce() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).maxRetries(0).build();
        api.reply(200, list(delivery(A, "Zezima", "vote"))).reply(200, list(delivery(A, "Zezima", "vote")))
                .reply(500, "{\"error\":{\"code\":\"server_error\",\"message\":\"Down\"}}")
                .always(200, RECORDED);
        AtomicInteger handled = new AtomicInteger();
        List<Throwable> errors = new CopyOnWriteArrayList<>();

        DeliveryPoller poller = edovia.deliveries().poller()
                .anyPlayer()
                .handler(delivery -> {
                    handled.incrementAndGet();
                    return DeliveryOutcome.delivered();
                })
                .onError(errors::add)
                .initialDelay(Duration.ZERO)
                .start();
        waitFor(() -> api.requests.size() >= 4);
        poller.stop();

        assertEquals("limit=100", api.requests.get(0).query());
        assertEquals("/api/v1/deliveries/results", api.requests.get(2).path());
        assertEquals("/api/v1/deliveries/results", api.requests.get(3).path());
        assertEquals(api.requests.get(2).body(), api.requests.get(3).body());
        assertEquals(1, handled.get());
        assertEquals(1, errors.size());
    }

    @Test
    void nothingIsGivenWhenEdoviaDoesntAnswerTheStart() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).maxRetries(0).build();
        api.reply(200, list(delivery(A, "Zezima", "vote")))
                .reply(500, "{\"error\":{\"code\":\"server_error\",\"message\":\"Down\"}}")
                .always(200, RECORDED);
        AtomicInteger handled = new AtomicInteger();

        CompletableFuture<GiveResult> result = edovia.deliveries().giveAsync(1, "Zezima", delivery -> {
            handled.incrementAndGet();
            return DeliveryOutcome.delivered();
        });
        assertThrows(CompletionException.class, result::join);
        waitFor(() -> api.requests.size() >= 3);

        assertEquals(0, handled.get());
        assertTrue(api.requests.get(2).body().contains("\"outcome\":\"retry\""));
    }

    @Test
    void onlyDeliveriesEdoviaAllowsAreGiven() {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        // A was cancelled, or taken by another claim, in the meantime.
        api.reply(200, list(delivery(A, "Zezima", "vote"), delivery(B, "Zezima", "store")))
                .reply(200, list(delivery(B, "Zezima", "store")))
                .always(200, RECORDED);
        List<String> handled = new CopyOnWriteArrayList<>();

        GiveResult result = edovia.deliveries().giveAsync("1", "Zezima", delivery -> {
            handled.add(delivery.id());
            return DeliveryOutcome.delivered();
        }).join();

        assertEquals(Arrays.asList(B), handled);
        assertEquals(new GiveResult(1, 0, 0), result);
    }

    @Test
    void givingWithNothingWaitingIsOneRequest() {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        api.reply(200, list());

        assertTrue(edovia.deliveries().giveAsync(1, "Zezima", delivery -> DeliveryOutcome.delivered()).join().isEmpty());
        assertEquals("{\"player\":{\"id\":\"1\",\"name\":\"Zezima\"}}", api.requests.get(0).body());
        assertEquals(1, api.requests.size());
    }

    @Test
    void givingRunsTheHandlerAndTheResultOnTheGameThread() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "game"));
        try {
            EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
            api.reply(200, list(delivery(A, "Zezima", "vote"))).reply(200, list(delivery(A, "Zezima", "vote"))).always(200, RECORDED);
            List<String> threads = new CopyOnWriteArrayList<>();

            edovia.deliveries().giveAsync(1, "Zezima", delivery -> {
                threads.add(Thread.currentThread().getName());
                Thread.sleep(50);
                return DeliveryOutcome.delivered();
            }).thenAccept(result -> threads.add(Thread.currentThread().getName()));
            waitFor(() -> threads.size() == 2);

            assertEquals(Arrays.asList("game", "game"), threads);
        } finally {
            gameThread.shutdownNow();
        }
    }

    @Test
    void aGameThatIsShuttingDownPutsRewardsBack() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor();
        gameThread.shutdown();
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
        api.reply(200, list(delivery(A, "Zezima", "vote"))).reply(200, list(delivery(A, "Zezima", "vote"))).always(200, RECORDED);

        CompletableFuture<GiveResult> result = edovia.deliveries().giveAsync(1, "Zezima", delivery -> DeliveryOutcome.delivered());
        assertThrows(CompletionException.class, result::join);
        waitFor(() -> api.requests.size() >= 3);

        assertTrue(api.requests.get(2).body().contains("\"outcome\":\"retry\""));
    }

    @Test
    void aThrowingHandlerMarksTheDeliveryFailed() throws Exception {
        EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).build();
        api.reply(200, list(delivery(A, "Zezima", "vote"))).reply(200, list(delivery(A, "Zezima", "vote"))).always(200, RECORDED);
        List<Throwable> errors = new CopyOnWriteArrayList<>();

        DeliveryPoller poller = edovia.deliveries().poller()
                .anyPlayer()
                .handler(delivery -> {
                    throw new IllegalStateException("Boom");
                })
                .onError(errors::add)
                .initialDelay(Duration.ZERO)
                .start();
        waitFor(() -> api.requests.size() >= 3);
        poller.stop();

        assertTrue(api.requests.get(2).body().contains("\"outcome\":\"failed\""));
        assertTrue(api.requests.get(2).body().contains("Boom"));
        assertEquals("Boom", errors.get(0).getMessage());
    }

    @Test
    void handlerAndPlayerListRunOnTheCallbackExecutor() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "game"));
        try {
            EdoviaClient edovia = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
            api.reply(200, list(delivery(A, "Zezima", "vote"))).reply(200, list(delivery(A, "Zezima", "vote"))).always(200, RECORDED);
            AtomicReference<String> playersThread = new AtomicReference<>();
            AtomicReference<String> handlerThread = new AtomicReference<>();

            DeliveryPoller poller = edovia.deliveries().poller()
                    .onlinePlayers(() -> {
                        playersThread.set(Thread.currentThread().getName());
                        return Arrays.asList(OnlinePlayer.named("Zezima"));
                    })
                    .handler(delivery -> {
                        handlerThread.set(Thread.currentThread().getName());
                        return DeliveryOutcome.delivered();
                    })
                    .initialDelay(Duration.ZERO)
                    .start();
            waitFor(() -> api.requests.size() >= 3);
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
                .onlinePlayers(Collections::emptyList)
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
        edovia.deliveries().claimFor(Arrays.asList(OnlinePlayer.named("Zezima")));

        String first = api.requests.get(0).header("Idempotency-Key");
        assertNotNull(first);
        assertTrue(first.startsWith("claim-"));
        assertEquals(first, api.requests.get(1).header("Idempotency-Key"));
        assertNotEquals(first, api.requests.get(2).header("Idempotency-Key"));
        assertTrue(edovia.deliveries().claimFor(Collections.emptyList()).isEmpty());
        assertEquals(3, api.requests.size());
    }
}
