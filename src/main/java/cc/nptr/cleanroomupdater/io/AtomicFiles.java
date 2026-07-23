package cc.nptr.cleanroomupdater.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

public final class AtomicFiles {
    private AtomicFiles() {}

    public static void move(Path source, Path target) throws IOException {
        Files.createDirectories(target.toAbsolutePath().normalize().getParent());
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void writeUtf8(Path target, String contents) throws IOException {
        Path normalized = target.toAbsolutePath().normalize();
        Files.createDirectories(normalized.getParent());
        Path temporary = temporaryFor(normalized);
        try {
            Files.write(temporary, contents.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            atomicReplace(temporary, normalized);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static void copy(Path source, Path target) throws IOException {
        Path normalized = target.toAbsolutePath().normalize();
        Files.createDirectories(normalized.getParent());
        Path temporary = temporaryFor(normalized);
        try {
            Files.copy(source, temporary);
            atomicReplace(temporary, normalized);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static void requireAtomicReplace(Path target) throws IOException {
        Path directory = target.toAbsolutePath().normalize().getParent();
        if (directory == null || !Files.isDirectory(directory)) throw new IOException("Target directory does not exist: " + target);
        Path source = directory.resolve(".cleanroom-updater-atomic-" + UUID.randomUUID() + ".tmp");
        Path destination = directory.resolve(".cleanroom-updater-atomic-" + UUID.randomUUID() + ".tmp");
        try {
            Files.write(source, new byte[0], StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            atomicReplace(source, destination);
        } catch (AtomicMoveNotSupportedException exception) {
            throw new IOException("Atomic replacement is not supported for " + directory, exception);
        } finally {
            Files.deleteIfExists(source);
            Files.deleteIfExists(destination);
        }
    }

    private static Path temporaryFor(Path target) {
        return target.resolveSibling("." + target.getFileName() + "." + UUID.randomUUID() + ".tmp");
    }

    private static void atomicReplace(Path source, Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
