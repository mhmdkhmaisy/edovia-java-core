package com.edovia.core;

import com.edovia.core.internal.Compat;
import com.sun.net.httpserver.HttpServer;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LauncherTest {

    private static final String SERVER = "01m9tn7kdztthj0zpnt5z3af5g";
    private static final String CLIENT = "01m9v4zmrgnnk7dx0zh27r1paw";

    private FakeEdovia api;
    private HttpServer files;
    private final Map<String, byte[]> served = new ConcurrentHashMap<>();
    private final AtomicInteger downloads = new AtomicInteger();
    private Ed25519PrivateKeyParameters key;
    private TrustedKey trusted;

    @TempDir
    Path dir;

    @BeforeEach
    void start() throws Exception {
        api = new FakeEdovia();
        files = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        files.createContext("/", exchange -> {
            byte[] body = served.get(exchange.getRequestURI().getPath());
            downloads.incrementAndGet();
            exchange.sendResponseHeaders(body == null ? 404 : 200, body == null ? -1 : body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                if (body != null) {
                    out.write(body);
                }
            }
        });
        files.start();
        key = new Ed25519PrivateKeyParameters(new SecureRandom());
        trusted = TrustedKey.of(Base64.getEncoder().encodeToString(key.generatePublicKey().getEncoded()));
    }

    @AfterEach
    void stop() {
        api.close();
        files.stop(0);
    }

    private String fileUrl(String path) {
        return "http://127.0.0.1:" + files.getAddress().getPort() + "/" + path;
    }

    private static String sha(byte[] bytes) throws Exception {
        return Compat.hex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static void write(Path file, String text) throws IOException {
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    /** Serves files and returns a signed manifest envelope for them. */
    private String envelope(String versionId, Map<String, String> contents, String server, String client, String mainFile) throws Exception {
        List<String> entries = new ArrayList<>();
        for (Map.Entry<String, String> e : contents.entrySet()) {
            byte[] bytes = e.getValue().getBytes(StandardCharsets.UTF_8);
            served.put("/" + versionId + "/" + e.getKey(), bytes);
            entries.add("{\"path\":\"" + e.getKey() + "\",\"size\":" + bytes.length + ",\"sha256\":\"" + sha(bytes)
                    + "\",\"url\":\"" + fileUrl(versionId + "/" + e.getKey()) + "\"}");
        }
        String json = "{\"format\":1,\"server\":\"" + server + "\",\"client\":\"" + client + "\",\"name\":\"Main client\","
                + "\"version\":\"1.0\",\"version_id\":\"" + versionId + "\",\"published_at\":\"2026-12-14T18:00:00+00:00\","
                + "\"main_file\":\"" + mainFile + "\",\"java_args\":[\"-Xmx1G\"],\"files\":[" + String.join(",", entries) + "],"
                + "\"issued_at\":\"2026-12-14T18:00:00+00:00\",\"expires_at\":\"2026-12-15T00:00:00+00:00\"}";
        String payload = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        byte[] signed = payload.getBytes(StandardCharsets.US_ASCII);
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, key);
        signer.update(signed, 0, signed.length);
        String signature = Base64.getEncoder().encodeToString(signer.generateSignature());
        return "{\"data\":{\"alg\":\"ed25519\",\"key_id\":\"abc\",\"payload\":\"" + payload + "\",\"signature\":\"" + signature + "\"}}";
    }

    private ClientManifest manifest(String versionId, Map<String, String> contents) throws Exception {
        api.reply(200, envelope(versionId, contents, SERVER, CLIENT, "client.jar"));
        return EdoviaClient.builder().baseUrl(api.url()).build().launcher().manifest(SERVER, CLIENT, trusted);
    }

    @Test
    void infoMapsTheServerLookClientsAndNews() {
        api.reply(200, "{\"data\":{\"server\":{\"id\":\"" + SERVER + "\",\"name\":\"Shadow Realm\",\"description\":null,"
                + "\"website_url\":\"https://shadow-realm.edovia.com\",\"status\":" + FakeEdovia.STATUS_JSON + "},"
                + "\"branding\":{\"template\":\"gaming\",\"title\":\"Realm\",\"tagline\":null,\"accent\":\"#ff0055\","
                + "\"logo_url\":\"https://x/logo.png\",\"background_url\":null,\"icon_url\":null,\"show_news\":false,\"show_status\":true},"
                + "\"clients\":[{\"id\":\"" + CLIENT + "\",\"name\":\"Main\",\"description\":null,\"default\":true,\"version\":\"1.0\","
                + "\"version_id\":\"v1\",\"notes\":\"First\",\"published_at\":\"2026-12-14T18:00:00+00:00\",\"size\":123}],"
                + "\"news\":[{\"title\":\"Update\",\"summary\":\"New boss\",\"url\":\"https://x/news/update\",\"pinned\":false,"
                + "\"published_at\":\"2026-12-14T18:00:00+00:00\"}]}}");

        LauncherInfo info = EdoviaClient.builder().baseUrl(api.url()).build().launcher().info(SERVER.toUpperCase());

        assertEquals("/api/v1/servers/" + SERVER + "/launcher", api.requests.get(0).path());
        assertNull(api.requests.get(0).header("Authorization"));
        assertEquals("Shadow Realm", info.name());
        assertEquals(42, info.status().onlinePlayers());
        assertEquals("gaming", info.branding().template());
        assertEquals("arena", info.branding().theme(), "an older Edovia without a theme maps gaming to Arena");
        assertFalse(info.branding().compact());
        assertEquals("#ff0055", info.branding().accent());
        assertFalse(info.branding().showNews());
        assertEquals(CLIENT, info.defaultClient().id());
        assertEquals(123, info.clients().get(0).size());
        assertEquals("Update", info.news().get(0).title());
    }

    @Test
    void infoReadsTheWebsiteThemeAndLayout() {
        api.reply(200, "{\"data\":{\"server\":{\"id\":\"" + SERVER + "\",\"name\":\"Realm\",\"status\":null},"
                + "\"branding\":{\"template\":\"compact\",\"theme\":\"daybreak\",\"title\":\"Realm\"},\"clients\":[],\"news\":[]}}");

        LauncherBranding b = EdoviaClient.builder().baseUrl(api.url()).build().launcher().info(SERVER).branding();

        assertEquals("daybreak", b.theme());
        assertTrue(b.compact());
        assertEquals("#8b5cf6", b.accent());
    }

    @Test
    void aSignedManifestIsAccepted() throws Exception {
        ClientManifest m = manifest("v1", FakeEdovia.map("client.jar", "jar", "cache/a.dat", "data"));

        assertEquals(SERVER, m.serverId());
        assertEquals("client.jar", m.mainFile());
        assertEquals(Arrays.asList("-Xmx1G"), m.javaArgs());
        assertEquals(7, m.totalSize());
        assertEquals("/api/v1/servers/" + SERVER + "/clients/" + CLIENT + "/manifest", api.requests.get(0).path());
    }

    @Test
    void tamperedOrForeignManifestsAreRefused() throws Exception {
        EdoviaClient edovia = EdoviaClient.builder().baseUrl(api.url()).build();
        String good = envelope("v1", FakeEdovia.map("client.jar", "jar"), SERVER, CLIENT, "client.jar");

        // Another key.
        api.reply(200, good);
        TrustedKey other = TrustedKey.of(Base64.getEncoder().encodeToString(new byte[32]));
        assertThrows(EdoviaManifestException.class, () -> edovia.launcher().manifest(SERVER, CLIENT, other));

        // A changed payload.
        String payload = good.replaceAll(".*\"payload\":\"([^\"]+)\".*", "$1");
        String json = new String(Base64.getDecoder().decode(payload), StandardCharsets.UTF_8).replace("\"1.0\"", "\"6.6\"");
        api.reply(200, good.replace(payload, Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8))));
        assertThrows(EdoviaManifestException.class, () -> edovia.launcher().manifest(SERVER, CLIENT, trusted));

        // A valid manifest for another client, replayed.
        api.reply(200, envelope("v1", FakeEdovia.map("client.jar", "jar"), SERVER, "01m9v3g4s9b29kw8jwxbty9yn5", "client.jar"));
        assertThrows(EdoviaManifestException.class, () -> edovia.launcher().manifest(SERVER, CLIENT, trusted));

        // Signed, but a path that escapes the folder.
        api.reply(200, envelope("v1", FakeEdovia.map("client.jar", "jar", "../evil.jar", "x"), SERVER, CLIENT, "client.jar"));
        assertThrows(EdoviaManifestException.class, () -> edovia.launcher().manifest(SERVER, CLIENT, trusted));
    }

    @Test
    void installDownloadsChecksAndSkipsUnchangedFiles() throws Exception {
        ClientManifest v1 = manifest("v1", FakeEdovia.map("client.jar", "jar one", "cache/a.dat", "data", "old.txt", "gone soon"));
        ClientInstaller installer = new ClientInstaller(dir);
        List<InstallProgress> seen = new ArrayList<>();
        write(dir.resolve("settings.ini"), "player file");

        assertFalse(installer.isUpToDate(v1));
        InstallResult first = installer.install(v1, seen::add);

        assertEquals(3, first.downloaded());
        assertEquals("jar one", read(dir.resolve("client.jar")));
        assertEquals("data", read(dir.resolve("cache/a.dat")));
        assertEquals(1.0, seen.get(seen.size() - 1).fraction());
        assertTrue(installer.isUpToDate(v1));
        assertEquals("v1", installer.installedVersionId());

        ClientManifest v2 = manifest("v2", FakeEdovia.map("client.jar", "jar two", "cache/a.dat", "data"));
        int before = downloads.get();
        InstallResult second = installer.install(v2, null);

        assertEquals(1, second.downloaded());
        assertEquals(1, second.unchanged());
        assertEquals(1, second.removed());
        assertEquals(before + 1, downloads.get());
        assertEquals("jar two", read(dir.resolve("client.jar")));
        assertFalse(Files.exists(dir.resolve("old.txt")));
        assertEquals("player file", read(dir.resolve("settings.ini")));
    }

    @Test
    void aChangedLocalFileIsRepaired() throws Exception {
        ClientManifest m = manifest("v1", FakeEdovia.map("client.jar", "original"));
        ClientInstaller installer = new ClientInstaller(dir);
        installer.install(m, null);

        write(dir.resolve("client.jar"), "modified");
        Files.setLastModifiedTime(dir.resolve("client.jar"), java.nio.file.attribute.FileTime.fromMillis(1000));
        InstallResult result = installer.install(m, null);

        assertEquals(1, result.downloaded());
        assertEquals("original", read(dir.resolve("client.jar")));
    }

    @Test
    void aDownloadThatDoesNotMatchIsNeverInstalled() throws Exception {
        ClientManifest m = manifest("v1", FakeEdovia.map("client.jar", "good"));
        served.put("/v1/client.jar", "evil".getBytes(StandardCharsets.UTF_8));

        assertThrows(EdoviaManifestException.class, () -> new ClientInstaller(dir).install(m, null));
        assertFalse(Files.exists(dir.resolve("client.jar")));
        assertFalse(Files.exists(dir.resolve("client.jar.edovia-part")));
    }

    @Test
    void theLaunchCommandUsesThisJavaAndTheMainFile() throws Exception {
        ClientManifest m = manifest("v1", FakeEdovia.map("client.jar", "jar"));
        List<String> command = new ClientInstaller(dir).launchCommand(m);

        assertTrue(command.get(0).contains("java"));
        assertEquals(Arrays.asList("-Xmx1G", "-jar", dir.toAbsolutePath().normalize().resolve("client.jar").toString()), command.subList(1, 4));
    }

    @Test
    void theLaunchCommandCanUseABundledJava() throws Exception {
        Path home = dir.resolve("runtime");
        String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "javaw.exe" : "java";
        Files.createDirectories(home.resolve("bin"));
        Path java = Files.createFile(home.resolve("bin").resolve(exe));
        java.toFile().setExecutable(true);

        ClientManifest m = manifest("v1", FakeEdovia.map("client.jar", "jar"));
        List<String> command = new ClientInstaller(dir.resolve("game")).javaHome(home).launchCommand(m);

        assertEquals(java.toAbsolutePath().normalize().toString(), command.get(0));
    }

    @Test
    void pathRulesMatchTheServer() {
        for (String ok : Arrays.asList("client.jar", "lib/a b.jar", "cache/main_file_cache.idx0")) {
            assertTrue(ClientPaths.isSafe(ok), ok);
        }
        for (String bad : Arrays.asList("../x", "/x", "a/../b", ".hidden", "a\\b", "C:/x", "", "a//b")) {
            assertFalse(ClientPaths.isSafe(bad), bad);
        }
        assertTrue(ClientPaths.isAllowedJavaArg("-Dsun.java2d.opengl=true"));
        assertFalse(ClientPaths.isAllowedJavaArg("-javaagent:evil.jar"));
        assertThrows(IllegalArgumentException.class, () -> TrustedKey.of("short"));
    }
}
