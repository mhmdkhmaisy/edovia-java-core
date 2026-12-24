package com.edovia.core;

import com.edovia.core.internal.Log;
import com.edovia.core.internal.Timer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Gives one claim's deliveries, at most once each: start them in Edovia, run the handler, report
 * the results. A started delivery never comes back by itself, so nothing has to be remembered here.
 */
final class Handout {

    private static final long FIRST_RESEND_SECONDS = 5;
    private static final long MAX_RESEND_SECONDS = 60;

    private final EdoviaClient client;
    private final String claim;
    private final List<Delivery> claimed;

    /**
     * @param claim the Idempotency-Key the deliveries were claimed with; Edovia only lets that claim start them
     */
    Handout(EdoviaClient client, String claim, List<Delivery> claimed) {
        this.client = client;
        this.claim = claim;
        this.claimed = claimed;
    }

    List<Delivery> claimed() {
        return claimed;
    }

    /** Asks Edovia which deliveries may be given now. If there's no answer, none are, and they go back to the queue. */
    CompletableFuture<List<Delivery>> start() {
        if (claimed.isEmpty()) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("claim", claim);
        body.put("ids", claimed.stream().map(Delivery::id).collect(Collectors.toList()));
        return client.transport().request("POST", "/deliveries/start", body, true)
                .thenApply(Deliveries::toList)
                .whenComplete((allowed, error) -> {
                    if (error != null) {
                        // Edovia may have started them, but nothing was given.
                        release(claimed, "Couldn't reach Edovia before giving it");
                    }
                });
    }

    /** Runs the handler for each delivery, on the calling thread. Never throws. */
    Results give(List<Delivery> allowed, DeliveryHandler handler, Consumer<Throwable> onError) {
        Results results = new Results();
        for (Delivery delivery : allowed) {
            DeliveryOutcome outcome;
            try {
                outcome = Objects.requireNonNull(handler.handle(delivery), "The delivery handler returned null");
            } catch (Throwable error) {
                // It may have given part of it: never hand it out again by itself.
                outcome = DeliveryOutcome.failed("Error in the game's delivery handler: " + error);
                onError.accept(error);
            }
            results.add(delivery, outcome);
        }
        return results;
    }

    /** Puts deliveries that were not given back in the queue. */
    void release(List<Delivery> deliveries, String reason) {
        Results results = new Results();
        for (Delivery delivery : deliveries) {
            results.add(delivery, DeliveryOutcome.retryLater(reason));
        }
        report(results);
    }

    /**
     * Sends the results. The future is the first try; if it fails, the results are sent again in
     * the background until Edovia has them.
     */
    CompletableFuture<Void> report(Results results) {
        if (results.entries.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("claim", claim);
        body.put("results", results.entries);
        return send(body, FIRST_RESEND_SECONDS);
    }

    private CompletableFuture<Void> send(Map<String, Object> body, long resendSeconds) {
        return client.transport().request("POST", "/deliveries/results", body, true)
                .<Void>thenApply(ignored -> null)
                .whenComplete((ignored, error) -> {
                    if (error != null && canResend(error)) {
                        Log.debug(() -> "Edovia didn't get the delivery results, sending them again in "
                                + resendSeconds + " s");
                        Timer.after(TimeUnit.SECONDS.toMillis(resendSeconds),
                                () -> send(body, Math.min(resendSeconds * 2, MAX_RESEND_SECONDS)));
                    }
                });
    }

    private static boolean canResend(Throwable error) {
        Throwable cause = Deliveries.unwrap(error);
        if (cause instanceof EdoviaApiException) {
            int status = ((EdoviaApiException) cause).statusCode();
            return status != 400 && status != 404 && status != 422;
        }
        return true;
    }

    /** What the handler did with each delivery. */
    static final class Results {

        private final List<Object> entries = new ArrayList<>();
        private int given;
        private int retryLater;
        private int failed;

        private void add(Delivery delivery, DeliveryOutcome outcome) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", delivery.id());
            switch (outcome.type()) {
                case DELIVERED:
                    given++;
                    entry.put("outcome", "delivered");
                    break;
                case RETRY_LATER:
                    retryLater++;
                    entry.put("outcome", "retry");
                    break;
                default:
                    failed++;
                    entry.put("outcome", "failed");
            }
            if (outcome.reason() != null) {
                entry.put("reason", outcome.reason());
            }
            entries.add(entry);
        }

        GiveResult summary() {
            return new GiveResult(given, retryLater, failed);
        }
    }
}
