package cc.nptr.cleanroomupdater.packageinfo;

import cc.nptr.cleanroomupdater.security.SafePaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ZipGuard {
    public static final int MAX_ENTRIES = 20_000;
    public static final long MAX_ENTRY_BYTES = 256L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 1024L * 1024 * 1024;

    private ZipGuard() {}

    public static void validate(Path archive) throws IOException {
        long total = 0;
        int count = 0;
        Set<String> names = new HashSet<String>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                count++;
                if (count > MAX_ENTRIES) throw new IOException("ZIP has too many entries");
                String rawName = entry.getName();
                String name;
                try {
                    if (entry.isDirectory()) {
                        if (!rawName.endsWith("/") || rawName.length() == 1) {
                            throw new IllegalArgumentException("Unsafe ZIP directory path: " + rawName);
                        }
                        name = SafePaths.zipEntry(rawName.substring(0, rawName.length() - 1)) + "/";
                    } else {
                        name = SafePaths.zipEntry(rawName);
                    }
                }
                catch (IllegalArgumentException exception) { throw new IOException(exception.getMessage(), exception); }
                if (!names.add(name)) throw new IOException("Duplicate ZIP entry: " + name);
                if (entry.isDirectory()) continue;
                if (entry.getSize() > MAX_ENTRY_BYTES) throw new IOException("ZIP entry is too large: " + name);
                long entryBytes = 0;
                try (InputStream input = zip.getInputStream(entry)) {
                    byte[] buffer = new byte[64 * 1024];
                    for (int read; (read = input.read(buffer)) >= 0;) {
                        if (read == 0) continue;
                        entryBytes += read;
                        total += read;
                        if (entryBytes > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES) throw new IOException("ZIP expansion limit exceeded");
                    }
                }
                if (entry.getSize() >= 0 && entryBytes != entry.getSize()) throw new IOException("ZIP entry size mismatch: " + name);
            }
        }
    }
}
