package cc.nptr.cleanroomupdater.packageinfo;

import cc.nptr.cleanroomupdater.json.Jsons;
import com.google.gson.JsonObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ZipContents implements AutoCloseable {
    private final ZipFile zip;

    public ZipContents(Path archive) throws IOException { this.zip = new ZipFile(archive.toFile()); }

    public JsonObject json(String name) throws IOException {
        ZipEntry entry = required(name);
        if (entry.getSize() > 8L * 1024 * 1024) throw new IOException("JSON entry is too large: " + name);
        try (InputStreamReader reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
            try { return Jsons.parseObject(reader, name); }
            catch (RuntimeException exception) { throw new IOException("Invalid JSON in " + name, exception); }
        }
    }

    public ZipEntry required(String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null || entry.isDirectory()) throw new IOException("Missing ZIP entry: " + name);
        return entry;
    }

    public String hash(String name, String algorithm) throws IOException {
        MessageDigest digest = cc.nptr.cleanroomupdater.security.Hashing.digest(algorithm);
        try (InputStream input = zip.getInputStream(required(name))) {
            byte[] buffer = new byte[64 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) if (read > 0) digest.update(buffer, 0, read);
        }
        return cc.nptr.cleanroomupdater.security.Digest.encode(digest.digest());
    }

    public void extract(String name, Path target) throws IOException {
        ZipEntry entry = required(name);
        Files.createDirectories(target.toAbsolutePath().normalize().getParent());
        try (InputStream input = zip.getInputStream(entry); OutputStream output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) if (read > 0) output.write(buffer, 0, read);
        }
    }

    public boolean contains(String name) { return zip.getEntry(name) != null; }
    @Override public void close() throws IOException { zip.close(); }
}
