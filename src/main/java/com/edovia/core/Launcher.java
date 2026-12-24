package com.edovia.core;

import com.edovia.core.internal.Compat;
import com.edovia.core.internal.Json;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * The calls a launcher makes. They need no API key, so get this from
 * {@link EdoviaClient#createPublic()}: a launcher must never contain a server's key.
 *
 * <pre>{@code
 * EdoviaClient edovia = EdoviaClient.createPublic();
 * TrustedKey key = TrustedKey.of(EDOVIA_PUBLIC_KEY);   // built into the launcher
 *
 * LauncherInfo info = edovia.launcher().info(SERVER_ID);
 * LauncherClient client = info.defaultClient();
 * ClientManifest manifest = edovia.launcher().manifest(SERVER_ID, client.id(), key);
 * new ClientInstaller(gameFolder).install(manifest, progress -> bar.set(progress.fraction()));
 * }</pre>
 */
public final class Launcher {

    /** The manifest format this library understands. */
    public static final int MANIFEST_FORMAT = 1;

    private static final Pattern ID = Pattern.compile("[0-9A-Za-z]{26}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private final EdoviaClient client;

    Launcher(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Returns what the launcher shows: the server, its look, its clients and news.
     *
     * @param serverId the server's public ID (a ULID)
     * @return the launcher info
     * @throws EdoviaApiException with {@link EdoviaApiException#NOT_FOUND} if there is no such server
     * @throws EdoviaException if the call failed
     */
    public LauncherInfo info(String serverId) {
        return EdoviaClient.await(infoAsync(serverId));
    }

    /**
     * Async form of {@link #info(String)}.
     *
     * @param serverId the server's public ID
     * @return a future with the launcher info
     * @throws IllegalArgumentException if the ID isn't a ULID
     */
    public CompletableFuture<LauncherInfo> infoAsync(String serverId) {
        String id = checkId(serverId, "server");
        return client.callback(client.transport().request("GET", "/servers/" + id + "/launcher", null, false)
                .thenApply(data -> toInfo(EdoviaClient.asMap(data))));
    }

    /**
     * Fetches a client's manifest and checks it: the signature against {@code trustedKey}, that it
     * is for this server and client, and that every path stays inside the client folder.
     *
     * @param serverId the server's public ID
     * @param clientId the client's {@link LauncherClient#id() ID}
     * @param trustedKey the key built into the launcher
     * @return the checked manifest
     * @throws EdoviaManifestException if any check fails; install nothing then
     * @throws EdoviaApiException with {@link EdoviaApiException#NOT_FOUND} if the client isn't available
     * @throws EdoviaException if the call failed
     */
    public ClientManifest manifest(String serverId, String clientId, TrustedKey trustedKey) {
        return EdoviaClient.await(manifestAsync(serverId, clientId, trustedKey));
    }

    /**
     * Async form of {@link #manifest(String, String, TrustedKey)}.
     *
     * @param serverId the server's public ID
     * @param clientId the client's ID
     * @param trustedKey the key built into the launcher
     * @return a future with the checked manifest
     * @throws IllegalArgumentException if an ID isn't a ULID
     */
    public CompletableFuture<ClientManifest> manifestAsync(String serverId, String clientId, TrustedKey trustedKey) {
        String server = checkId(serverId, "server");
        String gameClient = checkId(clientId, "client");
        Objects.requireNonNull(trustedKey, "trustedKey");
        return client.callback(client.transport().request("GET", "/servers/" + server + "/clients/" + gameClient + "/manifest", null, false)
                .thenApply(data -> verify(EdoviaClient.asMap(data), trustedKey, server, gameClient)));
    }

    static ClientManifest verify(Map<?, ?> envelope, TrustedKey key, String serverId, String clientId) {
        if (!"ed25519".equals(envelope.get("alg"))) {
            throw new EdoviaManifestException("Unsupported manifest signature: " + envelope.get("alg"));
        }
        if (!(envelope.get("payload") instanceof String) || !(envelope.get("signature") instanceof String)) {
            throw new EdoviaManifestException("The manifest isn't signed");
        }
        String payload = (String) envelope.get("payload");
        byte[] signature;
        byte[] json;
        try {
            signature = Base64.getDecoder().decode((String) envelope.get("signature"));
            json = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw new EdoviaManifestException("The manifest isn't valid base64");
        }
        // The signature covers the payload string exactly as received.
        if (!key.verifies(payload.getBytes(StandardCharsets.US_ASCII), signature)) {
            throw new EdoviaManifestException("The manifest's signature doesn't match the trusted key");
        }

        Object parsed;
        try {
            parsed = Json.parse(new String(json, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new EdoviaManifestException("The manifest isn't valid JSON");
        }
        Map<?, ?> m = EdoviaClient.asMap(parsed);

        if (!(m.get("format") instanceof Number) || ((Number) m.get("format")).intValue() != MANIFEST_FORMAT) {
            throw new EdoviaManifestException("Unsupported manifest format " + m.get("format") + "; update the launcher");
        }
        if (!serverId.equals(m.get("server")) || !clientId.equals(m.get("client"))) {
            // A valid manifest for another server or client, replayed: refuse it.
            throw new EdoviaManifestException("The manifest is for a different server or client");
        }

        String mainFile = EdoviaClient.string(m, "main_file");
        if (!ClientPaths.isSafe(mainFile)) {
            throw new EdoviaManifestException("Unsafe main file: " + mainFile);
        }

        List<String> javaArgs = new ArrayList<>();
        if (m.get("java_args") instanceof List) {
            for (Object arg : (List<?>) m.get("java_args")) {
                if (!(arg instanceof String) || !ClientPaths.isAllowedJavaArg((String) arg)) {
                    throw new EdoviaManifestException("Java option not allowed: " + arg);
                }
                javaArgs.add((String) arg);
            }
        }

        List<ManifestFile> files = new ArrayList<>();
        boolean hasMain = false;
        if (m.get("files") instanceof List) {
            for (Object entry : (List<?>) m.get("files")) {
                Map<?, ?> f = EdoviaClient.asMap(entry);
                String path = EdoviaClient.string(f, "path");
                String sha = EdoviaClient.string(f, "sha256");
                String url = EdoviaClient.string(f, "url");
                long size = f.get("size") instanceof Number ? ((Number) f.get("size")).longValue() : -1;
                if (!ClientPaths.isSafe(path)) {
                    throw new EdoviaManifestException("Unsafe file path: " + path);
                }
                if (sha == null || !SHA256.matcher(sha).matches() || size < 0) {
                    throw new EdoviaManifestException("Bad hash or size for " + path);
                }
                if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
                    throw new EdoviaManifestException("Bad download link for " + path);
                }
                hasMain |= path.equals(mainFile);
                files.add(new ManifestFile(path, size, sha, url));
            }
        }
        if (!hasMain) {
            throw new EdoviaManifestException("The manifest doesn't include its main file");
        }

        return new ClientManifest(serverId, clientId,
                EdoviaClient.string(m, "name"), EdoviaClient.string(m, "version"), EdoviaClient.string(m, "version_id"),
                EdoviaClient.instant(m, "published_at"), mainFile, javaArgs, files,
                EdoviaClient.instant(m, "issued_at"), EdoviaClient.instant(m, "expires_at"));
    }

    private static String checkId(String id, String what) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("A " + what + " ID is a 26-character ULID");
        }
        return id.toLowerCase();
    }

    static LauncherInfo toInfo(Map<?, ?> data) {
        Map<?, ?> server = data.get("server") instanceof Map ? (Map<?, ?>) data.get("server") : Collections.emptyMap();
        Map<?, ?> b = data.get("branding") instanceof Map ? (Map<?, ?>) data.get("branding") : Collections.emptyMap();
        Object status = server.get("status");

        LauncherBranding branding = new LauncherBranding(
                orDefault(EdoviaClient.string(b, "template"), "full"),
                orDefault(EdoviaClient.string(b, "theme"), "gaming".equals(EdoviaClient.string(b, "template")) ? "arena" : "nightfall"),
                orDefault(EdoviaClient.string(b, "title"), EdoviaClient.string(server, "name")),
                EdoviaClient.string(b, "tagline"),
                orDefault(EdoviaClient.string(b, "accent"), "#8b5cf6"),
                EdoviaClient.string(b, "logo_url"),
                EdoviaClient.string(b, "background_url"),
                EdoviaClient.string(b, "icon_url"),
                !Boolean.FALSE.equals(b.get("show_news")),
                !Boolean.FALSE.equals(b.get("show_status")));

        List<LauncherClient> clients = new ArrayList<>();
        if (data.get("clients") instanceof List) {
            for (Object entry : (List<?>) data.get("clients")) {
                Map<?, ?> c = EdoviaClient.asMap(entry);
                clients.add(new LauncherClient(
                        EdoviaClient.string(c, "id"), EdoviaClient.string(c, "name"), EdoviaClient.string(c, "description"),
                        Boolean.TRUE.equals(c.get("default")), EdoviaClient.string(c, "version"), EdoviaClient.string(c, "version_id"),
                        EdoviaClient.string(c, "notes"), EdoviaClient.instant(c, "published_at"),
                        c.get("size") instanceof Number ? ((Number) c.get("size")).longValue() : 0L));
            }
        }

        List<NewsItem> news = new ArrayList<>();
        if (data.get("news") instanceof List) {
            for (Object entry : (List<?>) data.get("news")) {
                Map<?, ?> n = EdoviaClient.asMap(entry);
                news.add(new NewsItem(EdoviaClient.string(n, "title"), EdoviaClient.string(n, "summary"),
                        EdoviaClient.string(n, "url"), Boolean.TRUE.equals(n.get("pinned")), EdoviaClient.instant(n, "published_at")));
            }
        }

        return new LauncherInfo(
                EdoviaClient.string(server, "id"), EdoviaClient.string(server, "name"), EdoviaClient.string(server, "description"),
                EdoviaClient.string(server, "website_url"),
                status instanceof Map ? EdoviaClient.toStatus((Map<?, ?>) status) : null,
                branding, clients, news);
    }

    private static String orDefault(String value, String fallback) {
        return value == null || Compat.isBlank(value) ? fallback : value;
    }
}
