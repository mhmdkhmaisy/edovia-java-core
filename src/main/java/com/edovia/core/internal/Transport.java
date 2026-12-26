package com.edovia.core.internal;

import com.edovia.core.ConnectionFactory;
import com.edovia.core.EdoviaApiException;
import com.edovia.core.EdoviaAuthException;
import com.edovia.core.EdoviaException;
import com.edovia.core.EdoviaRateLimitException;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sends requests to the Edovia API, retries transient failures and turns error responses into
 * exceptions. Internal: not part of the public API.
 */
public final class Transport {

    private static final Duration MAX_BACKOFF = Duration.ofSeconds(8);

    private final Http http;
    private final String baseUrl;
    private final String apiKey;
    private final Duration timeout;
    private final int maxRetries;
    private final Duration backoff;
    private final Duration maxRetryAfter;
    private final String userAgent;

    /**
     * Creates a transport.
     *
     * @param connections opens the connections, or {@code null} for the default
     * @param baseUrl the API root, ending in {@code /api/v1}, without a trailing slash
     * @param apiKey the server API key, or {@code null} for public calls only
     * @param timeout the timeout of a single attempt
     * @param maxRetries how many times to retry a transient failure
     * @param backoff the first retry delay; doubles on each retry
     * @param maxRetryAfter the longest {@code Retry-After} to wait for on HTTP 429
     * @param userAgent the User-Agent header
     */
    public Transport(ConnectionFactory connections, String baseUrl, String apiKey, Duration timeout, int maxRetries,
                     Duration backoff, Duration maxRetryAfter, String userAgent) {
        this.http = new Http(connections);
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.timeout = timeout;
        this.maxRetries = maxRetries;
        this.backoff = backoff;
        this.maxRetryAfter = maxRetryAfter;
        this.userAgent = userAgent;
    }

    /**
     * Returns whether a server API key is set.
     *
     * @return {@code true} if authenticated calls are possible
     */
    public boolean hasApiKey() {
        return apiKey != null;
    }

    /**
     * Sends a request and returns the response's {@code data} member.
     *
     * @param method the HTTP method
     * @param path the path below the API root, starting with {@code /}
     * @param body a JSON-writable body, or {@code null}
     * @param authenticated whether to send the API key
     * @return the parsed {@code data} member
     */
    public CompletableFuture<Object> request(String method, String path, Object body, boolean authenticated) {
        return request(method, path, body, authenticated, Collections.emptyMap());
    }

    /**
     * Sends a request with extra headers and returns the response's {@code data} member. Retries
     * send the same headers, so an {@code Idempotency-Key} stays the same across them.
     *
     * @param method the HTTP method
     * @param path the path below the API root, starting with {@code /}
     * @param body a JSON-writable body, or {@code null}
     * @param authenticated whether to send the API key
     * @param headers extra headers
     * @return the parsed {@code data} member
     */
    public CompletableFuture<Object> request(String method, String path, Object body, boolean authenticated,
                                             Map<String, String> headers) {
        Map<String, String> all = new LinkedHashMap<>();
        all.put("Accept", "application/json");
        all.put("User-Agent", userAgent);
        if (authenticated) {
            all.put("Authorization", "Bearer " + apiKey);
        }
        all.putAll(headers);
        byte[] bytes = null;
        if (body != null) {
            all.put("Content-Type", "application/json");
            bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        }
        return attempt(new Http.Request(method, URI.create(baseUrl + path), all, bytes, timeout), 0);
    }

    private CompletableFuture<Object> attempt(Http.Request request, int attempt) {
        return http.send(request)
                .handle((response, error) -> {
                    if (error != null) {
                        Throwable cause = unwrap(error);
                        if (attempt < maxRetries && cause instanceof IOException) {
                            return retry(request, attempt, backoffFor(attempt), describe(cause));
                        }
                        return Compat.failedFuture(new EdoviaException(
                                "Couldn't reach Edovia at " + request.uri.getHost() + ": " + describe(cause), cause));
                    }
                    int status = response.status;
                    if (status >= 200 && status < 300) {
                        return CompletableFuture.completedFuture(parseData(response));
                    }
                    EdoviaApiException apiError = toException(response);
                    if (attempt < maxRetries) {
                        if (apiError instanceof EdoviaRateLimitException) {
                            Duration wait = ((EdoviaRateLimitException) apiError).retryAfter();
                            if (wait.compareTo(maxRetryAfter) <= 0) {
                                return retry(request, attempt, wait.isZero() ? backoffFor(attempt) : wait, "rate limited");
                            }
                        } else if (status == 500 || status == 502 || status == 503 || status == 504) {
                            return retry(request, attempt, backoffFor(attempt), "HTTP " + status);
                        }
                    }
                    return Compat.<Object>failedFuture(apiError);
                })
                .thenCompose(future -> future);
    }

    private CompletableFuture<Object> retry(Http.Request request, int attempt, Duration delay, String reason) {
        // Never log headers: they hold the key.
        Log.debug(() -> "Edovia " + request.method + " " + request.uri.getPath()
                + " failed (" + reason + "), retry " + (attempt + 1) + " of " + maxRetries + " in " + delay.toMillis() + " ms");
        CompletableFuture<Void> waited = new CompletableFuture<>();
        Timer.after(delay.toMillis(), () -> waited.complete(null));
        return waited.thenCompose(ignored -> attempt(request, attempt + 1));
    }

    private Duration backoffFor(int attempt) {
        long base = backoff.toMillis() << Math.min(attempt, 10);
        long capped = Math.min(base, MAX_BACKOFF.toMillis());
        long jitter = capped <= 0 ? 0 : ThreadLocalRandom.current().nextLong(capped / 5 + 1);
        return Duration.ofMillis(capped + jitter);
    }

    private static Object parseData(Http.Response response) {
        String body = response.body;
        if (body == null || Compat.isBlank(body)) {
            return null;
        }
        Object parsed;
        try {
            parsed = Json.parse(body);
        } catch (IllegalArgumentException e) {
            throw new EdoviaException("Edovia sent a response that isn't valid JSON (HTTP " + response.status + ")", e);
        }
        if (parsed instanceof Map) {
            return ((Map<?, ?>) parsed).get("data");
        }
        return parsed;
    }

    private static EdoviaApiException toException(Http.Response response) {
        int status = response.status;
        String code = status >= 500 ? EdoviaApiException.SERVER_ERROR : "http_error";
        String message = "HTTP " + status;
        Map<String, List<String>> details = Collections.emptyMap();

        try {
            Object parsed = response.body == null ? null : Json.parse(response.body);
            if (parsed instanceof Map && ((Map<?, ?>) parsed).get("error") instanceof Map) {
                Map<?, ?> error = (Map<?, ?>) ((Map<?, ?>) parsed).get("error");
                if (error.get("code") instanceof String) {
                    code = (String) error.get("code");
                }
                if (error.get("message") instanceof String) {
                    message = (String) error.get("message");
                }
                if (error.get("details") instanceof Map) {
                    details = toDetails((Map<?, ?>) error.get("details"));
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Not JSON (for example a proxy's HTML error page): keep the generic message.
        }

        if (status == 429) {
            return new EdoviaRateLimitException(code, message, details, retryAfter(response));
        }
        if (status == 401 || status == 403) {
            return new EdoviaAuthException(status, code, message, details);
        }
        return new EdoviaApiException(status, code, message, details);
    }

    private static Map<String, List<String>> toDetails(Map<?, ?> raw) {
        Map<String, List<String>> details = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            List<String> messages = new ArrayList<>();
            if (entry.getValue() instanceof List) {
                for (Object item : (List<?>) entry.getValue()) {
                    messages.add(String.valueOf(item));
                }
            } else if (entry.getValue() != null) {
                messages.add(String.valueOf(entry.getValue()));
            }
            details.put(String.valueOf(entry.getKey()), Collections.unmodifiableList(messages));
        }
        return details;
    }

    private static Duration retryAfter(Http.Response response) {
        if (response.retryAfter == null) {
            return Duration.ZERO;
        }
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(response.retryAfter.trim())));
        } catch (NumberFormatException e) {
            return Duration.ZERO;
        }
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();
        return message == null || Compat.isBlank(message) ? error.getClass().getSimpleName() : message;
    }
}
