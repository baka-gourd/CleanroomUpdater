package cc.nptr.cleanroomupdater.install;

import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.packageinfo.PackagePlan;
import cc.nptr.cleanroomupdater.security.SafePaths;
import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.DirectoryStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

public final class LayoutDetector {
    public DetectedLayout detect(Path gameDir, Map<String, String> launchArguments) throws IOException {
        Path game = gameDir.toAbsolutePath().normalize();
        Path parent = game.getParent();
        if (parent != null && Files.isRegularFile(parent.resolve("mmc-pack.json")) &&
                Files.isRegularFile(parent.resolve("patches/net.minecraftforge.json")) &&
                Files.isRegularFile(parent.resolve("patches/net.minecraft.json")) &&
                Files.isRegularFile(parent.resolve("patches/org.lwjgl3.json"))) {
            validateMmc(parent);
            return new DetectedLayout(PackagePlan.Kind.MMC, parent, null);
        }

        String id = launchArguments == null ? null : launchArguments.get("--version");
        if (id == null || !id.matches("[A-Za-z0-9._+\\-]+")) throw new IOException("Cannot identify a standard installer version id");
        Set<Path> roots = new LinkedHashSet<Path>();
        roots.add(game);
        if (parent != null) roots.add(parent);
        // Launchers such as HMCL may use the selected version directory itself as
        // gameDir: <launcherRoot>/versions/<versionId>. In that layout the global
        // versions and libraries directories live two levels above gameDir.
        if (parent != null && parent.getFileName() != null &&
                "versions".equalsIgnoreCase(parent.getFileName().toString()) &&
                parent.getParent() != null) {
            roots.add(parent.getParent());
        }
        List<InstallerMatch> matches = new ArrayList<InstallerMatch>();
        for (Path root : roots) {
            InstallerMatch match = findInstaller(root, game, id);
            if (match != null) matches.add(match);
        }
        if (matches.size() != 1) throw new IOException(matches.isEmpty() ? "Cannot identify a standard installer layout" : "Ambiguous installer layout");
        InstallerMatch match = matches.get(0);
        return new DetectedLayout(PackagePlan.Kind.INSTALLER, match.root, match.metadataId, match.relativeJson);
    }

    private static void validateMmc(Path root) throws IOException {
        try {
            JsonObject pack = Jsons.readObject(root.resolve("mmc-pack.json"));
            JsonObject minecraft = Jsons.readObject(root.resolve("patches/net.minecraft.json"));
            JsonObject cleanroom = Jsons.readObject(root.resolve("patches/net.minecraftforge.json"));
            JsonObject lwjgl = Jsons.readObject(root.resolve("patches/org.lwjgl3.json"));
            if (!pack.has("formatVersion") || !pack.get("formatVersion").isJsonPrimitive() ||
                    pack.get("formatVersion").getAsInt() != 1) throw new IOException("Invalid mmc-pack.json format");
            String minecraftVersion = requirePatch(minecraft, "net.minecraft");
            if (!"1.12.2".equals(minecraftVersion)) throw new IOException("MMC Minecraft component is not 1.12.2");
            Map<String, String> required = new HashMap<String, String>();
            required.put("net.minecraft", minecraftVersion);
            required.put("net.minecraftforge", requirePatch(cleanroom, "net.minecraftforge"));
            required.put("org.lwjgl3", requirePatch(lwjgl, "org.lwjgl3"));
            if (!pack.has("components") || !pack.get("components").isJsonArray()) throw new IOException("MMC components are missing");
            Set<String> seen = new HashSet<String>();
            JsonArray components = pack.getAsJsonArray("components");
            for (JsonElement element : components) {
                if (!element.isJsonObject()) throw new IOException("Invalid MMC component");
                JsonObject component = element.getAsJsonObject();
                String uid = Jsons.requiredString(component, "uid");
                if (!required.containsKey(uid)) continue;
                if (!seen.add(uid)) throw new IOException("Duplicate MMC component: " + uid);
                if (!required.get(uid).equals(Jsons.requiredString(component, "version"))) {
                    throw new IOException("MMC component version does not match its patch: " + uid);
                }
            }
            if (!seen.containsAll(required.keySet())) throw new IOException("MMC pack is missing required Cleanroom components");
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid MMC instance layout", exception);
        }
    }

    private static String requirePatch(JsonObject patch, String uid) throws IOException {
        if (!uid.equals(Jsons.requiredString(patch, "uid")) || !patch.has("formatVersion") ||
                !patch.get("formatVersion").isJsonPrimitive() || patch.get("formatVersion").getAsInt() != 1) {
            throw new IOException("Invalid MMC patch: " + uid);
        }
        return Jsons.requiredString(patch, "version");
    }

    private static InstallerMatch findInstaller(Path root, Path gameDir, String launchId) throws IOException {
        if (!Files.isDirectory(root.resolve("libraries")) || !Files.isDirectory(root.resolve("versions"))) return null;
        Set<Path> versionDirectories = new LinkedHashSet<Path>();
        Path namedDirectory = root.resolve("versions").resolve(launchId);
        if (Files.isDirectory(namedDirectory)) versionDirectories.add(namedDirectory);
        Path versions = root.resolve("versions").toAbsolutePath().normalize();
        if (gameDir.getParent() != null && gameDir.getParent().toAbsolutePath().normalize().equals(versions)) {
            versionDirectories.add(gameDir);
        }

        List<InstallerMatch> matches = new ArrayList<InstallerMatch>();
        for (Path directory : versionDirectories) {
            try (DirectoryStream<Path> jsonFiles = Files.newDirectoryStream(directory, "*.json")) {
                for (Path versionJson : jsonFiles) {
                    InstallerMatch match = inspect(root, versionJson, launchId);
                    if (match != null) matches.add(match);
                    if (matches.size() > 64) throw new IOException("Too many candidate version JSON files");
                }
            }
        }
        if (matches.isEmpty()) return null;
        int best = -1;
        InstallerMatch selected = null;
        boolean ambiguous = false;
        for (InstallerMatch match : matches) {
            if (match.score > best) { best = match.score; selected = match; ambiguous = false; }
            else if (match.score == best) ambiguous = true;
        }
        if (ambiguous) throw new IOException("Ambiguous Cleanroom launch JSON files under " + root);
        return selected;
    }

    private static InstallerMatch inspect(Path root, Path versionJson, String launchId) {
        try {
            JsonObject json = Jsons.readObject(versionJson);
            if (!json.has("libraries") || !json.get("libraries").isJsonArray()) return null;
            for (JsonElement element : json.getAsJsonArray("libraries")) {
                if (!element.isJsonObject() || !element.getAsJsonObject().has("name")) continue;
                String name = element.getAsJsonObject().get("name").getAsString();
                if (name.startsWith("com.cleanroommc:cleanroom:")) {
                    String[] parts = name.split(":", -1);
                    if (parts.length != 3) return null;
                    String path = parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2] + ".jar";
                    if (!Files.isRegularFile(SafePaths.resolve(root.resolve("libraries"), path))) return null;
                    String metadataId = json.has("id") && json.get("id").isJsonPrimitive() ? json.get("id").getAsString() : launchId;
                    if (!metadataId.matches("[A-Za-z0-9._+\\-]+")) return null;
                    String fileName = versionJson.getFileName().toString();
                    String baseName = fileName.substring(0, fileName.length() - ".json".length());
                    int score = metadataId.equals(launchId) ? 3 : baseName.equals(launchId) ? 2 :
                            json.has("jar") && launchId.equals(json.get("jar").getAsString()) ? 1 : 0;
                    String relative = root.toAbsolutePath().normalize().relativize(versionJson.toAbsolutePath().normalize()).toString().replace('\\', '/');
                    return new InstallerMatch(root.toAbsolutePath().normalize(), metadataId, relative, score);
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private static final class InstallerMatch {
        private final Path root;
        private final String metadataId;
        private final String relativeJson;
        private final int score;

        private InstallerMatch(Path root, String metadataId, String relativeJson, int score) {
            this.root = root;
            this.metadataId = metadataId;
            this.relativeJson = relativeJson;
            this.score = score;
        }
    }
}
