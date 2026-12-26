package com.edovia.core.internal;

import com.edovia.core.ConnectionFactory;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;

/** Opens connections with safe settings, whatever other code in the JVM set as defaults. */
public final class Connections {

    private static final int MAX_REDIRECTS = 5;

    private final ConnectionFactory factory;
    // One instance for all connections: Java only reuses an open TLS connection for the same one.
    private volatile SSLSocketFactory tls;

    /**
     * Creates it.
     *
     * @param factory opens the connections, or {@code null} for Java's own
     */
    public Connections(ConnectionFactory factory) {
        this.factory = factory != null ? factory : url -> (HttpURLConnection) url.openConnection();
    }

    /**
     * Opens a connection that isn't connected yet and doesn't follow redirects.
     *
     * @param uri where to
     * @param connectTimeout the longest wait to connect
     * @param readTimeout the longest wait for more data
     * @return the connection
     * @throws IOException if it can't be opened
     */
    public HttpURLConnection open(URI uri, Duration connectTimeout, Duration readTimeout) throws IOException {
        HttpURLConnection connection = factory.open(uri.toURL());
        if (connection == null) {
            throw new IOException("The connection factory returned null");
        }
        if (connection instanceof HttpsURLConnection) {
            secure((HttpsURLConnection) connection);
        }
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setAllowUserInteraction(false);
        connection.setConnectTimeout(millis(connectTimeout));
        connection.setReadTimeout(millis(readTimeout));
        return connection;
    }

    /**
     * Sends a GET and follows redirects, but never from https to http.
     *
     * @param uri where to
     * @param connectTimeout the longest wait to connect
     * @param readTimeout the longest wait for more data
     * @param userAgent the User-Agent header
     * @return the connection, with the response's headers read
     * @throws IOException if it fails
     */
    public HttpURLConnection get(URI uri, Duration connectTimeout, Duration readTimeout, String userAgent) throws IOException {
        URL current = uri.toURL();
        for (int redirects = 0; ; redirects++) {
            HttpURLConnection connection = open(URI.create(current.toString()), connectTimeout, readTimeout);
            connection.setRequestProperty("User-Agent", userAgent);
            int status = connection.getResponseCode();
            String location = connection.getHeaderField("Location");
            boolean redirect = status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
            if (!redirect || location == null || redirects == MAX_REDIRECTS) {
                return connection;
            }
            URL next = new URL(current, location);
            boolean web = "https".equalsIgnoreCase(next.getProtocol()) || "http".equalsIgnoreCase(next.getProtocol());
            if (!web || ("https".equalsIgnoreCase(current.getProtocol()) && !"https".equalsIgnoreCase(next.getProtocol()))) {
                return connection;
            }
            connection.disconnect();
            current = next;
        }
    }

    /**
     * Fails if the connection closed before the whole body arrived. Java reports that as a normal
     * end of the body.
     *
     * @param connection the connection
     * @param received how many body bytes arrived
     * @throws IOException if some are missing
     */
    public static void checkComplete(HttpURLConnection connection, long received) throws IOException {
        long expected = connection.getContentLengthLong();
        if (expected >= 0 && received < expected) {
            throw new IOException("The connection closed after " + received + " of " + expected + " bytes");
        }
    }

    /**
     * Drops JVM-wide TLS defaults. Old code often sets a trust-everything socket factory or
     * hostname verifier with {@code HttpsURLConnection.setDefault...}, which would let anyone on
     * the network read the API key. Settings the connection factory made on this connection stay.
     */
    private void secure(HttpsURLConnection connection) throws IOException {
        if (connection.getSSLSocketFactory() == HttpsURLConnection.getDefaultSSLSocketFactory()) {
            connection.setSSLSocketFactory(tls());
        }
        if (connection.getHostnameVerifier() == HttpsURLConnection.getDefaultHostnameVerifier()) {
            // Only asked when the certificate doesn't match the host: always refuse.
            connection.setHostnameVerifier((host, session) -> false);
        }
    }

    private SSLSocketFactory tls() throws IOException {
        SSLSocketFactory current = tls;
        if (current == null) {
            synchronized (this) {
                current = tls;
                if (current == null) {
                    try {
                        current = SSLContext.getDefault().getSocketFactory();
                    } catch (NoSuchAlgorithmException e) {
                        throw new IOException("This Java has no TLS support", e);
                    }
                    tls = current;
                }
            }
        }
        return current;
    }

    private static int millis(Duration duration) {
        // 0 would mean no timeout.
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, duration.toMillis()));
    }
}
