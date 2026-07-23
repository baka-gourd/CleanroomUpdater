package cc.nptr.cleanroomupdater.net;

import cc.nptr.cleanroomupdater.io.AtomicFiles;
import cc.nptr.cleanroomupdater.security.Digest;
import cc.nptr.cleanroomupdater.security.Hashing;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;

public final class ArtifactDownloader {
    public Path download(HttpSource source, Digest expected, Path stagingTarget) throws IOException {
        Path part = stagingTarget.resolveSibling(stagingTarget.getFileName() + ".part");
        IOException failure = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            Files.deleteIfExists(part);
            try {
                downloadOnce(source, expected, part);
                AtomicFiles.move(part, stagingTarget);
                return stagingTarget;
            } catch (IOException exception) {
                failure = exception;
                Files.deleteIfExists(part);
            }
        }
        throw new IOException("Artifact failed verification after one retry", failure);
    }

    private void downloadOnce(HttpSource source, Digest expected, Path part) throws IOException {
        Files.createDirectories(part.toAbsolutePath().normalize().getParent());
        MessageDigest digest = Hashing.digest("SHA-256");
        long total = 0;
        try (HttpSource.Response response = source.open();
             InputStream input = response.input();
             OutputStream output = Files.newOutputStream(part, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            byte[] buffer = new byte[64 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) {
                if (read == 0) continue;
                output.write(buffer, 0, read);
                digest.update(buffer, 0, read);
                total += read;
            }
            if (response.contentLength() >= 0 && total != response.contentLength()) throw new IOException("Truncated download");
        }
        if (!expected.matches(digest.digest())) throw new IOException("SHA-256 mismatch");
    }
}
