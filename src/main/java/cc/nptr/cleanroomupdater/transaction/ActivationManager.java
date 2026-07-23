package cc.nptr.cleanroomupdater.transaction;

import cc.nptr.cleanroomupdater.io.AtomicFiles;
import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.runtime.UpdaterPaths;
import cc.nptr.cleanroomupdater.security.Hashing;
import cc.nptr.cleanroomupdater.security.SafePaths;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class ActivationManager {
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private final UpdaterPaths paths;

    public ActivationManager(UpdaterPaths paths) { this.paths = paths; }

    public BootResult beginBoot(String runningVersion) throws IOException {
        recoverInterrupted();
        if (!Files.exists(paths.pending())) return BootResult.none();
        ActivationRecord record = read(paths.pending());
        validateRecord(record);
        if ("PENDING".equals(record.state)) {
            // Some launchers keep their resolved version JSON in memory. A game
            // process still running the old version is not an activation attempt.
            if (!record.version.equals(runningVersion)) return BootResult.waiting(record.version, record.kind);
            record.state = "ATTEMPTED";
            write(paths.pending(), record);
            return BootResult.attempting(record.id, record.version, record.kind);
        }
        if ("ATTEMPTED".equals(record.state)) {
            rollback(record, true);
            Files.deleteIfExists(paths.pending());
            return BootResult.rolledBack(record.version, record.kind);
        }
        if ("HEALTHY".equals(record.state)) {
            finalizeHealthy(record);
            return BootResult.none();
        }
        throw new IOException("Unknown activation state");
    }

    public void markHealthy(String activationId, String runningVersion) throws IOException {
        if (activationId == null || !Files.exists(paths.pending())) return;
        ActivationRecord record = read(paths.pending());
        if (!activationId.equals(record.id) || !"ATTEMPTED".equals(record.state) ||
                !record.version.equals(runningVersion)) return;
        record.state = "HEALTHY";
        write(paths.pending(), record);
        finalizeHealthy(record);
    }

    public void replace(String kind, String version, Path scopeRoot, Map<String, Path> stagedMetadata) throws IOException {
        if (Files.exists(paths.pending())) throw new IOException("A Cleanroom activation is already pending");
        Path normalizedScope = allowedScope(scopeRoot);
        ActivationRecord record = new ActivationRecord();
        record.id = UUID.randomUUID().toString();
        record.state = "PREPARED";
        record.kind = kind;
        record.version = version;
        record.scopeRoot = normalizedScope.toString();
        boolean metadataChanged = false;
        for (Map.Entry<String, Path> item : stagedMetadata.entrySet()) {
            String relative = validateTarget(kind, item.getKey());
            Path target = SafePaths.resolve(normalizedScope, relative);
            if (!Files.isRegularFile(target)) throw new IOException("Launch metadata does not exist: " + target);
            Path staged = item.getValue().toAbsolutePath().normalize();
            if (!Files.isRegularFile(staged)) throw new IOException("Staged metadata does not exist: " + staged);
            AtomicFiles.requireAtomicReplace(target);
            ActivationRecord.Change change = new ActivationRecord.Change();
            change.target = relative;
            change.backup = record.id + "/" + relative.replace('/', '_');
            Path backup = SafePaths.resolve(paths.backups(), change.backup);
            AtomicFiles.copy(target, backup);
            change.oldSha256 = Hashing.file(backup, "SHA-256");
            change.newSha256 = Hashing.file(staged, "SHA-256");
            metadataChanged |= !change.oldSha256.equals(change.newSha256);
            record.changes.add(change);
        }
        if (!metadataChanged) throw new IOException("Launch metadata already targets Cleanroom " + version);
        write(paths.journal(), record);

        boolean committed = false;
        try {
            for (ActivationRecord.Change change : record.changes) {
                AtomicFiles.copy(stagedMetadata.get(change.target), SafePaths.resolve(normalizedScope, change.target));
            }
            record.state = "PENDING";
            write(paths.pending(), record);
            committed = true;
        } catch (IOException exception) {
            try { rollback(record, false); } catch (IOException restoreFailure) { exception.addSuppressed(restoreFailure); }
            throw exception;
        }
        if (committed) {
            try { Files.deleteIfExists(paths.journal()); }
            catch (IOException ignored) {
                // pending_activation.json is the commit point. A stale journal is
                // reconciled against it and the installed hashes on the next boot.
            }
        }
    }

    public void commandLineRollback() throws IOException {
        recoverInterrupted();
        if (!Files.exists(paths.pending())) throw new IOException("No pending activation exists");
        ActivationRecord record = read(paths.pending());
        rollback(record, true);
        Files.deleteIfExists(paths.pending());
    }

    public void recoverInterrupted() throws IOException {
        if (!Files.exists(paths.journal())) return;
        ActivationRecord record = read(paths.journal());
        validateRecord(record);
        if (Files.exists(paths.pending())) {
            ActivationRecord pending = read(paths.pending());
            validateRecord(pending);
            if (record.id.equals(pending.id) && isInstalled(record, true) &&
                    ("PENDING".equals(pending.state) || "ATTEMPTED".equals(pending.state) || "HEALTHY".equals(pending.state))) {
                try { Files.deleteIfExists(paths.journal()); }
                catch (IOException ignored) {
                    // The committed pending record and installed hashes are
                    // authoritative; a stale journal may be retried next boot.
                }
                return;
            }
        }
        rollback(record, false);
        if (Files.exists(paths.pending())) {
            ActivationRecord pending = read(paths.pending());
            if (record.id.equals(pending.id)) Files.deleteIfExists(paths.pending());
        }
        Files.deleteIfExists(paths.journal());
    }

    public String pendingVersion() throws IOException {
        if (!Files.exists(paths.pending())) return null;
        ActivationRecord record = read(paths.pending());
        validateRecord(record);
        return record.version;
    }

    public String pendingKind() throws IOException {
        if (!Files.exists(paths.pending())) return null;
        ActivationRecord record = read(paths.pending());
        validateRecord(record);
        return record.kind;
    }

    private void rollback(ActivationRecord record, boolean requireNewHash) throws IOException {
        validateRecord(record);
        Path scope = allowedScope(java.nio.file.Paths.get(record.scopeRoot));
        List<String> conflicts = new ArrayList<String>();
        for (ActivationRecord.Change change : record.changes) {
            Path target = SafePaths.resolve(scope, validateTarget(record.kind, change.target));
            String current = Files.isRegularFile(target) ? Hashing.file(target, "SHA-256") : "";
            if (requireNewHash && !current.equals(change.newSha256)) conflicts.add(change.target);
            if (!requireNewHash && !current.equals(change.newSha256) && !current.equals(change.oldSha256)) conflicts.add(change.target);
        }
        if (!conflicts.isEmpty()) throw new IOException("Launch metadata was manually modified; refusing rollback: " + conflicts);
        for (ActivationRecord.Change change : record.changes) {
            Path backup = SafePaths.resolve(paths.backups(), change.backup);
            if (!Files.isRegularFile(backup) || !Hashing.file(backup, "SHA-256").equals(change.oldSha256)) throw new IOException("Backup verification failed");
            AtomicFiles.copy(backup, SafePaths.resolve(scope, change.target));
        }
    }

    private boolean isInstalled(ActivationRecord record, boolean expectedNew) throws IOException {
        validateRecord(record);
        Path scope = allowedScope(java.nio.file.Paths.get(record.scopeRoot));
        for (ActivationRecord.Change change : record.changes) {
            Path target = SafePaths.resolve(scope, validateTarget(record.kind, change.target));
            if (!Files.isRegularFile(target)) return false;
            String expected = expectedNew ? change.newSha256 : change.oldSha256;
            if (!Hashing.file(target, "SHA-256").equals(expected)) return false;
        }
        return true;
    }

    private void finalizeHealthy(ActivationRecord record) throws IOException {
        write(paths.transactions().resolve("healthy-" + record.id + ".json"), record);
        Files.deleteIfExists(paths.pending());
    }

    private void validateRecord(ActivationRecord record) throws IOException {
        if (record == null || record.schema != 1 || record.id == null || record.state == null || record.kind == null ||
                record.version == null || record.scopeRoot == null || record.changes == null || record.changes.isEmpty()) {
            throw new IOException("Invalid activation record");
        }
        if (!"PREPARED".equals(record.state) && !"PENDING".equals(record.state) &&
                !"ATTEMPTED".equals(record.state) && !"HEALTHY".equals(record.state)) {
            throw new IOException("Invalid activation state");
        }
        for (ActivationRecord.Change change : record.changes) {
            validateTarget(record.kind, change.target);
            SafePaths.resolve(paths.backups(), change.backup);
            if (change.oldSha256 == null || change.newSha256 == null ||
                    !SHA256.matcher(change.oldSha256).matches() || !SHA256.matcher(change.newSha256).matches()) {
                throw new IOException("Invalid activation hashes");
            }
        }
    }

    private Path allowedScope(Path value) throws IOException {
        Path scope = value.toAbsolutePath().normalize();
        Path game = paths.gameDir();
        Path parent = game.getParent();
        boolean standardScope = scope.equals(game) || (parent != null && scope.equals(parent));
        boolean isolatedVersionScope = parent != null && parent.getFileName() != null &&
                "versions".equalsIgnoreCase(parent.getFileName().toString()) &&
                parent.getParent() != null && scope.equals(parent.getParent()) &&
                game.getFileName() != null &&
                Files.isDirectory(scope.resolve("versions").resolve(game.getFileName())) &&
                Files.isDirectory(scope.resolve("libraries"));
        if (!standardScope && !isolatedVersionScope) throw new IOException("Activation scope is outside the instance");
        return scope;
    }

    private static String validateTarget(String kind, String relative) throws IOException {
        if (relative == null) throw new IOException("Missing transaction target");
        try { cc.nptr.cleanroomupdater.security.SafePaths.zipEntry(relative); }
        catch (IllegalArgumentException exception) { throw new IOException(exception.getMessage(), exception); }
        if ("MMC".equals(kind)) {
            if (!relative.equals("mmc-pack.json") && !relative.equals("patches/net.minecraft.json") &&
                    !relative.equals("patches/net.minecraftforge.json") && !relative.equals("patches/org.lwjgl3.json")) {
                throw new IOException("Invalid MMC transaction target");
            }
        } else if ("INSTALLER".equals(kind)) {
            if (!relative.matches("versions/[A-Za-z0-9._+\\-]+/[A-Za-z0-9._+\\-]+\\.json")) throw new IOException("Invalid installer transaction target");
        } else throw new IOException("Invalid transaction kind");
        return relative;
    }

    private static ActivationRecord read(Path path) throws IOException {
        try { return Jsons.GSON.fromJson(Jsons.readObject(path), ActivationRecord.class); }
        catch (RuntimeException exception) { throw new IOException("Invalid transaction JSON: " + path, exception); }
    }

    private static void write(Path path, ActivationRecord record) throws IOException {
        AtomicFiles.writeUtf8(path, Jsons.GSON.toJson(record));
    }

    public enum BootAction { NONE, WAITING, ATTEMPTING, ROLLED_BACK }

    public static final class BootResult {
        private final BootAction action;
        private final String activationId;
        private final String version;
        private final String kind;

        private BootResult(BootAction action, String activationId, String version, String kind) {
            this.action = action;
            this.activationId = activationId;
            this.version = version;
            this.kind = kind;
        }

        private static BootResult none() { return new BootResult(BootAction.NONE, null, null, null); }
        private static BootResult waiting(String version, String kind) { return new BootResult(BootAction.WAITING, null, version, kind); }
        private static BootResult attempting(String id, String version, String kind) { return new BootResult(BootAction.ATTEMPTING, id, version, kind); }
        private static BootResult rolledBack(String version, String kind) { return new BootResult(BootAction.ROLLED_BACK, null, version, kind); }

        public BootAction action() { return action; }
        public String activationId() { return activationId; }
        public String version() { return version; }
        public String kind() { return kind; }
    }
}
