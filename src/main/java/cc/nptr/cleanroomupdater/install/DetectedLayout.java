package cc.nptr.cleanroomupdater.install;

import cc.nptr.cleanroomupdater.packageinfo.PackagePlan;

import java.nio.file.Path;

public final class DetectedLayout {
    private final PackagePlan.Kind kind;
    private final Path root;
    private final String versionId;
    private final String versionJsonRelative;

    public DetectedLayout(PackagePlan.Kind kind, Path root, String versionId) {
        this(kind, root, versionId, null);
    }

    public DetectedLayout(PackagePlan.Kind kind, Path root, String versionId, String versionJsonRelative) {
        this.kind = kind;
        this.root = root;
        this.versionId = versionId;
        this.versionJsonRelative = versionJsonRelative;
    }

    public PackagePlan.Kind kind() { return kind; }
    public Path root() { return root; }
    public String versionId() { return versionId; }
    public String versionJsonRelative() { return versionJsonRelative; }
    public Path libraries() { return root.resolve("libraries"); }
}
