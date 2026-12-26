package com.edovia.core;

import com.edovia.core.internal.Compat;
import com.edovia.core.internal.Connections;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Installs and updates a client in a folder from a checked {@link ClientManifest}, and starts it.
 * Only changed files are downloaded. Every download is checked against the manifest's size and
 * SHA-256 before it replaces anything, so a broken or tampered download never lands. Files from an
 * older version that aren't in the new one are removed, but only files this installer put there:
 * players' own files in the folder are left alone.
 *
 * <pre>{@code
 * ClientInstaller installer = new ClientInstaller(Paths.get(System.getProperty("user.home"), ".aragon", "main"));
 * if (!installer.isUpToDate(manifest)) {
 *     installer.install(manifest, p -> SwingUtilities.invokeLater(() -> bar.setValue((int) (p.fraction() * 100))));
 * }
 * installer.launch(manifest);
 * }</pre>
 *
 * <p>Calls block: run them off the UI thread.
 */
public final class ClientInstaller {

    private static final String STATE_DIR = ".edovia";
    private static final String STATE_FILE = "installed.properties";
    private static final int BUFFER = 64 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    /** The longest a download may stall, not the longest it may take. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

    private final Path folder;
    private final Connections connections;
    private boolean verifyAll;
    private Path javaHome;

    /**
     * Creates an installer for a folder, which is created if needed.
     *
     * @param folder where the client lives; one folder per client
     */
    public ClientInstaller(Path folder) {
        this(folder, new Connections(null));
    }

    /**
     * Creates an installer that opens connections your own way, for example through a proxy.
     *
     * @param folder where the client lives
     * @param connectionFactory opens each connection
     */
    public ClientInstaller(Path folder, ConnectionFactory connectionFactory) {
        this(folder, new Connections(Objects.requireNonNull(connectionFactory, "connectionFactory")));
    }

    private ClientInstaller(Path folder, Connections connections) {
        this.folder = Objects.requireNonNull(folder, "folder").toAbsolutePath().normalize();
        this.connections = connections;
    }

    /**
     * Re-hashes every file on the next install instead of trusting files the installer wrote
     * before. Slower; use it for a "Repair" button.
     *
     * @param verifyAll whether to hash every file
     * @return this installer
     */
    public ClientInstaller verifyAll(boolean verifyAll) {
        this.verifyAll = verifyAll;
        return this;
    }

    /**
     * Starts the client with the Java installed in this folder, for example one bundled with a
     * launcher, instead of the Java the caller runs on.
     *
     * @param javaHome a Java home folder (the one that holds {@code bin}), or {@code null} for the
     *     Java this runs on
     * @return this installer
     */
    public ClientInstaller javaHome(Path javaHome) {
        this.javaHome = javaHome == null ? null : javaHome.toAbsolutePath().normalize();
        return this;
    }

    /**
     * Returns the folder the client is installed in.
     *
     * @return the folder
     */
    public Path folder() {
        return folder;
    }

    /**
     * Returns the version ID installed last, or {@code null} if nothing is installed.
     *
     * @return the version ID, or {@code null}
     */
    public String installedVersionId() {
        return readState().getProperty("version_id");
    }

    /**
     * Quick check: is this version installed, with every file present at the right size? Doesn't
     * hash anything; {@link #install} does that for files that look changed.
     *
     * @param manifest the manifest to compare with
     * @return {@code true} if no download is needed
     */
    public boolean isUpToDate(ClientManifest manifest) {
        if (!manifest.versionId().equals(installedVersionId())) {
            return false;
        }
        for (ManifestFile file : manifest.files()) {
            Path target = resolve(file.path());
            try {
                if (!Files.isRegularFile(target) || Files.size(target) != file.size()) {
                    return false;
                }
            } catch (IOException e) {
                return false;
            }
        }
        return true;
    }

    /**
     * Brings the folder up to the manifest's version.
     *
     * @param manifest the checked manifest
     * @param progress called as files are checked and downloaded; may be {@code null}
     * @return what changed
     * @throws EdoviaManifestException if a download doesn't match its size or hash
     * @throws EdoviaException if a file can't be downloaded or written
     */
    public InstallResult install(ClientManifest manifest, Consumer<InstallProgress> progress) {
        Objects.requireNonNull(manifest, "manifest");
        Consumer<InstallProgress> report = progress == null ? p -> { } : progress;
        long total = manifest.totalSize();
        long done = 0;
        long downloadedBytes = 0;
        int downloaded = 0;
        int unchanged = 0;

        Properties state = readState();
        Map<String, String> written = new LinkedHashMap<>();

        try {
            Files.createDirectories(folder);
            for (ManifestFile file : manifest.files()) {
                Path target = resolve(file.path());
                report.accept(new InstallProgress(done, total, file.path(), false));

                if (isCurrent(target, file, state)) {
                    unchanged++;
                } else {
                    long before = done;
                    download(file, target, bytes -> report.accept(new InstallProgress(before + bytes, total, file.path(), true)));
                    downloaded++;
                    downloadedBytes += file.size();
                }
                done += file.size();
                written.put(file.path(), file.sha256() + ":" + file.size() + ":" + Files.getLastModifiedTime(target).toMillis());
            }

            int removed = removeLeftovers(state, written.keySet());
            writeState(manifest, written);
            report.accept(new InstallProgress(total, total, null, false));
            return new InstallResult(downloaded, unchanged, removed, downloadedBytes);
        } catch (IOException e) {
            throw new EdoviaException("Couldn't install " + manifest.name() + ": " + e.getMessage(), e);
        }
    }

    /**
     * Returns the command that starts the client: this Java (or the one set with
     * {@link #javaHome(Path)}), the client's options, then
     * {@code -jar} and its main file.
     *
     * @param manifest the installed version's manifest
     * @return the command, for {@link ProcessBuilder}
     */
    public List<String> launchCommand(ClientManifest manifest) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable(javaHome != null ? javaHome : Paths.get(System.getProperty("java.home"))));
        for (String arg : manifest.javaArgs()) {
            if (!ClientPaths.isAllowedJavaArg(arg)) {
                throw new EdoviaManifestException("Java option not allowed: " + arg);
            }
            command.add(arg);
        }
        command.add("-jar");
        command.add(resolve(manifest.mainFile()).toString());
        return command;
    }

    /**
     * Starts the client in its folder.
     *
     * @param manifest the installed version's manifest
     * @return the client's process
     * @throws IOException if it couldn't be started
     * @throws IllegalStateException if the main file isn't installed
     */
    public Process launch(ClientManifest manifest) throws IOException {
        if (!Files.isRegularFile(resolve(manifest.mainFile()))) {
            throw new IllegalStateException(manifest.mainFile() + " isn't installed. Call install() first.");
        }
        return new ProcessBuilder(launchCommand(manifest)).directory(folder.toFile()).inheritIO().start();
    }

    private boolean isCurrent(Path target, ManifestFile file, Properties state) throws IOException {
        if (!Files.isRegularFile(target) || Files.size(target) != file.size()) {
            return false;
        }
        String recorded = state.getProperty("file." + file.path());
        if (!verifyAll && recorded != null) {
            // Written by us with this hash and untouched since: no need to hash it again.
            String expected = file.sha256() + ":" + file.size() + ":" + Files.getLastModifiedTime(target).toMillis();
            if (recorded.equals(expected)) {
                return true;
            }
        }
        return sha256(target).equals(file.sha256());
    }

    private void download(ManifestFile file, Path target, java.util.function.LongConsumer progress) throws IOException {
        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".edovia-part");
        IOException last = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                fetch(file, part, progress);
                move(part, target);
                return;
            } catch (IOException e) {
                last = e;
                Files.deleteIfExists(part);
            }
        }
        throw last;
    }

    private void fetch(ManifestFile file, Path part, java.util.function.LongConsumer progress) throws IOException {
        checkInterrupted();
        // Files may sit behind a CDN that redirects. No credentials are sent and every file is
        // checked against the signed hash, so following redirects is safe here.
        HttpURLConnection connection = connections.get(URI.create(file.url()), CONNECT_TIMEOUT, READ_TIMEOUT,
                "edovia-java-core/" + EdoviaClient.version());
        boolean complete = false;
        try {
            int status = connection.getResponseCode();
            if (status == 403) {
                throw new EdoviaException("The download link for " + file.path() + " expired. Fetch a new manifest.");
            }
            if (status != 200) {
                throw new IOException("HTTP " + status + " downloading " + file.path());
            }
            save(file, connection, part, progress);
            complete = true;
        } finally {
            if (!complete) {
                // Don't wait for the rest of a download that is no use.
                connection.disconnect();
            }
        }
    }

    private static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new IOException("Interrupted");
        }
    }

    private static void save(ManifestFile file, HttpURLConnection connection, Path part,
                             java.util.function.LongConsumer progress) throws IOException {
        MessageDigest digest = newDigest();
        long written = 0;
        try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) != -1) {
                checkInterrupted();
                written += read;
                if (written > file.size()) {
                    throw new EdoviaManifestException(file.path() + " is bigger than the manifest says");
                }
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
                progress.accept(written);
            }
            Connections.checkComplete(connection, written);
        } catch (EdoviaManifestException e) {
            Files.deleteIfExists(part);
            throw e;
        }

        String hash = Compat.hex(digest.digest());
        if (written != file.size() || !hash.equals(file.sha256())) {
            Files.deleteIfExists(part);
            throw new EdoviaManifestException(file.path() + " doesn't match its signed SHA-256. It was not installed.");
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private int removeLeftovers(Properties state, Set<String> keep) throws IOException {
        int removed = 0;
        Set<String> previous = new HashSet<>();
        for (String key : state.stringPropertyNames()) {
            if (key.startsWith("file.")) {
                previous.add(key.substring(5));
            }
        }
        for (String path : previous) {
            if (!keep.contains(path) && ClientPaths.isSafe(path) && Files.deleteIfExists(resolve(path))) {
                removed++;
            }
        }
        return removed;
    }

    /** Resolves a manifest path inside the folder, and refuses anything that would leave it. */
    private Path resolve(String path) {
        if (!ClientPaths.isSafe(path)) {
            throw new EdoviaManifestException("Unsafe path: " + path);
        }
        Path target = folder.resolve(path).normalize();
        if (!target.startsWith(folder) || target.startsWith(folder.resolve(STATE_DIR))) {
            throw new EdoviaManifestException("Unsafe path: " + path);
        }
        return target;
    }

    private Properties readState() {
        Properties state = new Properties();
        Path file = folder.resolve(STATE_DIR).resolve(STATE_FILE);
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                state.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException e) {
                return new Properties();
            }
        }
        return state;
    }

    private void writeState(ClientManifest manifest, Map<String, String> files) throws IOException {
        Properties state = new Properties();
        state.setProperty("version_id", manifest.versionId());
        state.setProperty("version", String.valueOf(manifest.version()));
        state.setProperty("client", manifest.clientId());
        files.forEach((path, value) -> state.setProperty("file." + path, value));

        Path dir = Files.createDirectories(folder.resolve(STATE_DIR));
        Path tmp = dir.resolve(STATE_FILE + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            state.store(new java.io.OutputStreamWriter(out, StandardCharsets.UTF_8), "Installed by Edovia. Don't edit.");
        }
        move(tmp, dir.resolve(STATE_FILE));
    }

    private static String sha256(Path file) throws IOException {
        MessageDigest digest = newDigest();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return Compat.hex(digest.digest());
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new UncheckedIOException(new IOException("SHA-256 is missing from this Java", e));
        }
    }

    static String javaExecutable(Path home) {
        Path bin = home.resolve("bin");
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        for (String name : windows ? new String[] {"javaw.exe", "java.exe"} : new String[] {"java"}) {
            if (Files.isExecutable(bin.resolve(name))) {
                return bin.resolve(name).toString();
            }
        }
        return "java";
    }
}
