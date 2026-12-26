package com.edovia.core;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How calls behave on the network: TLS, proxies, redirects, timeouts, cut connections and bursts. */
class ConnectionsTest {

    private static final String STATUS = "{\"data\":" + FakeEdovia.STATUS_JSON + "}";

    private final List<AutoCloseable> open = new ArrayList<>();
    private final ExecutorService serverThreads = Executors.newCachedThreadPool();
    private FakeEdovia api;

    @TempDir
    Path dir;

    @BeforeEach
    void start() throws IOException {
        api = new FakeEdovia();
    }

    @AfterEach
    void stop() throws Exception {
        api.close();
        for (AutoCloseable closeable : open) {
            closeable.close();
        }
        serverThreads.shutdownNow();
    }

    // ---------------------------------------------------------------- TLS

    @Test
    void certificateChecksCantBeSwitchedOffForTheWholeJvm() throws Exception {
        HttpsServer server = httpsServer();
        SSLSocketFactory tlsBefore = HttpsURLConnection.getDefaultSSLSocketFactory();
        HostnameVerifier hostsBefore = HttpsURLConnection.getDefaultHostnameVerifier();
        try {
            // What a lot of old code pastes in.
            SSLContext trustAll = SSLContext.getInstance("TLS");
            trustAll.init(null, new TrustManager[] {new TrustEverything()}, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(trustAll.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((host, session) -> true);

            // A certificate nobody trusts.
            EdoviaClient plain = https(server, "localhost").build();
            assertTrue(assertThrows(EdoviaException.class, () -> plain.heartbeat(1)).getMessage().startsWith("Couldn't reach Edovia"));

            // A trusted certificate, for another host.
            SSLSocketFactory trusted = trustingTheTestCertificate();
            EdoviaClient wrongHost = https(server, "127.0.0.1").connectionFactory(url -> withTls(url, trusted)).build();
            assertThrows(EdoviaException.class, () -> wrongHost.heartbeat(1));

            // Your own trust settings on the connection do count.
            EdoviaClient own = https(server, "localhost").connectionFactory(url -> withTls(url, trusted)).build();
            assertEquals(42, own.heartbeat(1).onlinePlayers());
        } finally {
            HttpsURLConnection.setDefaultSSLSocketFactory(tlsBefore);
            HttpsURLConnection.setDefaultHostnameVerifier(hostsBefore);
        }
    }

    private static HttpURLConnection withTls(java.net.URL url, SSLSocketFactory tls) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setSSLSocketFactory(tls);
        return connection;
    }

    private static EdoviaClient.Builder https(HttpsServer server, String host) {
        return EdoviaClient.builder().baseUrl("https://" + host + ":" + server.getAddress().getPort())
                .serverKey(FakeEdovia.KEY).maxRetries(0);
    }

    private static KeyStore testCertificate() throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = ConnectionsTest.class.getResourceAsStream("/localhost.p12")) {
            store.load(in, "changeit".toCharArray());
        }
        return store;
    }

    private static SSLSocketFactory trustingTheTestCertificate() throws Exception {
        KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
        trusted.load(null, null);
        trusted.setCertificateEntry("test", testCertificate().getCertificate("test"));
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trusted);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context.getSocketFactory();
    }

    private HttpsServer httpsServer() throws Exception {
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(testCertificate(), "changeit".toCharArray());
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), null, null);
        HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context));
        server.setExecutor(serverThreads);
        server.createContext("/", exchange -> {
            FakeEdovia.readAll(exchange.getRequestBody());
            byte[] body = STATUS.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        open.add(() -> server.stop(0));
        return server;
    }

    private static final class TrustEverything implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    // ---------------------------------------------------------------- Proxies and redirects

    @Test
    void callsCanGoThroughAProxy() throws Exception {
        api.reply(200, STATUS);
        // To a plain HTTP proxy the request looks the same, only with the whole URL in it.
        Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", Integer.parseInt(api.url().replaceAll(".*:", ""))));
        EdoviaClient edovia = EdoviaClient.builder().baseUrl("http://edovia.invalid").serverKey(FakeEdovia.KEY)
                .connectionFactory(url -> (HttpURLConnection) url.openConnection(proxy)).build();

        assertEquals(42, edovia.heartbeat(1).onlinePlayers());
        assertEquals("edovia.invalid", api.requests.get(0).header("Host"));
    }

    @Test
    void theKeyIsNeverSentAlongARedirect() throws Exception {
        FakeEdovia elsewhere = new FakeEdovia();
        open.add(elsewhere);
        elsewhere.always(200, FakeEdovia.SERVER_JSON);
        api.reply(302, "", FakeEdovia.map("Location", elsewhere.url() + "/api/v1/server"));

        EdoviaApiException e = assertThrows(EdoviaApiException.class, () -> api.client().serverKey(FakeEdovia.KEY).build().server());
        assertEquals(302, e.statusCode());
        assertTrue(elsewhere.requests.isEmpty());
    }

    @Test
    void keysWithStrayCharactersAreRefusedWithoutEchoingThem() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EdoviaClient.create("edv_abc\ndef"));
        assertFalse(e.getMessage().contains("abc"));
    }

    // ---------------------------------------------------------------- Slow and cut connections

    @Test
    void aServerThatTricklesBytesStillTimesOut() throws Exception {
        String url = rawServer((socket, number) -> {
            OutputStream out = socket.getOutputStream();
            out.write("HTTP/1.1 200 OK\r\nContent-Length: 100000\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            for (int i = 0; i < 300; i++) {
                out.write(' ');
                out.flush();
                Thread.sleep(50);
            }
        });
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY).maxRetries(0)
                .timeout(Duration.ofMillis(400)).build();

        long start = System.nanoTime();
        EdoviaException e = assertThrows(EdoviaException.class, () -> edovia.heartbeat(1));
        assertTrue(e.getMessage().contains("timed out"), e.getMessage());
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5));
    }

    @Test
    void aReplyCutShortIsRetried() throws Exception {
        String url = rawServer((socket, number) -> {
            String half = number == 1 ? STATUS.substring(0, 20) : STATUS;
            socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: " + STATUS.length() + "\r\n\r\n" + half)
                    .getBytes(StandardCharsets.US_ASCII));
        });
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY).retryBackoff(Duration.ofMillis(5)).build();

        assertEquals(42, edovia.heartbeat(1).onlinePlayers());
    }

    @Test
    void aDownloadCutShortIsTriedAgainAndRedirectsAreFollowed() throws Exception {
        byte[] jar = FakeEdovia.repeat("jar!", 50_000).getBytes(StandardCharsets.US_ASCII);
        AtomicInteger requests = new AtomicInteger();
        String url = rawServer((socket, number) -> {
            requests.incrementAndGet();
            OutputStream out = socket.getOutputStream();
            if (number % 2 == 1) {
                out.write("HTTP/1.1 302 Found\r\nLocation: /real\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return;
            }
            out.write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: " + jar.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(jar, 0, number == 2 ? jar.length / 2 : jar.length);
        });
        String hash = com.edovia.core.internal.Compat.hex(MessageDigest.getInstance("SHA-256").digest(jar));
        ClientManifest manifest = new ClientManifest("s", "c", "Main", "1.0", "v1", null, "client.jar", null,
                Collections.singletonList(new ManifestFile("client.jar", jar.length, hash, url + "/client.jar")), null, null);

        InstallResult result = new ClientInstaller(dir).install(manifest, null);

        assertEquals(1, result.downloaded());
        assertEquals(jar.length, Files.size(dir.resolve("client.jar")));
        assertEquals(4, requests.get());
    }

    // ---------------------------------------------------------------- Bursts

    @Test
    void aBurstOfCallsSharesAFewConnections() throws Exception {
        AtomicInteger now = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        String url = slowServer(20, now, most);
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY).build();

        List<CompletableFuture<ServerStatus>> calls = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            calls.add(edovia.heartbeatAsync(i));
        }
        for (CompletableFuture<ServerStatus> call : calls) {
            assertEquals(42, call.get(30, TimeUnit.SECONDS).onlinePlayers());
        }
        assertTrue(most.get() > 1 && most.get() <= 8, "at once: " + most.get());
    }

    @Test
    void callbacksCanMakeBlockingCalls() throws Exception {
        String url = slowServer(5, new AtomicInteger(), new AtomicInteger());
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY).build();

        List<CompletableFuture<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            calls.add(edovia.heartbeatAsync(i).thenApply(status -> edovia.heartbeat(1).onlinePlayers()));
        }
        for (CompletableFuture<Integer> call : calls) {
            assertEquals(42, call.get(30, TimeUnit.SECONDS));
        }
    }

    @Test
    void theGameThreadNeverWaitsForAnAsyncCall() throws Exception {
        String url = slowServer(500, new AtomicInteger(), new AtomicInteger());
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(url).serverKey(FakeEdovia.KEY).build();
        edovia.players().loginAsync(1, "warm up");

        long start = System.nanoTime();
        for (int i = 0; i < 50; i++) {
            edovia.players().loginAsync(i, "Player " + i);
        }
        assertTrue(System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(250));
    }

    // ---------------------------------------------------------------- Logging

    @Test
    void failuresAreLoggedUnderTheLibrarysName() throws Exception {
        List<String> messages = new CopyOnWriteArrayList<>();
        Logger logger = Logger.getLogger("com.edovia.core");
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord entry) {
                messages.add(entry.getLevel() + " " + entry.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(handler);
        try {
            api.always(401, "{\"error\":{\"code\":\"unauthenticated\",\"message\":\"Invalid API key.\"}}");
            HeartbeatTask task = api.client().serverKey(FakeEdovia.KEY).build().startHeartbeats(() -> 1);
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (messages.isEmpty() && System.nanoTime() < until) {
                Thread.sleep(10);
            }
            task.stop();
            assertEquals("WARNING Edovia heartbeat failed: Invalid API key. (HTTP 401, unauthenticated)", messages.get(0));
        } finally {
            logger.removeHandler(handler);
        }
    }

    // ---------------------------------------------------------------- Servers

    private String slowServer(long millis, AtomicInteger now, AtomicInteger most) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverThreads);
        server.createContext("/", exchange -> {
            most.accumulateAndGet(now.incrementAndGet(), Math::max);
            try {
                FakeEdovia.readAll(exchange.getRequestBody());
                Thread.sleep(millis);
            } catch (InterruptedException ignored) {
                // The test is over.
            }
            now.decrementAndGet();
            byte[] body = STATUS.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        open.add(() -> server.stop(0));
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private interface Answer {
        void to(Socket socket, int number) throws Exception;
    }

    /** Answers each connection once, byte by byte as told. */
    private String rawServer(Answer answer) throws IOException {
        ServerSocket server = new ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"));
        open.add(server);
        serverThreads.execute(() -> {
            for (int number = 1; !server.isClosed(); number++) {
                try {
                    Socket socket = server.accept();
                    int n = number;
                    serverThreads.execute(() -> {
                        try (Socket s = socket) {
                            readRequest(s.getInputStream());
                            answer.to(s, n);
                        } catch (Exception ignored) {
                            // The client hung up, as some tests want.
                        }
                    });
                } catch (IOException closed) {
                    return;
                }
            }
        });
        return "http://127.0.0.1:" + server.getLocalPort();
    }

    private static void readRequest(InputStream in) throws IOException {
        StringBuilder head = new StringBuilder();
        while (head.indexOf("\r\n\r\n") < 0) {
            int b = in.read();
            if (b < 0) {
                return;
            }
            head.append((char) b);
        }
        java.util.regex.Matcher length = java.util.regex.Pattern.compile("(?i)content-length: (\\d+)").matcher(head);
        for (int left = length.find() ? Integer.parseInt(length.group(1)) : 0; left > 0; left--) {
            in.read();
        }
    }
}
