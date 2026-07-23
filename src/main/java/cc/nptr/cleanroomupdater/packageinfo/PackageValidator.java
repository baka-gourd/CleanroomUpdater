package cc.nptr.cleanroomupdater.packageinfo;

import cc.nptr.cleanroomupdater.json.Jsons;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;

public final class PackageValidator {
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_-]{0,127}");

    public PackagePlan installer(Path archive, String targetVersion, Platform platform) throws IOException {
        validateVersion(targetVersion);
        ZipGuard.validate(archive);
        try (ZipContents zip = new ZipContents(archive)) {
            JsonObject version = zip.json("version.json");
            JsonObject profile = zip.json("install_profile.json");
            String id = Jsons.requiredString(version, "id");
            if (!id.endsWith("-" + targetVersion)) throw new IOException("Installer version.json does not match API version");
            if (!Jsons.requiredString(profile, "version").equals(id) || !"1.12.2".equals(Jsons.requiredString(profile, "minecraft"))) {
                throw new IOException("Installer profile version is inconsistent");
            }
            List<LibrarySpec> libraries = libraries(version, platform);
            LibrarySpec universal = uniqueUniversal(libraries, targetVersion);
            String universalEntry = "maven/" + universal.path();
            verifyEmbedded(zip, universalEntry, universal);
            Map<String, JsonObject> metadata = new LinkedHashMap<String, JsonObject>();
            metadata.put("version.json", version);
            metadata.put("install_profile.json", profile);
            return new PackagePlan(PackagePlan.Kind.INSTALLER, targetVersion, archive, libraries, universal, universalEntry, metadata);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid installer package", exception);
        }
    }

    public PackagePlan mmc(Path archive, String targetVersion, Platform platform) throws IOException {
        validateVersion(targetVersion);
        ZipGuard.validate(archive);
        try (ZipContents zip = new ZipContents(archive)) {
            JsonObject pack = zip.json("mmc-pack.json");
            JsonObject minecraft = zip.json("patches/net.minecraft.json");
            JsonObject cleanroom = zip.json("patches/net.minecraftforge.json");
            JsonObject lwjgl = zip.json("patches/org.lwjgl3.json");
            requirePatch(minecraft, "net.minecraft", "1.12.2");
            requirePatch(cleanroom, "net.minecraftforge", targetVersion);
            String lwjglVersion = Jsons.requiredString(lwjgl, "version");
            requirePatch(lwjgl, "org.lwjgl3", lwjglVersion);
            validateComponents(pack, targetVersion, lwjglVersion);

            List<LibrarySpec> libraries = new ArrayList<LibrarySpec>();
            libraries.addAll(libraries(minecraft, platform));
            libraries.addAll(libraries(cleanroom, platform));
            libraries.addAll(libraries(lwjgl, platform));
            rejectDuplicatePaths(libraries);
            LibrarySpec universal = uniqueUniversal(libraries, targetVersion);
            String localEntry = "libraries/cleanroom-" + targetVersion + "-universal.jar";
            String universalEntry = zip.contains(localEntry) ? localEntry : null;
            if (universalEntry != null) verifyEmbedded(zip, universalEntry, universal);
            if (universalEntry == null && universal.url() == null) throw new IOException("MMC universal JAR has no trusted source");

            Map<String, JsonObject> metadata = new LinkedHashMap<String, JsonObject>();
            metadata.put("mmc-pack.json", pack);
            metadata.put("patches/net.minecraft.json", minecraft);
            metadata.put("patches/net.minecraftforge.json", cleanroom);
            metadata.put("patches/org.lwjgl3.json", lwjgl);
            return new PackagePlan(PackagePlan.Kind.MMC, targetVersion, archive, libraries, universal, universalEntry, metadata);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid MMC package", exception);
        }
    }

    private static List<LibrarySpec> libraries(JsonObject json, Platform platform) throws IOException {
        if (!json.has("libraries") || !json.get("libraries").isJsonArray()) throw new IOException("Missing libraries array");
        List<LibrarySpec> result = new ArrayList<LibrarySpec>();
        for (JsonElement element : json.getAsJsonArray("libraries")) {
            if (!element.isJsonObject()) throw new IOException("Invalid library entry");
            JsonObject library = element.getAsJsonObject();
            if (LibrarySpec.applies(library, platform)) result.add(LibrarySpec.parse(library));
        }
        rejectDuplicatePaths(result);
        return result;
    }

    private static void rejectDuplicatePaths(List<LibrarySpec> libraries) throws IOException {
        Map<String, LibrarySpec> paths = new HashMap<String, LibrarySpec>();
        for (LibrarySpec library : libraries) {
            LibrarySpec previous = paths.put(library.path(), library);
            if (previous != null && (!previous.sha1().equals(library.sha1()) || previous.size() != library.size())) {
                throw new IOException("Conflicting library path: " + library.path());
            }
        }
    }

    private static LibrarySpec uniqueUniversal(List<LibrarySpec> libraries, String version) throws IOException {
        LibrarySpec result = null;
        for (LibrarySpec library : libraries) if (library.isCleanroom(version)) {
            if (result != null) throw new IOException("Duplicate Cleanroom universal library");
            result = library;
        }
        if (result == null) throw new IOException("Missing Cleanroom universal library");
        return result;
    }

    private static void verifyEmbedded(ZipContents zip, String entryName, LibrarySpec library) throws IOException {
        ZipEntry entry = zip.required(entryName);
        if (entry.getSize() != library.size()) throw new IOException("Embedded universal JAR size mismatch");
        if (!zip.hash(entryName, "SHA-1").equals(library.sha1())) throw new IOException("Embedded universal JAR SHA-1 mismatch");
    }

    private static void requirePatch(JsonObject patch, String uid, String version) throws IOException {
        if (!uid.equals(Jsons.requiredString(patch, "uid")) || !version.equals(Jsons.requiredString(patch, "version")) ||
                !patch.has("formatVersion") || patch.get("formatVersion").getAsInt() != 1) {
            throw new IOException("Invalid MMC patch: " + uid);
        }
    }

    private static void validateComponents(JsonObject pack, String version, String lwjglVersion) throws IOException {
        if (!pack.has("formatVersion") || pack.get("formatVersion").getAsInt() != 1 || !pack.has("components")) throw new IOException("Invalid mmc-pack.json");
        Map<String, String> required = new HashMap<String, String>();
        required.put("net.minecraft", "1.12.2");
        required.put("net.minecraftforge", version);
        required.put("org.lwjgl3", lwjglVersion);
        if (!pack.get("components").isJsonArray()) throw new IOException("Invalid MMC components");
        Set<String> seen = new HashSet<String>();
        for (JsonElement element : pack.getAsJsonArray("components")) {
            if (!element.isJsonObject()) throw new IOException("Invalid MMC component entry");
            JsonObject component = element.getAsJsonObject();
            String uid = Jsons.requiredString(component, "uid");
            if (required.containsKey(uid)) {
                if (!seen.add(uid)) throw new IOException("Duplicate MMC component: " + uid);
                if (!required.get(uid).equals(Jsons.requiredString(component, "version"))) throw new IOException("MMC component version mismatch: " + uid);
            }
        }
        if (!seen.containsAll(required.keySet())) {
            Set<String> missing = new HashSet<String>(required.keySet());
            missing.removeAll(seen);
            throw new IOException("Missing MMC components: " + missing);
        }
    }

    private static void validateVersion(String version) {
        if (version == null || !VERSION.matcher(version).matches()) throw new IllegalArgumentException("Unsafe version string");
    }
}
