package cc.nptr.cleanroomupdater.cli;

import cc.nptr.cleanroomupdater.install.InstanceLock;
import cc.nptr.cleanroomupdater.runtime.UpdaterPaths;
import cc.nptr.cleanroomupdater.transaction.ActivationManager;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class CleanroomUpdaterCli {
    private CleanroomUpdaterCli() {}

    public static void main(String[] arguments) {
        if (arguments.length != 2 || !"--rollback".equals(arguments[0])) {
            System.err.println("Usage: java -jar cleanroomupdater-<version>.jar --rollback <gameDir>");
            System.exit(2);
        }
        try {
            Path gameDir = Paths.get(arguments[1]).toAbsolutePath().normalize();
            UpdaterPaths paths = new UpdaterPaths(gameDir);
            paths.create();
            try (InstanceLock ignored = InstanceLock.acquire(paths.lock())) {
                new ActivationManager(paths).commandLineRollback();
            }
            System.out.println("Cleanroom launch metadata was restored successfully.");
        } catch (Exception exception) {
            System.err.println("Rollback failed: " + exception.getMessage());
            System.exit(1);
        }
    }
}
