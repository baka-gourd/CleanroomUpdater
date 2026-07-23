package cc.nptr.cleanroomupdater.security;

import java.net.URI;

public final class UrlPolicy {
    private UrlPolicy() {}

    public static URI api(String value) { return validate(value); }
    public static URI releaseArtifact(String value) { return validate(value); }
    public static URI library(String value) { return validate(value); }

    public static URI redirect(URI from, String location) {
        return validate(from.resolve(location).toString());
    }

    public static URI validate(String value) {
        if (value == null || value.isEmpty()) throw new IllegalArgumentException("Missing URL");
        URI uri = URI.create(value);
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Unsafe URL: " + value);
        }
        if (uri.getPort() != -1 && uri.getPort() != 443) throw new IllegalArgumentException("Unsafe URL port");
        return uri;
    }
}
