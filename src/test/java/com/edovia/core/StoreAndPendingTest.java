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
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreAndPendingTest {

    private static final String CATALOG = "{\"data\":{\"open\":true,\"can_buy\":true,\"currency\":\"USD\","
            + "\"notice\":\"Double XP weekend\",\"store_url\":\"https://aragon.edovia.app/store\","
            + "\"categories\":[{\"id\":\"c1\",\"slug\":\"bonds\",\"name\":\"Bonds\",\"url\":\"https://aragon.edovia.app/store?category=bonds\"}],"
            + "\"products\":["
            + "{\"id\":\"p1\",\"slug\":\"coins\",\"name\":\"Coins\",\"description\":null,\"category_id\":null,"
            + "\"price\":{\"currency\":\"USD\",\"amount\":500,\"formatted\":\"$5.00\"},\"sale\":null,\"featured\":true,"
            + "\"max_quantity\":10,\"items\":[{\"id\":\"995\",\"amount\":1000}],\"image_url\":null,"
            + "\"url\":\"https://aragon.edovia.app/store#product-coins\"},"
            + "{\"id\":\"p2\",\"slug\":\"bond\",\"name\":\"Bond\",\"description\":\"**Membership** for [14 days](https://x.test)\","
            + "\"category_id\":\"c1\",\"price\":{\"currency\":\"USD\",\"amount\":1000,\"formatted\":\"$10.00\"},"
            + "\"sale\":{\"name\":\"Winter sale\",\"label\":\"20% off\",\"price\":{\"currency\":\"USD\",\"amount\":800,\"formatted\":\"$8.00\"},"
            + "\"ends_at\":\"2026-12-20T00:00:00+00:00\"},\"featured\":false,\"max_quantity\":5,"
            + "\"items\":[{\"id\":\"bond\",\"amount\":1}],\"image_url\":\"https://cdn.test/bond.png\","
            + "\"url\":\"https://aragon.edovia.app/store#product-bond\"}]}}";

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
    void readsTheCatalog() {
        api.reply(200, CATALOG);

        StoreCatalog store = edovia.store().catalog();

        assertEquals("GET", api.requests.get(0).method());
        assertEquals("/api/v1/store", api.requests.get(0).path());
        assertTrue(store.open());
        assertTrue(store.canBuy());
        assertEquals("Double XP weekend", store.notice());
        assertEquals("https://aragon.edovia.app/store", store.link().get());
        assertEquals(2, store.products().size());

        StoreCategory bonds = store.category("BONDS").get();
        StoreProduct bond = store.product("bond").get();
        assertEquals(Arrays.asList(bond), store.productsIn(bonds));
        assertEquals(Arrays.asList("Coins"), store.uncategorized().stream().map(StoreProduct::name).collect(Collectors.toList()));
        assertEquals(Arrays.asList(bond), store.onSale());
        assertEquals(Arrays.asList("Coins"), store.featured().stream().map(StoreProduct::name).collect(Collectors.toList()));

        assertTrue(bond.onSale());
        assertEquals("$10.00", bond.price().toString());
        assertEquals(800, bond.currentPrice().amount());
        assertEquals("20% off", bond.sale().label());
        assertEquals(Instant.parse("2026-12-20T00:00:00Z"), bond.sale().ends().get());
        assertEquals("Membership for 14 days", bond.plainDescription());
        assertEquals(Arrays.asList(new DeliveryItem("bond", 1)), bond.items());
        assertEquals(5, bond.maxQuantity());
        assertEquals("https://aragon.edovia.app/store#product-bond", bond.link().get());

        StoreProduct coins = store.product("p1").get();
        assertFalse(coins.onSale());
        assertSame(coins.price(), coins.currentPrice());
        assertEquals("", coins.plainDescription());
        assertEquals(1000, coins.items().get(0).amount());
    }

    @Test
    void aClosedStoreHasNothing() {
        api.reply(200, "{\"data\":{\"open\":false,\"can_buy\":false,\"currency\":\"EUR\",\"notice\":null,"
                + "\"store_url\":null,\"categories\":[],\"products\":[]}}");

        StoreCatalog store = edovia.store().catalog();

        assertFalse(store.open());
        assertEquals("EUR", store.currency());
        assertTrue(store.products().isEmpty());
        assertFalse(store.link().isPresent());
        assertFalse(store.product("anything").isPresent());
    }

    @Test
    void theCachedCatalogIsReusedUntilItIsTooOld() {
        api.reply(200, CATALOG).reply(200, CATALOG);

        assertFalse(edovia.store().lastCatalog().isPresent());
        StoreCatalog first = edovia.store().catalog(Duration.ofMinutes(1));
        StoreCatalog again = edovia.store().catalogAsync(Duration.ofMinutes(1)).join();
        assertSame(first, again);
        assertEquals(1, api.requests.size());

        StoreCatalog fresh = edovia.store().catalog(Duration.ZERO);
        assertEquals(2, api.requests.size());
        assertSame(fresh, edovia.store().lastCatalog().get());
        assertThrows(IllegalArgumentException.class, () -> edovia.store().catalog(Duration.ofSeconds(-1)));
    }

    @Test
    void theStoreNeedsAKey() {
        assertThrows(IllegalStateException.class, () -> api.client().build().store().catalogAsync());
    }

    @Test
    void theHeartbeatReplyCarriesPendingDeliveries() {
        api.reply(200, "{\"data\":{\"online\":true,\"online_players\":3,\"max_players\":null,\"version\":null,"
                + "\"maintenance\":false,\"last_heartbeat_at\":\"2026-12-17T10:15:00+00:00\","
                + "\"pending_deliveries\":{\"total\":4,\"players\":3,\"by_source\":{\"manual\":1,\"vote\":2,\"store\":1}}}}");

        ServerStatus status = edovia.heartbeat(3);
        PendingDeliveries pending = status.pending().get();

        assertEquals(4, pending.total());
        assertEquals(3, pending.players());
        assertEquals(2, pending.votes());
        assertEquals(1, pending.purchases());
        assertEquals(1, pending.manual());
        assertEquals(0, pending.from("other"));
        assertFalse(pending.isEmpty());
        assertEquals(FakeEdovia.map("manual", 1, "vote", 2, "store", 1), pending.bySource());
    }

    @Test
    void olderRepliesHaveNoPendingCount() {
        api.reply(200, "{\"data\":{\"online\":true,\"online_players\":3,\"max_players\":null,\"version\":null,"
                + "\"maintenance\":false,\"last_heartbeat_at\":\"2026-12-17T10:15:00+00:00\"}}");

        ServerStatus status = edovia.heartbeat(3);

        assertFalse(status.pending().isPresent());
        assertNull(status.pendingDeliveries());
        assertTrue(PendingDeliveries.NONE.isEmpty());
        // The 0.6 constructor still works.
        assertFalse(new ServerStatus(true, 1, null, null, false, null).pending().isPresent());
    }
}
