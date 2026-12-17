package com.edovia.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Remembers deliveries that were given but not yet confirmed, so a {@link DeliveryPoller} never
 * gives one twice. That can only happen when the confirm call fails (Edovia was unreachable): the
 * claim runs out after 10 minutes and the delivery comes back. The poller then sees its ID here,
 * skips giving it and just confirms it. IDs are forgotten once confirmed, so this stays small.
 *
 * <p>Use {@link #file(Path)} to keep this across restarts, which also covers a crash between
 * giving and confirming. {@link #inMemory()} is the default.
 *
 * <p>Implementations must be thread-safe. You can write your own, for example to keep the IDs in
 * your game's database.
 */
public interface GivenDeliveries {

    /**
     * Returns whether this delivery was given and not yet confirmed.
     *
     * @param deliveryId the delivery's ID
     * @return {@code true} if it was given
     */
    boolean contains(String deliveryId);

    /**
     * Records that a delivery was given. Called before the confirm.
     *
     * @param deliveryId the delivery's ID
     */
    void add(String deliveryId);

    /**
     * Forgets a delivery once Edovia has it as delivered.
     *
     * @param deliveryId the delivery's ID
     */
    void remove(String deliveryId);

    /**
     * Keeps the IDs in memory. Lost on restart.
     *
     * @return a new, empty store
     */
    static GivenDeliveries inMemory() {
        return new Memory(null);
    }

    /**
     * Keeps the IDs in a small text file, one per line, rewritten on each change. The file and its
     * folder are created when needed.
     *
     * @param file the file, for example {@code data/edovia-given.txt}
     * @return a store loaded from the file
     * @throws UncheckedIOException if the file exists but can't be read
     */
    static GivenDeliveries file(Path file) {
        return new Memory(Objects.requireNonNull(file, "file"));
    }

    /** The built-in store: a set, optionally saved to a file. */
    final class Memory implements GivenDeliveries {

        /** More than this many unconfirmed IDs means confirms keep failing; the oldest are dropped. */
        private static final int MAX = 10_000;

        private final Set<String> ids = new LinkedHashSet<>();
        private final Path file;

        private Memory(Path file) {
            this.file = file;
            if (file != null && Files.exists(file)) {
                try {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        if (!line.isBlank()) {
                            ids.add(line.trim().toLowerCase());
                        }
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException("Couldn't read " + file, e);
                }
            }
        }

        @Override
        public synchronized boolean contains(String deliveryId) {
            return ids.contains(deliveryId.toLowerCase());
        }

        @Override
        public synchronized void add(String deliveryId) {
            if (ids.add(deliveryId.toLowerCase())) {
                while (ids.size() > MAX) {
                    ids.remove(ids.iterator().next());
                }
                save();
            }
        }

        @Override
        public synchronized void remove(String deliveryId) {
            if (ids.remove(deliveryId.toLowerCase())) {
                save();
            }
        }

        private void save() {
            if (file == null) {
                return;
            }
            try {
                Path folder = file.toAbsolutePath().getParent();
                if (folder != null) {
                    Files.createDirectories(folder);
                }
                Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                Files.write(temp, new ArrayList<>(ids), StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Couldn't save " + file, e);
            }
        }

        /**
         * Returns the IDs held now, oldest first. For tests and diagnostics.
         *
         * @return a copy of the IDs
         */
        public synchronized List<String> ids() {
            return List.copyOf(ids);
        }
    }
}
