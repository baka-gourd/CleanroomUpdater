package cc.nptr.cleanroomupdater.install;

import cc.nptr.cleanroomupdater.version.MavenComparableVersion;

import java.util.Locale;
import java.util.regex.Pattern;

public final class VersionPolicy {
    private static final Pattern SAFE_VERSION = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_-]{0,127}");
    private static final Pattern DEVELOPMENT = Pattern.compile("(?:^|[.+_-])(?:dev|development|dirty|local|snapshot|run)(?:$|[.+_-])");

    private VersionPolicy() {}

    public static boolean shouldUpdate(String current, String target) {
        if (!isSafe(current) || !isSafe(target)) return false;
        String normalized = current.toLowerCase(Locale.ROOT);
        if (DEVELOPMENT.matcher(normalized).find()) return false;
        return new MavenComparableVersion(target).compareTo(new MavenComparableVersion(current)) > 0;
    }

    public static String requireSafe(String version) {
        if (!isSafe(version)) throw new IllegalArgumentException("Unsafe version string");
        return version;
    }

    private static boolean isSafe(String version) {
        return version != null && SAFE_VERSION.matcher(version).matches();
    }
}
