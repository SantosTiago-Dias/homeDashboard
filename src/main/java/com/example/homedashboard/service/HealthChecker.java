package com.example.homedashboard.service;

import com.example.homedashboard.config.MonitoringProperties;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import java.io.IOException;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.Set;

/** Finds out whether an http, https or tcp address answers. */
@Component
class HealthChecker {

    record Result(boolean online, Integer responseMs, String detail) {
        static Result offline(String detail) {
            return new Result(false, null, detail);
        }
    }

    private static final int TIMEOUT_MS = 5000;
    private static final Set<String> LOCALHOST = Set.of("localhost", "127.0.0.1");

    private final String localhostAlias;
    private final SSLSocketFactory lenientSsl = lenientSslSocketFactory();

    HealthChecker(MonitoringProperties properties) {
        this.localhostAlias = properties.localhostAlias();
    }

    Result check(String address) {
        URI uri = URI.create(address);
        String host = LOCALHOST.contains(uri.getHost()) && localhostAlias != null && !localhostAlias.isBlank()
                ? localhostAlias : uri.getHost();
        long start = System.nanoTime();
        try {
            if (uri.getScheme().equalsIgnoreCase("tcp")) {
                checkTcp(host, uri.getPort());
                return new Result(true, elapsedMs(start), "Port open");
            }
            int status = checkHttp(uri, host);
            // Answers such as 401 or 404 still prove that the service is running.
            return new Result(status < 500, elapsedMs(start), "HTTP " + status);
        } catch (SocketTimeoutException ex) {
            return Result.offline("No answer within 5 seconds");
        } catch (UnknownHostException ex) {
            return Result.offline("Address not found");
        } catch (ConnectException ex) {
            return Result.offline("Connection refused");
        } catch (IOException ex) {
            return Result.offline("Connection failed");
        }
    }

    private static void checkTcp(String host, int port) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
        }
    }

    private int checkHttp(URI uri, String host) throws IOException {
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        URI target = URI.create(uri.getScheme() + "://" + host + port + path + query);

        var connection = (HttpURLConnection) target.toURL().openConnection();
        if (connection instanceof HttpsURLConnection https) {
            https.setSSLSocketFactory(lenientSsl);
            https.setHostnameVerifier((name, session) -> true);
        }
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setInstanceFollowRedirects(false);
        try {
            int status = connection.getResponseCode();
            if (status == -1) {
                throw new IOException("Not an HTTP response");
            }
            return status;
        } finally {
            connection.disconnect();
        }
    }

    private static int elapsedMs(long start) {
        return (int) ((System.nanoTime() - start) / 1_000_000);
    }

    /**
     * Homelab services usually have self-signed certificates. Checks only look at the status code
     * and never send credentials, so any certificate is accepted here and nowhere else.
     */
    private static SSLSocketFactory lenientSslSocketFactory() {
        var trustAll = new X509ExtendedTrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String type) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String type) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String type, Socket socket) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String type, Socket socket) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{trustAll}, null);
            return context.getSocketFactory();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
