package com.edovia.core;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** A tiny local HTTP server that plays the Edovia API in tests. */
final class FakeEdovia implements AutoCloseable {

    static final String KEY = "edv_test0000000000000000000000000000000000";

    record Recorded(String method, String path, Map<String, List<String>> headers, String body, String query) {
        String header(String name) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name)) {
                    return e.getValue().get(0);
                }
            }
            return null;
        }
    }

    record Reply(int status, String body, Map<String, String> headers) {
    }

    private final HttpServer server;
    private final Deque<Reply> replies = new ArrayDeque<>();
    private Reply fallback;
    final List<Recorded> requests = new CopyOnWriteArrayList<>();

    FakeEdovia() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders(), body, exchange.getRequestURI().getRawQuery()));
            Reply reply;
            synchronized (replies) {
                reply = replies.isEmpty() ? fallback : replies.poll();
            }
            if (reply == null) {
                reply = new Reply(500, "{\"error\":{\"code\":\"server_error\",\"message\":\"No reply queued\"}}", Map.of());
            }
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            reply.headers().forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
            exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    FakeEdovia reply(int status, String body) {
        return reply(status, body, Map.of());
    }

    FakeEdovia reply(int status, String body, Map<String, String> headers) {
        synchronized (replies) {
            replies.add(new Reply(status, body, headers));
        }
        return this;
    }

    FakeEdovia always(int status, String body) {
        fallback = new Reply(status, body, Map.of());
        return this;
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    EdoviaClient.Builder client() {
        return EdoviaClient.builder()
                .baseUrl(url())
                .retryBackoff(Duration.ofMillis(5));
    }

    @Override
    public void close() {
        server.stop(0);
    }

    static final String STATUS_JSON = "{\"online\":true,\"online_players\":42,\"max_players\":500,"
            + "\"version\":\"1.0\",\"maintenance\":false,\"last_heartbeat_at\":\"2026-12-14T17:00:11+00:00\"}";

    static final String SERVER_JSON = "{\"data\":{\"id\":\"01m9tn7kdztthj0zpnt5z3af5g\",\"name\":\"Shadow Realm\","
            + "\"slug\":\"shadow-realm\",\"description\":null,\"game\":\"rsps\","
            + "\"website_url\":\"https://shadow-realm.edovia.com\",\"status\":" + STATUS_JSON + "}}";
}