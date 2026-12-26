package com.edovia.core.internal;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonTest {

    @Test
    void parsesTheApisShapes() {
        Object parsed = Json.parse(" {\"a\": [1, 2.5, true, false, null], \"b\": {\"c\": \"x\\\"y\\u00e9\\n\"}, \"d\": -3} ");

        Map<?, ?> map = (Map<?, ?>) parsed;
        assertEquals(Arrays.asList(1L, 2.5, true, false, null), map.get("a"));
        assertEquals("x\"y\u00e9\n", ((Map<?, ?>) map.get("b")).get("c"));
        assertEquals(-3L, map.get("d"));
        assertNull(Json.parse("null"));
    }

    @Test
    void writesAndReadsBack() {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("name", "Tab\tQuote\" \u0001");
        value.put("count", 3);
        value.put("list", Arrays.asList(1L, "two"));
        value.put("none", null);

        String json = Json.write(value);
        assertEquals("{\"name\":\"Tab\\tQuote\\\" \\u0001\",\"count\":3,\"list\":[1,\"two\"],\"none\":null}", json);
        assertEquals(Json.parse(json), Json.parse(Json.write(Json.parse(json))));
    }

    @Test
    void rejectsBrokenJson() {
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":}"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("[1,2"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("<html>"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{} x"));
    }
}
