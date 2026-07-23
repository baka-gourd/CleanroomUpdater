package cc.nptr.cleanroomupdater.api;

import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.install.VersionPolicy;
import cc.nptr.cleanroomupdater.security.Digest;
import cc.nptr.cleanroomupdater.security.UrlPolicy;
import com.google.gson.JsonObject;

import java.net.URI;
import java.time.Instant;
import java.time.format.DateTimeParseException;

public final class ApiRelease {
    private final String version;
    private final URI installer;
    private final Digest installerDigest;
    private final URI mmc;
    private final Digest mmcDigest;
    private final Instant publishedAt;

    private ApiRelease(String version, URI installer, Digest installerDigest, URI mmc, Digest mmcDigest, Instant publishedAt) {
        this.version = version;
        this.installer = installer;
        this.installerDigest = installerDigest;
        this.mmc = mmc;
        this.mmcDigest = mmcDigest;
        this.publishedAt = publishedAt;
    }

    public static ApiRelease parse(JsonObject json) {
        try {
            return new ApiRelease(
                    VersionPolicy.requireSafe(Jsons.requiredString(json, "version")),
                    UrlPolicy.releaseArtifact(Jsons.requiredString(json, "maven_installer")),
                    Digest.parseSha256(Jsons.requiredString(json, "installer_digest")),
                    UrlPolicy.releaseArtifact(Jsons.requiredString(json, "maven_mmc")),
                    Digest.parseSha256(Jsons.requiredString(json, "zip_digest")),
                    Instant.parse(Jsons.requiredString(json, "published_at"))
            );
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Invalid published_at timestamp", exception);
        }
    }

    public String version() { return version; }
    public URI installer() { return installer; }
    public Digest installerDigest() { return installerDigest; }
    public URI mmc() { return mmc; }
    public Digest mmcDigest() { return mmcDigest; }
    public Instant publishedAt() { return publishedAt; }
}
