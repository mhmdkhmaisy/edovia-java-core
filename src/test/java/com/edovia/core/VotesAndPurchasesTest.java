package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VotesAndPurchasesTest {

    private FakeEdovia api;
    private EdoviaClient edovia;

    @BeforeEach
    void start() throws IOException {
        api = new FakeEdovia();
        edovia = api.client().serverKey(FakeEdovia.KEY).build();
    }

    @AfterEach
    void stop() {
        api.close();
    }

    @Test
    void playerVotes() {
        api.reply(200, "{\"data\":{\"player\":\"Iron Man\",\"total\":7,\"this_month\":2,"
                + "\"last_voted_at\":\"2026-12-16T10:00:00+00:00\",\"can_vote\":true,\"sites\":["
                + "{\"id\":\"s1\",\"name\":\"RuneLocus\",\"vote_url\":\"https://x.test/vote?u=Iron%20Man\",\"cooldown_hours\":12,"
                + "\"last_voted_at\":\"2026-12-16T10:00:00+00:00\",\"next_vote_at\":\"2026-12-16T22:00:00+00:00\",\"can_vote\":false},"
                + "{\"id\":\"s2\",\"name\":\"TopG\",\"vote_url\":\"https://y.test\",\"cooldown_hours\":24,"
                + "\"last_voted_at\":null,\"next_vote_at\":null,\"can_vote\":true}]}}");

        VoteStatus status = edovia.votes().player("Iron Man");

        assertEquals("/api/v1/votes/player", api.requests.get(0).path());
        assertEquals("name=Iron%20Man", api.requests.get(0).query());
        assertEquals("GET", api.requests.get(0).method());
        assertEquals(7, status.total());
        assertEquals(2, status.thisMonth());
        assertTrue(status.canVote());
        assertEquals(2, status.sites().size());
        assertEquals(Instant.parse("2026-12-16T22:00:00Z"), status.sites().get(0).nextVoteAt());
        assertEquals(Arrays.asList("TopG"), status.availableSites().stream().map(VoteStatus.Site::name).collect(Collectors.toList()));
        assertNull(status.sites().get(1).lastVotedAt());
    }

    @Test
    void topVoters() {
        api.reply(200, "{\"data\":{\"period\":\"week\",\"since\":null,\"players\":["
                + "{\"name\":\"Zezima\",\"votes\":14,\"last_voted_at\":\"2026-12-16T10:00:00+00:00\"}]}}");

        List<TopVoter> top = edovia.votes().top(Period.WEEK, 5);

        assertEquals("period=week&limit=5", api.requests.get(0).query());
        assertEquals("Zezima", top.get(0).name());
        assertEquals(14, top.get(0).votes());
        assertThrows(IllegalArgumentException.class, () -> edovia.votes().top(Period.ALL, 0));
        assertThrows(IllegalArgumentException.class, () -> edovia.votes().player(" "));
    }

    @Test
    void playerPurchases() {
        api.reply(200, "{\"data\":{\"player\":\"zezima\",\"currency\":\"USD\",\"spent\":["
                + "{\"currency\":\"EUR\",\"amount\":300,\"formatted\":\"\\u20ac3.00\"},"
                + "{\"currency\":\"USD\",\"amount\":3000,\"formatted\":\"$30.00\"}],"
                + "\"orders_count\":3,\"first_paid_at\":\"2026-11-01T10:00:00+00:00\",\"last_paid_at\":\"2026-12-16T10:00:00+00:00\","
                + "\"recent_orders\":[{\"id\":\"01kstoreorder0000000000000\",\"reference\":\"EDV-000000\",\"status\":\"paid\","
                + "\"total\":{\"currency\":\"USD\",\"amount\":1000,\"formatted\":\"$10.00\"},\"paid_at\":\"2026-12-16T10:00:00+00:00\","
                + "\"items\":[{\"name\":\"Bond\",\"quantity\":2}]}]}}");

        PlayerPurchases purchases = edovia.purchases().player("zezima");

        assertEquals("/api/v1/purchases/player", api.requests.get(0).path());
        assertEquals(3000, purchases.totalSpent().amount());
        assertEquals(new BigDecimal("30.00"), purchases.totalSpent().toDecimal());
        assertEquals("$30.00", purchases.totalSpent().toString());
        assertEquals(300, purchases.spentIn("eur").amount());
        assertTrue(purchases.spentIn("GBP").isZero());
        assertEquals(3, purchases.ordersCount());
        assertEquals("EDV-000000", purchases.recentOrders().get(0).reference());
        assertEquals(2, purchases.recentOrders().get(0).items().get(0).quantity());
    }

    @Test
    void topDonors() {
        api.reply(200, "{\"data\":{\"period\":\"month\",\"since\":\"2026-12-01T00:00:00+00:00\",\"currency\":\"USD\",\"players\":["
                + "{\"name\":\"Zezima\",\"spent\":{\"currency\":\"USD\",\"amount\":2000,\"formatted\":\"$20.00\"},\"orders\":2}]}}");

        List<TopDonor> top = edovia.purchases().topDonors(Period.MONTH, 10);

        assertEquals("/api/v1/purchases/top", api.requests.get(0).path());
        assertEquals("period=month&limit=10", api.requests.get(0).query());
        assertEquals(2000, top.get(0).spent().amount());
        assertEquals(2, top.get(0).orders());
    }

    @Test
    void asyncResultsArriveOnTheCallbackExecutorButBlockingCallsDont() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "game"));
        try {
            EdoviaClient onGame = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
            api.always(200, "{\"data\":{\"period\":\"all\",\"since\":null,\"players\":[]}}");

            String thread = onGame.votes().topAsync(Period.ALL, 3)
                    .thenApply(rows -> Thread.currentThread().getName()).get();
            assertEquals("game", thread);

            // A blocking call made on the game thread itself must not wait on that thread.
            CompletableFuture<List<TopVoter>> fromGame = CompletableFuture.supplyAsync(() -> onGame.votes().top(Period.ALL, 3), gameThread);
            assertTrue(fromGame.get(5, java.util.concurrent.TimeUnit.SECONDS).isEmpty());
        } finally {
            gameThread.shutdownNow();
        }
    }

    @Test
    void errorsAlsoArriveOnTheCallbackExecutor() throws Exception {
        ExecutorService gameThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "game"));
        try {
            EdoviaClient onGame = api.client().serverKey(FakeEdovia.KEY).callbackExecutor(gameThread).build();
            api.reply(403, "{\"error\":{\"code\":\"forbidden\",\"message\":\"This key lacks the votes:read ability.\"}}");

            String result = onGame.votes().playerAsync("Zezima")
                    .handle((status, error) -> Thread.currentThread().getName() + ":" + (error != null)).get();
            assertEquals("game:true", result);
            assertFalse(api.requests.isEmpty());
        } finally {
            gameThread.shutdownNow();
        }
    }
}
