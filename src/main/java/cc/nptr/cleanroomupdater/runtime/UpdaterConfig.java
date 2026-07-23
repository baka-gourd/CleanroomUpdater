package cc.nptr.cleanroomupdater.runtime;

import cc.nptr.cleanroomupdater.io.AtomicFiles;
import cc.nptr.cleanroomupdater.json.Jsons;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;

public final class UpdaterConfig {
    public static final int DEFAULT_CONNECT_TIMEOUT = 10_000;
    public static final int DEFAULT_READ_TIMEOUT = 30_000;
    public static final int DEFAULT_MAX_REDIRECTS = 3;
    public static final int DEFAULT_COOLDOWN_DAYS = 7;

    private final boolean enabled;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;
    private final int maxRedirects;
    private final int cooldownDays;
    private final boolean forceUpdateOnce;

    private UpdaterConfig(boolean enabled, int connectTimeoutMillis, int readTimeoutMillis, int maxRedirects,
                          int cooldownDays, boolean forceUpdateOnce) {
        this.enabled = enabled;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
        this.maxRedirects = maxRedirects;
        this.cooldownDays = cooldownDays;
        this.forceUpdateOnce = forceUpdateOnce;
    }

    public static UpdaterConfig load(UpdaterPaths paths) throws IOException {
        if (!Files.exists(paths.config())) {
            UpdaterConfig defaults = defaults();
            defaults.save(paths);
            return defaults;
        }
        JsonObject json = Jsons.readObject(paths.config());
        boolean enabled = !json.has("enabled") || json.get("enabled").getAsBoolean();
        int connect = integer(json, "connect_timeout_ms", DEFAULT_CONNECT_TIMEOUT, 1_000, 120_000);
        int read = integer(json, "read_timeout_ms", DEFAULT_READ_TIMEOUT, 1_000, 300_000);
        int redirects = integer(json, "max_redirects", DEFAULT_MAX_REDIRECTS, 0, 10);
        int cooldown = integer(json, "cooldown_days", DEFAULT_COOLDOWN_DAYS, 0, 365);
        boolean force = json.has("force_update_once") && json.get("force_update_once").getAsBoolean();
        return new UpdaterConfig(enabled, connect, read, redirects, cooldown, force);
    }

    public static UpdaterConfig defaults() {
        return new UpdaterConfig(true, DEFAULT_CONNECT_TIMEOUT, DEFAULT_READ_TIMEOUT,
                DEFAULT_MAX_REDIRECTS, DEFAULT_COOLDOWN_DAYS, false);
    }

    public UpdaterConfig userSettings(boolean enabled, int cooldownDays, boolean forceUpdateOnce) {
        if (cooldownDays < 0 || cooldownDays > 365) throw new IllegalArgumentException("Cooldown must be between 0 and 365 days");
        return new UpdaterConfig(enabled, connectTimeoutMillis, readTimeoutMillis, maxRedirects,
                cooldownDays, forceUpdateOnce);
    }

    public UpdaterConfig withoutForceUpdate() {
        return new UpdaterConfig(enabled, connectTimeoutMillis, readTimeoutMillis, maxRedirects,
                cooldownDays, false);
    }

    public void save(UpdaterPaths paths) throws IOException {
        AtomicFiles.writeUtf8(paths.config(), Jsons.GSON.toJson(toJson()));
    }

    private JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("connect_timeout_ms", connectTimeoutMillis);
        json.addProperty("read_timeout_ms", readTimeoutMillis);
        json.addProperty("max_redirects", maxRedirects);
        json.addProperty("cooldown_days", cooldownDays);
        json.addProperty("force_update_once", forceUpdateOnce);
        return json;
    }

    private static int integer(JsonObject json, String key, int fallback, int minimum, int maximum) {
        int value = json.has(key) ? json.get(key).getAsInt() : fallback;
        if (value < minimum || value > maximum) throw new IllegalArgumentException("Invalid config field: " + key);
        return value;
    }

    public boolean enabled() { return enabled; }
    public int connectTimeoutMillis() { return connectTimeoutMillis; }
    public int readTimeoutMillis() { return readTimeoutMillis; }
    public int maxRedirects() { return maxRedirects; }
    public int cooldownDays() { return cooldownDays; }
    public boolean forceUpdateOnce() { return forceUpdateOnce; }
}
