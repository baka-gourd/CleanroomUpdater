package cc.nptr.cleanroomupdater.api;

import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.net.SecureHttp;
import cc.nptr.cleanroomupdater.security.UrlPolicy;

import java.io.StringReader;

public final class CleanroomApiClient {
    public static final String ENDPOINT = "https://download.cleanroommc.com/api/download";
    private final SecureHttp http;

    public CleanroomApiClient(SecureHttp http) {
        this.http = http;
    }

    public ApiRelease fetch() throws Exception {
        String body = http.getSmall(UrlPolicy.api(ENDPOINT), 1024 * 1024);
        return ApiRelease.parse(Jsons.parseObject(new StringReader(body), "API response"));
    }
}
