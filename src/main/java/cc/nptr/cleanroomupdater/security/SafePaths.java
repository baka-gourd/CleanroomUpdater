package cc.nptr.cleanroomupdater.security;

import java.nio.file.Path;
import java.util.regex.Pattern;

public final class SafePaths {
    private static final Pattern MAVEN_PATH = Pattern.compile("[A-Za-z0-9_.+\\-]+(?:/[A-Za-z0-9_.+\\-]+)+");

    private SafePaths() {}

    public static String zipEntry(String name) {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.startsWith("\\") ||
                name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0 || name.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("Unsafe ZIP path: " + name);
        }
        String[] segments = name.split("/", -1);
        for (String segment : segments) {
            if (segment.equals(".") || segment.equals("..") || segment.isEmpty()) {
                throw new IllegalArgumentException("Unsafe ZIP path: " + name);
            }
        }
        return name;
    }

    public static String maven(String path) {
        zipEntry(path);
        if (!MAVEN_PATH.matcher(path).matches() || !path.endsWith(".jar")) {
            throw new IllegalArgumentException("Unsafe Maven artifact path: " + path);
        }
        return path;
    }

    public static Path resolve(Path root, String relative) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path result = normalizedRoot.resolve(relative.replace('/', java.io.File.separatorChar)).normalize();
        if (!result.startsWith(normalizedRoot)) throw new IllegalArgumentException("Path escapes root");
        return result;
    }
}
