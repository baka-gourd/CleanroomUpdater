package cc.nptr.cleanroomupdater.packageinfo;

import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.security.SafePaths;
import cc.nptr.cleanroomupdater.security.UrlPolicy;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LibrarySpec {
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");
    private final String coordinate;
    private final String path;
    private final URI url;
    private final String sha1;
    private final long size;

    private LibrarySpec(String coordinate, String path, URI url, String sha1, long size) {
        this.coordinate = coordinate;
        this.path = path;
        this.url = url;
        this.sha1 = sha1;
        this.size = size;
    }

    public static LibrarySpec parse(JsonObject library) {
        String coordinate = Jsons.requiredString(library, "name");
        if (!library.has("downloads") || !library.get("downloads").isJsonObject()) throw new IllegalArgumentException("Library downloads missing: " + coordinate);
        JsonObject downloads = library.getAsJsonObject("downloads");
        if (!downloads.has("artifact") || !downloads.get("artifact").isJsonObject()) throw new IllegalArgumentException("Library artifact missing: " + coordinate);
        JsonObject artifact = downloads.getAsJsonObject("artifact");
        String path = artifact.has("path") ? SafePaths.maven(Jsons.requiredString(artifact, "path")) : coordinatePath(coordinate);
        String sha1 = Jsons.requiredString(artifact, "sha1");
        if (!SHA1.matcher(sha1).matches()) throw new IllegalArgumentException("Invalid SHA-1: " + coordinate);
        long size = Jsons.requiredLong(artifact, "size");
        String rawUrl = artifact.has("url") && artifact.get("url").isJsonPrimitive() ? artifact.get("url").getAsString() : "";
        URI url = rawUrl.isEmpty() ? null : UrlPolicy.library(rawUrl);
        return new LibrarySpec(coordinate, path, url, sha1, size);
    }

    public static boolean applies(JsonObject library, Platform platform) {
        if (!library.has("rules")) return true;
        JsonArray rules = library.getAsJsonArray("rules");
        boolean allowed = false;
        for (JsonElement element : rules) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("Invalid library rule");
            JsonObject rule = element.getAsJsonObject();
            boolean matches = true;
            if (rule.has("os")) {
                JsonObject os = rule.getAsJsonObject("os");
                if (os.has("name")) matches &= os.get("name").getAsString().equals(platform.os());
                if (os.has("arch")) matches &= platform.arch().matches(os.get("arch").getAsString());
                if (os.has("version")) matches &= System.getProperty("os.version", "").matches(os.get("version").getAsString());
            }
            if (matches) allowed = !rule.has("action") || "allow".equals(rule.get("action").getAsString());
        }
        return allowed;
    }

    private static String coordinatePath(String coordinate) {
        String withoutExtension = coordinate;
        String extension = "jar";
        int at = coordinate.indexOf('@');
        if (at >= 0) {
            extension = coordinate.substring(at + 1);
            withoutExtension = coordinate.substring(0, at);
        }
        String[] parts = withoutExtension.split(":", -1);
        if (parts.length < 3 || parts.length > 4 || extension.isEmpty()) throw new IllegalArgumentException("Invalid Maven coordinate: " + coordinate);
        String classifier = parts.length == 4 ? "-" + parts[3] : "";
        return SafePaths.maven(parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2] + classifier + "." + extension);
    }

    public String coordinate() { return coordinate; }
    public String path() { return path; }
    public URI url() { return url; }
    public String sha1() { return sha1; }
    public long size() { return size; }
    public boolean isCleanroom(String version) { return coordinate.equals("com.cleanroommc:cleanroom:" + version); }
}
