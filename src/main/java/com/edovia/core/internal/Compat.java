package com.edovia.core.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Small helpers newer Java versions have built in, so the library runs on Java 8. */
public final class Compat {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Compat() {
    }

    /**
     * Returns whether a string is empty or only white space.
     *
     * @param value the string
     * @return {@code true} if blank
     */
    public static boolean isBlank(String value) {
        return value.codePoints().allMatch(Character::isWhitespace);
    }

    /**
     * Copies a list into an unmodifiable one.
     *
     * @param list the list, or {@code null} for an empty one
     * @param <T> the element type
     * @return the copy
     * @throws NullPointerException if an element is {@code null}
     */
    public static <T> List<T> copyOf(Collection<? extends T> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> copy = new ArrayList<>(list);
        copy.forEach(Objects::requireNonNull);
        return Collections.unmodifiableList(copy);
    }

    /**
     * Copies a map into an unmodifiable one, in the same order.
     *
     * @param map the map, or {@code null} for an empty one
     * @param <K> the key type
     * @param <V> the value type
     * @return the copy
     * @throws NullPointerException if a key or value is {@code null}
     */
    public static <K, V> Map<K, V> copyOf(Map<? extends K, ? extends V> map) {
        if (map == null || map.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<K, V> copy = new LinkedHashMap<>(map);
        copy.forEach((key, value) -> {
            Objects.requireNonNull(key);
            Objects.requireNonNull(value);
        });
        return Collections.unmodifiableMap(copy);
    }

    /**
     * Returns the elements that match, as an unmodifiable list.
     *
     * @param list the list
     * @param test what to keep
     * @param <T> the element type
     * @return the matches, in order
     */
    public static <T> List<T> filter(List<T> list, Predicate<? super T> test) {
        List<T> matches = new ArrayList<>();
        for (T element : list) {
            if (test.test(element)) {
                matches.add(element);
            }
        }
        return Collections.unmodifiableList(matches);
    }

    /**
     * Returns bytes as lowercase hex.
     *
     * @param bytes the bytes
     * @return two digits per byte
     */
    public static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
        }
        return out.toString();
    }

    /**
     * Returns a future that has already failed.
     *
     * @param error why
     * @param <T> the result type
     * @return the failed future
     */
    public static <T> CompletableFuture<T> failedFuture(Throwable error) {
        CompletableFuture<T> future = new CompletableFuture<>();
        future.completeExceptionally(error);
        return future;
    }

    /**
     * Returns the Java version this runs on.
     *
     * @return such as {@code 8} or {@code 21}
     */
    public static String javaVersion() {
        String version = System.getProperty("java.specification.version", "unknown");
        return version.startsWith("1.") ? version.substring(2) : version;
    }
}
