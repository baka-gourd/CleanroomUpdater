package cc.nptr.cleanroomupdater.runtime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class UpdaterPaths {
    private final Path gameDir;
    private final Path root;

    public UpdaterPaths(Path gameDir) {
        this.gameDir = gameDir.toAbsolutePath().normalize();
        this.root = this.gameDir.resolve("config").resolve("cleanroom-updater");
    }

    public void create() throws IOException {
        Files.createDirectories(root);
        Files.createDirectories(downloads());
        Files.createDirectories(staging());
        Files.createDirectories(backups());
        Files.createDirectories(transactions());
    }

    public Path gameDir() { return gameDir; }
    public Path root() { return root; }
    public Path config() { return root.resolve("config.json"); }
    public Path downloads() { return root.resolve("downloads"); }
    public Path staging() { return root.resolve("staging"); }
    public Path backups() { return root.resolve("backups"); }
    public Path transactions() { return root.resolve("transactions"); }
    public Path pending() { return transactions().resolve("pending_activation.json"); }
    public Path journal() { return transactions().resolve("active_transaction.json"); }
    public Path lock() { return root.resolve("instance.lock"); }
}
