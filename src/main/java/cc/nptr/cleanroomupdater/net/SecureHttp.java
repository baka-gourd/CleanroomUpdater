package cc.nptr.cleanroomupdater.net;

import cc.nptr.cleanroomupdater.security.UrlPolicy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public final class SecureHttp {
    private final String userAgent;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;
    private final int maxRedirects;

    public SecureHttp(String userAgent, int connectTimeoutMillis, int readTimeoutMillis, int maxRedirects) {
        this.userAgent = userAgent;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
        this.maxRedirects = maxRedirects;
    }

    public String userAgent() { return userAgent; }

    public HttpSource source(final URI original) {
        final URI validated = UrlPolicy.validate(original.toString());
        return new HttpSource() {
            @Override public Response open() throws IOException {
                URI uri = validated;
                for (int redirects = 0; ; redirects++) {
                    HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
                    try {
                        connection.setInstanceFollowRedirects(false);
                        connection.setConnectTimeout(connectTimeoutMillis);
                        connection.setReadTimeout(readTimeoutMillis);
                        connection.setRequestProperty("User-Agent", userAgent);
                        connection.setRequestProperty("Accept-Encoding", "identity");
                        int status = connection.getResponseCode();
                        if (isRedirect(status)) {
                            String location = connection.getHeaderField("Location");
                            if (location == null || redirects >= maxRedirects) {
                                throw new IOException("Too many or invalid redirects");
                            }
                            try {
                                uri = UrlPolicy.redirect(uri, location);
                            } catch (IllegalArgumentException exception) {
                                throw new IOException("Unsafe HTTPS redirect", exception);
                            }
                            connection.disconnect();
                            continue;
                        }
                        if (status != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + status + " from " + uri);
                        final InputStream input = connection.getInputStream();
                        final long length = connection.getContentLengthLong();
                        return new Response(input, length) {
                            @Override public void close() throws IOException {
                                try { super.close(); } finally { connection.disconnect(); }
                            }
                        };
                    } catch (IOException | RuntimeException exception) {
                        connection.disconnect();
                        throw exception;
                    }
                }
            }
        };
    }

    private static boolean isRedirect(int status) {
        return status == HttpURLConnection.HTTP_MOVED_PERM || status == HttpURLConnection.HTTP_MOVED_TEMP ||
                status == HttpURLConnection.HTTP_SEE_OTHER || status == 307 || status == 308;
    }

    public String getSmall(URI uri, int maximumBytes) throws IOException {
        try (HttpSource.Response response = source(uri).open(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (response.contentLength() > maximumBytes) throw new IOException("Response is too large");
            byte[] buffer = new byte[8192];
            int total = 0;
            for (int read; (read = response.input().read(buffer)) >= 0;) {
                if (read == 0) continue;
                total += read;
                if (total > maximumBytes) throw new IOException("Response is too large");
                output.write(buffer, 0, read);
            }
            if (response.contentLength() >= 0 && total != response.contentLength()) throw new IOException("Truncated response");
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
