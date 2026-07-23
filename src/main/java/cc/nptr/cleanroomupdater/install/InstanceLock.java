package cc.nptr.cleanroomupdater.install;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class InstanceLock implements AutoCloseable {
    private final FileChannel channel;
    private final FileLock lock;

    private InstanceLock(FileChannel channel, FileLock lock) { this.channel = channel; this.lock = lock; }

    public static InstanceLock acquire(Path path) throws IOException {
        Files.createDirectories(path.toAbsolutePath().normalize().getParent());
        FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) { channel.close(); throw new IOException("Another updater owns the instance lock"); }
            return new InstanceLock(channel, lock);
        } catch (OverlappingFileLockException exception) {
            channel.close();
            throw new IOException("Another updater owns the instance lock", exception);
        }
    }

    @Override public void close() throws IOException {
        try { lock.release(); } finally { channel.close(); }
    }
}
