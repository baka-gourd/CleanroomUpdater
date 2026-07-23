package cc.nptr.cleanroomupdater.install;

import cc.nptr.cleanroomupdater.io.AtomicFiles;
import cc.nptr.cleanroomupdater.packageinfo.LibrarySpec;
import cc.nptr.cleanroomupdater.packageinfo.PackagePlan;
import cc.nptr.cleanroomupdater.packageinfo.ZipContents;
import cc.nptr.cleanroomupdater.security.Hashing;
import cc.nptr.cleanroomupdater.security.SafePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Installs only the embedded Installer universal JAR; launchers resolve every other library. */
public final class LibraryInstaller {
    public void installInstallerUniversal(PackagePlan plan, Path librariesRoot, Path stagingRoot) throws IOException {
        if (plan.kind() != PackagePlan.Kind.INSTALLER || plan.universalEntry() == null) {
            throw new IOException("Installer package has no embedded universal JAR");
        }
        LibrarySpec universal = plan.universal();
        Path target = SafePaths.resolve(librariesRoot, universal.path());
        if (valid(target, universal)) return;

        Path staged = SafePaths.resolve(stagingRoot, universal.path());
        Files.createDirectories(staged.getParent());
        try (ZipContents zip = new ZipContents(plan.archive())) {
            zip.extract(plan.universalEntry(), staged);
        }
        if (!valid(staged, universal)) {
            Files.deleteIfExists(staged);
            throw new IOException("Embedded Cleanroom universal JAR failed verification");
        }
        AtomicFiles.move(staged, target);
    }

    private static boolean valid(Path path, LibrarySpec library) throws IOException {
        return Files.isRegularFile(path) && Files.size(path) == library.size()
                && Hashing.file(path, "SHA-1").equals(library.sha1());
    }
}
