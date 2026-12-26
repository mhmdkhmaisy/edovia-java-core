package com.edovia.core.internal;

import com.edovia.core.ConnectionFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sends requests on background threads with Java's {@link HttpURLConnection}, the only HTTP client
 * every version from Java 8 on has. At most {@value #MAX_CONCURRENT} run at a time and the rest
 * wait their turn, so a burst of calls doesn't start a burst of threads and connections.
 */
final class Http {

    private static final int MAX_CONCURRENT = 8;
    private static final AtomicInteger THREADS = new AtomicInteger();

    private final Connections connections;
    private final Executor threads;
    private final Queue<Runnable> waiting = new ArrayDeque<>();
    private int running;

    Http(ConnectionFactory factory) {
        this.connections = new Connections(factory);
        // Not capped here: a callback that makes a blocking call holds its thread while it needs
        // another one. Only requests on the network are capped. Idle threads end after 30 seconds.
        this.threads = new ThreadPoolExecutor(0, Integer.MAX_VALUE, 30, TimeUnit.SECONDS, new SynchronousQueue<>(), runnable -> {
            Thread thread = new Thread(runnable, "edovia-http-" + THREADS.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    /** A request. {@code body} may be {@code null}. */
    static final class Request {
        final String method;
        final URI uri;
        final Map<String, String> headers;
        final byte[] body;
        final Duration timeout;

        Request(String method, URI uri, Map<String, String> headers, byte[] body, Duration timeout) {
            this.method = method;
            this.uri = uri;
            this.headers = headers;
            this.body = body;
            this.timeout = timeout;
        }
    }

    /** A response, whatever its status. {@code retryAfter} may be {@code null}. */
    static final class Response {
        final int status;
        final String body;
        final String retryAfter;

        Response(int status, String body, String retryAfter) {
            this.status = status;
            this.body = body;
            this.retryAfter = retryAfter;
        }
    }

    /** Sends a request. The future completes on a background thread, never on the timer. */
    CompletableFuture<Response> send(Request request) {
        CompletableFuture<Response> result = new CompletableFuture<>();
        Runnable task = () -> new Exchange(request, result).run();
        synchronized (waiting) {
            if (running == MAX_CONCURRENT) {
                waiting.add(task);
                return result;
            }
            running++;
        }
        threads.execute(task);
        return result;
    }

    /** Lets the next waiting request go. */
    private void next() {
        Runnable task;
        synchronized (waiting) {
            task = waiting.poll();
            if (task == null) {
                running--;
                return;
            }
        }
        threads.execute(task);
    }

    private final class Exchange {

        private final Request request;
        private final CompletableFuture<Response> result;
        private final AtomicBoolean finished = new AtomicBoolean();
        private volatile HttpURLConnection connection;

        Exchange(Request request, CompletableFuture<Response> result) {
            this.request = request;
            this.result = result;
        }

        void run() {
            // Java's own timeouts only limit each wait, so a server that trickles bytes could keep
            // a request open forever. This one limits the whole request.
            Future<?> timeout = Timer.after(Math.max(1, request.timeout.toMillis()), () -> threads.execute(this::timeOut));
            Response response = null;
            Throwable failure = null;
            try {
                response = exchange();
            } catch (Throwable error) {
                failure = error;
            }
            timeout.cancel(false);
            if (finished.compareAndSet(false, true)) {
                next();
                if (failure != null) {
                    result.completeExceptionally(failure);
                } else {
                    result.complete(response);
                }
            }
        }

        private void timeOut() {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            next();
            HttpURLConnection open = connection;
            if (open != null) {
                // On its own thread: it can wait for the read it interrupts.
                threads.execute(open::disconnect);
            }
            result.completeExceptionally(new SocketTimeoutException("request timed out"));
        }

        private Response exchange() throws IOException {
            HttpURLConnection http = connections.open(request.uri, request.timeout, request.timeout);
            connection = http;
            http.setRequestMethod(request.method);
            request.headers.forEach(http::setRequestProperty);
            if (request.body != null || !"GET".equals(request.method)) {
                http.setDoOutput(true);
                try (OutputStream out = http.getOutputStream()) {
                    if (request.body != null) {
                        out.write(request.body);
                    }
                }
            }
            int status = http.getResponseCode();
            if (status < 0) {
                http.disconnect();
                throw new IOException("The server didn't answer with HTTP");
            }
            return new Response(status, read(http, status), http.getHeaderField("Retry-After"));
        }

        /** Reads the whole body, also of errors, so Java can use the connection again. */
        private String read(HttpURLConnection http, int status) throws IOException {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = status >= 400 ? http.getErrorStream() : http.getInputStream()) {
                if (in != null) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        body.write(buffer, 0, count);
                    }
                    Connections.checkComplete(http, body.size());
                }
            }
            return new String(body.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
