package com.edovia.core;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Opens the connections the library uses, for when you need your own proxy or TLS settings. Set it
 * with {@link EdoviaClient.Builder#connectionFactory(ConnectionFactory)} or pass it to
 * {@link ClientInstaller#ClientInstaller(java.nio.file.Path, ConnectionFactory)}.
 *
 * <pre>{@code
 * // A proxy:
 * Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("10.0.0.5", 3128));
 * ConnectionFactory viaProxy = url -> (HttpURLConnection) url.openConnection(proxy);
 *
 * // Your own trusted certificates:
 * ConnectionFactory ownTls = url -> {
 *     HttpURLConnection connection = (HttpURLConnection) url.openConnection();
 *     if (connection instanceof HttpsURLConnection) {
 *         ((HttpsURLConnection) connection).setSSLSocketFactory(mySslContext.getSocketFactory());
 *     }
 *     return connection;
 * };
 * }</pre>
 *
 * <p>Return a new connection that isn't connected yet. The library then sets the method, headers
 * and timeouts, and turns automatic redirects off. TLS settings you put on the connection are kept. Settings
 * other code made for the whole JVM, with {@code HttpsURLConnection.setDefaultHostnameVerifier} or
 * {@code setDefaultSSLSocketFactory}, are ignored, so they can't switch off certificate checks here.
 */
@FunctionalInterface
public interface ConnectionFactory {

    /**
     * Opens a connection, without connecting it.
     *
     * @param url where to
     * @return a new connection
     * @throws IOException if it can't be opened
     */
    HttpURLConnection open(URL url) throws IOException;
}
