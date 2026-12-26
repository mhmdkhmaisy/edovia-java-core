package com.edovia.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayersAndDeliveriesTest {

    private static final String DELIVERY_ID = "01m9v3g4s9b29kw8jwxbty9yn5";

    private static final String PLAYER_JSON = "{\"data\":{\"id\":\"01m9tn7kdztthj0zpnt5z3af5g\",\"game_id\":\"1001\","
            + "\"name\":\"Zezima\",\"online\":true,\"first_seen_at\":\"2026-12-14T17:00:00+00:00\","
            + "\"last_seen_at\":\"2026-12-14T18:00:00+00:00\",\"playtime_seconds\":3600,\"sessions\":2}}";

    private static final String DELIVERY_JSON = "{\"id\":\"" + DELIVERY_ID + "\","
            + "\"player\":{\"id\":null,\"name\":\"Zezima\"},\"label\":\"Vote reward\","
            + "\"items\":[{\"id\":\"995\",\"amount\":250000},{\"id\":\"4151\",\"amount\":1}],"
            + "\"source\":\"vote\",\"status\":\"claimed\",\"attempts\":1,"
            + "\"claimed_until\":\"2026-12-14T18:10:00+00:00\",\"delivered_at\":null,"
            + "\"created_at\":\"2026-12-14T18:00:00+00:00\"}";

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
    void loginSendsTheIdAndName() {
        api.reply(200, PLAYER_JSON);

        Player player = edovia.players().login(1001, "Zezima");

        FakeEdovia.Recorded request = api.requests.get(0);
        assertEquals("POST", request.method());
        assertEquals("/api/v1/players/login", request.path());
        assertEquals("Bearer " + FakeEdovia.KEY, request.header("Authorization"));
        assertEquals("{\"id\":\"1001\",\"name\":\"Zezima\"}", request.body());
        assertEquals("1001", player.gameId());
        assertTrue(player.online());
        assertEquals(3600, player.playtimeSeconds());
        assertEquals(2, player.sessions());
        assertEquals(Instant.parse("2026-12-14T17:00:00Z"), player.firstSeenAt());
    }

    @Test
    void logoutByNameOnlyLeavesTheIdOut() {
        api.reply(200, PLAYER_JSON);

        edovia.players().logoutAsync(null, "Zezima").join();

        assertEquals("/api/v1/players/logout", api.requests.get(0).path());
        assertEquals("{\"name\":\"Zezima\"}", api.requests.get(0).body());
    }

    @Test
    void syncSendsEveryoneOnline() {
        api.reply(200, "{\"data\":{\"online\":2,\"logged_in\":1,\"logged_out\":3}}");

        SyncResult result = edovia.players().sync(Arrays.asList(OnlinePlayer.of(1, "Zezima"), OnlinePlayer.named("Woox")));

        FakeEdovia.Recorded request = api.requests.get(0);
        assertEquals("PUT", request.method());
        assertEquals("/api/v1/players/online", request.path());
        assertEquals("{\"players\":[{\"id\":\"1\",\"name\":\"Zezima\"},{\"name\":\"Woox\"}]}", request.body());
        assertEquals(new SyncResult(2, 1, 3), result);
    }

    @Test
    void badPlayersFailBeforeAnyRequest() {
        assertThrows(IllegalArgumentException.class, () -> edovia.players().login("has space", "Zezima"));
        assertThrows(IllegalArgumentException.class, () -> edovia.players().login(null, " "));
        assertThrows(IllegalArgumentException.class, () -> edovia.players().login(null, FakeEdovia.repeat("x", 65)));
        assertThrows(IllegalArgumentException.class, () -> edovia.players().login(null, "bad\nname"));
        assertThrows(IllegalArgumentException.class, () -> OnlinePlayer.named(null));
        assertThrows(IllegalStateException.class, () -> api.client().build().players().login(1, "Zezima"));
        assertTrue(api.requests.isEmpty());
    }

    @Test
    void claimReturnsDeliveriesWithTheirItems() {
        api.reply(200, "{\"data\":[" + DELIVERY_JSON + "]}");

        List<Delivery> deliveries = edovia.deliveries().claim(1001, "Zezima");

        FakeEdovia.Recorded request = api.requests.get(0);
        assertEquals("/api/v1/deliveries/claim", request.path());
        assertEquals("{\"player\":{\"id\":\"1001\",\"name\":\"Zezima\"}}", request.body());

        Delivery delivery = deliveries.get(0);
        assertEquals(DELIVERY_ID, delivery.id());
        assertNull(delivery.playerId());
        assertEquals("Zezima", delivery.playerName());
        assertEquals("Vote reward", delivery.label());
        assertEquals("vote", delivery.source());
        assertEquals(Arrays.asList(new DeliveryItem("995", 250000), new DeliveryItem("4151", 1)), delivery.items());
        assertEquals(995, delivery.items().get(0).idAsInt());
        assertEquals(Instant.parse("2026-12-14T18:10:00Z"), delivery.claimedUntil());
        assertNull(delivery.deliveredAt());
        assertThrows(UnsupportedOperationException.class, () -> deliveries.add(delivery));
    }

    @Test
    void claimWithNothingWaitingIsEmpty() {
        api.reply(200, "{\"data\":[]}");

        assertTrue(edovia.deliveries().claimAsync(null, "Zezima").join().isEmpty());
        assertEquals("{\"player\":{\"name\":\"Zezima\"}}", api.requests.get(0).body());
    }

    @Test
    void claimAnySendsTheLimit() {
        api.reply(200, "{\"data\":[]}");

        edovia.deliveries().claimAny(25);

        assertEquals("/api/v1/deliveries/claim", api.requests.get(0).path());
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().claimAny(0));
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().claimAny(101));
    }

    @Test
    void confirmAndFailHitTheDelivery() {
        api.reply(200, "{\"data\":" + DELIVERY_JSON.replace("\"claimed\"", "\"delivered\"") + "}");
        api.reply(200, "{\"data\":" + DELIVERY_JSON.replace("\"claimed\"", "\"pending\"") + "}");

        assertEquals("delivered", edovia.deliveries().confirm(DELIVERY_ID.toUpperCase()).status());
        assertEquals("pending", edovia.deliveries().fail(DELIVERY_ID, "Inventory full", true).status());

        assertEquals("/api/v1/deliveries/" + DELIVERY_ID + "/confirm", api.requests.get(0).path());
        assertEquals("/api/v1/deliveries/" + DELIVERY_ID + "/fail", api.requests.get(1).path());
        assertEquals("{\"reason\":\"Inventory full\",\"retry\":true}", api.requests.get(1).body());
    }

    @Test
    void confirmingACancelledDeliveryIsAConflict() {
        api.reply(409, "{\"error\":{\"code\":\"conflict\",\"message\":\"This delivery was cancelled.\"}}");

        EdoviaApiException e = assertThrows(EdoviaApiException.class, () -> edovia.deliveries().confirm(DELIVERY_ID));
        assertEquals(409, e.statusCode());
        assertEquals(EdoviaApiException.CONFLICT, e.errorCode());
        assertEquals(1, api.requests.size());
    }

    @Test
    void confirmIsRetriedOnServerErrors() {
        api.reply(503, "{\"error\":{\"code\":\"server_error\",\"message\":\"Down\"}}");
        api.reply(200, "{\"data\":" + DELIVERY_JSON + "}");

        edovia.deliveries().confirm(DELIVERY_ID);

        assertEquals(2, api.requests.size());
        assertEquals(api.requests.get(0).path(), api.requests.get(1).path());
    }

    @Test
    void badDeliveryIdsFailBeforeAnyRequest() {
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().confirm("../server"));
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().fail(null, null, false));
        assertThrows(IllegalArgumentException.class, () -> edovia.deliveries().fail(DELIVERY_ID, FakeEdovia.repeat("x", 256), false));
        assertTrue(api.requests.isEmpty());
    }
}
