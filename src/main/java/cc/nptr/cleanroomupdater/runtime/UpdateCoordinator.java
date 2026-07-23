package cc.nptr.cleanroomupdater.runtime;

import cc.nptr.cleanroomupdater.Reference;
import cc.nptr.cleanroomupdater.api.ApiRelease;
import cc.nptr.cleanroomupdater.api.CleanroomApiClient;
import cc.nptr.cleanroomupdater.install.DetectedLayout;
import cc.nptr.cleanroomupdater.install.InstanceLock;
import cc.nptr.cleanroomupdater.install.LayoutDetector;
import cc.nptr.cleanroomupdater.install.LibraryInstaller;
import cc.nptr.cleanroomupdater.install.MetadataBuilder;
import cc.nptr.cleanroomupdater.install.VersionPolicy;
import cc.nptr.cleanroomupdater.net.ArtifactDownloader;
import cc.nptr.cleanroomupdater.net.SecureHttp;
import cc.nptr.cleanroomupdater.packageinfo.PackagePlan;
import cc.nptr.cleanroomupdater.packageinfo.PackageValidator;
import cc.nptr.cleanroomupdater.packageinfo.Platform;
import cc.nptr.cleanroomupdater.transaction.ActivationManager;
import com.cleanroommc.common.CleanroomVersion;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

public final class UpdateCoordinator implements Runnable {
    private final UpdaterPaths paths;
    private final Map<String, String> launchArguments;
    private final ActivationManager activation;
    private final UpdateStatus status;
    private final Logger logger;

    public UpdateCoordinator(UpdaterPaths paths, Map<String, String> launchArguments, ActivationManager activation,
                             UpdateStatus status, Logger logger) {
        this.paths = paths;
        this.launchArguments = launchArguments;
        this.activation = activation;
        this.status = status;
        this.logger = logger;
    }

    @Override public void run() {
        try {
            UpdaterConfig config = UpdaterConfig.load(paths);
            boolean forced = config.forceUpdateOnce();
            if (forced) config.withoutForceUpdate().save(paths);
            if (!config.enabled() && !forced) {
                status.set(UpdateStatus.State.DISABLED, "Automatic Cleanroom updates are disabled");
                logger.info("Automatic updates are disabled; the API will not be requested");
                return;
            }
            status.set(UpdateStatus.State.CHECKING, "Checking for a Cleanroom update");
            SecureHttp http = new SecureHttp("CleanroomUpdater/" + Reference.VERSION,
                    config.connectTimeoutMillis(), config.readTimeoutMillis(), config.maxRedirects());
            ApiRelease release = new CleanroomApiClient(http).fetch();
            String current = CleanroomVersion.getVersion();
            if (!VersionPolicy.shouldUpdate(current, release.version())) {
                status.set(UpdateStatus.State.UP_TO_DATE, "Cleanroom " + current + " will be kept");
                logger.info("Cleanroom {} is not older than offered version {}; no update will be staged", current, release.version());
                return;
            }
            Instant eligibleAt = release.publishedAt().plus(config.cooldownDays(), ChronoUnit.DAYS);
            if (!forced && Instant.now().isBefore(eligibleAt)) {
                status.set(UpdateStatus.State.UP_TO_DATE, "Cleanroom " + release.version() + " is in its cooldown period");
                logger.info("Cleanroom {} was published at {} and remains in cooldown until {}",
                        release.version(), release.publishedAt(), eligibleAt);
                return;
            }

            DetectedLayout layout = new LayoutDetector().detect(paths.gameDir(), launchArguments);
            status.set(UpdateStatus.State.PREPARING, "Preparing Cleanroom " + release.version() + " for the next launch");
            try (InstanceLock ignored = InstanceLock.acquire(paths.lock())) {
                String transactionId = release.version() + "-" + UUID.randomUUID();
                Path staging = paths.staging().resolve(transactionId);
                Path artifact = staging.resolve(layout.kind() == PackagePlan.Kind.MMC ? "cleanroom.zip" : "cleanroom-installer.jar");
                ArtifactDownloader downloader = new ArtifactDownloader();
                PackagePlan plan;
                PackageValidator validator = new PackageValidator();
                if (layout.kind() == PackagePlan.Kind.MMC) {
                    downloader.download(http.source(release.mmc()), release.mmcDigest(), artifact);
                    plan = validator.mmc(artifact, release.version(), Platform.current());
                } else {
                    downloader.download(http.source(release.installer()), release.installerDigest(), artifact);
                    plan = validator.installer(artifact, release.version(), Platform.current());
                }
                // Launchers resolve dependencies declared by their version/component JSON.
                // The Installer universal is the sole exception: Cleanroom intentionally
                // publishes it inside the installer with an empty URL in version.json.
                if (layout.kind() == PackagePlan.Kind.INSTALLER) {
                    new LibraryInstaller().installInstallerUniversal(plan, layout.libraries(), staging.resolve("libraries"));
                }
                Map<String, Path> metadata = new MetadataBuilder().build(plan, layout, staging.resolve("metadata"));
                activation.replace(layout.kind().name(), release.version(), layout.root(), metadata);
            }
            status.ready("Cleanroom " + release.version() + " is ready for the next launch",
                    layout.kind() == PackagePlan.Kind.INSTALLER);
            logger.info("Cleanroom {} is staged and will activate on the next launch", release.version());
        } catch (Exception exception) {
            status.set(UpdateStatus.State.FAILED, "Cleanroom update failed: " + exception.getMessage());
            logger.error("Cleanroom update was not installed; existing launch metadata remains active", exception);
        }
    }
}
