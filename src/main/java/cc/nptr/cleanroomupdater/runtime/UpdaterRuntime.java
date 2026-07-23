package cc.nptr.cleanroomupdater.runtime;

import cc.nptr.cleanroomupdater.Reference;
import cc.nptr.cleanroomupdater.transaction.ActivationManager;
import com.cleanroommc.common.CleanroomVersion;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class UpdaterRuntime {
    public static final UpdaterRuntime INSTANCE = new UpdaterRuntime();
    private static final Logger LOGGER = LogManager.getLogger(Reference.MOD_NAME);
    private final AtomicBoolean started = new AtomicBoolean();
    private final UpdateStatus status = new UpdateStatus();
    private volatile UpdaterPaths paths;
    private volatile ActivationManager activation;
    private volatile String activationId;

    private UpdaterRuntime() {}

    public void start(File gameDirectory, Map<String, String> launchArguments) {
        if (!started.compareAndSet(false, true)) return;
        try {
            paths = new UpdaterPaths(gameDirectory.toPath());
            paths.create();
            activation = new ActivationManager(paths);
            String runningVersion = CleanroomVersion.getVersion();
            ActivationManager.BootResult boot = activation.beginBoot(runningVersion);
            activationId = boot.activationId();
            if (boot.action() == ActivationManager.BootAction.WAITING) {
                boolean restartLauncher = "INSTALLER".equals(boot.kind());
                status.ready("Cleanroom " + boot.version() + " is ready for the next launch", restartLauncher);
                LOGGER.warn("Pending Cleanroom {} was not selected by the launcher (running {}). " +
                                "Keeping the pending activation and skipping another update transaction{}",
                        boot.version(), runningVersion, restartLauncher ? "; fully restart the launcher" : "");
                return;
            }
            if (boot.action() == ActivationManager.BootAction.ROLLED_BACK) {
                status.set(UpdateStatus.State.ROLLED_BACK,
                        "Cleanroom " + boot.version() + " failed activation; previous launch metadata was restored");
                LOGGER.warn("Cleanroom {} did not complete its previous launch; old launch metadata was restored and " +
                        "the updater will not contact the API during this boot", boot.version());
                return;
            }
        } catch (Exception exception) {
            status.set(UpdateStatus.State.FAILED, "Activation recovery failed: " + exception.getMessage());
            LOGGER.error("Refusing to contact the update API because activation recovery failed", exception);
            return;
        }
        Map<String, String> arguments = launchArguments == null
                ? Collections.<String, String>emptyMap() : new HashMap<String, String>(launchArguments);
        Thread worker = new Thread(new UpdateCoordinator(paths, arguments, activation, status, LOGGER), "Cleanroom Updater");
        worker.setDaemon(true);
        worker.setUncaughtExceptionHandler((thread, failure) -> {
            status.set(UpdateStatus.State.FAILED, "Updater thread failed: " + failure.getMessage());
            LOGGER.error("Uncaught updater failure", failure);
        });
        worker.start();
    }

    public void markHealthy() {
        ActivationManager manager = activation;
        if (manager == null) return;
        try {
            manager.markHealthy(activationId, CleanroomVersion.getVersion());
        } catch (Exception exception) {
            LOGGER.error("Could not record a healthy Cleanroom activation", exception);
        }
    }

    public UpdateStatus status() { return status; }
    public UpdaterPaths paths() { return paths; }
}
