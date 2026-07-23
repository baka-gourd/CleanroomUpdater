package cc.nptr.cleanroomupdater.install;

import cc.nptr.cleanroomupdater.io.AtomicFiles;
import cc.nptr.cleanroomupdater.json.Jsons;
import cc.nptr.cleanroomupdater.packageinfo.PackagePlan;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class MetadataBuilder {
    public Map<String, Path> build(PackagePlan plan, DetectedLayout layout, Path staging) throws IOException {
        Files.createDirectories(staging);
        if (plan.kind() == PackagePlan.Kind.INSTALLER) return installer(plan, layout, staging);
        return mmc(plan, layout, staging);
    }

    private Map<String, Path> installer(PackagePlan plan, DetectedLayout layout, Path staging) throws IOException {
        JsonObject version = plan.metadata().get("version.json").deepCopy();
        version.addProperty("id", layout.versionId());
        String relative = layout.versionJsonRelative();
        if (relative == null) throw new IOException("Installer launch JSON path was not detected");
        Path output = staging.resolve("version.json");
        AtomicFiles.writeUtf8(output, Jsons.GSON.toJson(version));
        Map<String, Path> result = new LinkedHashMap<String, Path>();
        result.put(relative, output);
        return result;
    }

    private Map<String, Path> mmc(PackagePlan plan, DetectedLayout layout, Path staging) throws IOException {
        JsonObject current = Jsons.readObject(layout.root().resolve("mmc-pack.json"));
        JsonObject target = plan.metadata().get("mmc-pack.json");
        current.addProperty("formatVersion", 1);
        current.add("components", mergeComponents(current.getAsJsonArray("components"), target.getAsJsonArray("components")));
        Map<String, JsonObject> values = new LinkedHashMap<String, JsonObject>();
        values.put("mmc-pack.json", current);
        values.put("patches/net.minecraft.json", plan.metadata().get("patches/net.minecraft.json"));
        values.put("patches/net.minecraftforge.json", plan.metadata().get("patches/net.minecraftforge.json"));
        values.put("patches/org.lwjgl3.json", plan.metadata().get("patches/org.lwjgl3.json"));
        Map<String, Path> result = new LinkedHashMap<String, Path>();
        for (Map.Entry<String, JsonObject> entry : values.entrySet()) {
            Path output = staging.resolve(entry.getKey().replace('/', '_'));
            AtomicFiles.writeUtf8(output, Jsons.GSON.toJson(entry.getValue()));
            result.put(entry.getKey(), output);
        }
        return result;
    }

    private static JsonArray mergeComponents(JsonArray current, JsonArray target) throws IOException {
        if (current == null || target == null) throw new IOException("Missing MMC components");
        Map<String, JsonObject> replacements = new LinkedHashMap<String, JsonObject>();
        for (JsonElement element : target) {
            if (!element.isJsonObject()) throw new IOException("Invalid target MMC component");
            JsonObject component = element.getAsJsonObject();
            String uid = Jsons.requiredString(component, "uid");
            if (uid.equals("net.minecraft") || uid.equals("net.minecraftforge") || uid.equals("org.lwjgl3")) {
                if (replacements.put(uid, component) != null) throw new IOException("Duplicate target MMC component: " + uid);
            }
        }
        if (replacements.size() != 3) throw new IOException("Target MMC pack is missing required components");
        JsonArray merged = new JsonArray();
        Set<String> replaced = new HashSet<String>();
        for (JsonElement element : current) {
            if (!element.isJsonObject()) throw new IOException("Invalid current MMC component");
            JsonObject component = element.getAsJsonObject();
            String uid = Jsons.requiredString(component, "uid");
            JsonObject replacement = replacements.get(uid);
            if (replacement != null) {
                if (!replaced.add(uid)) throw new IOException("Duplicate current MMC component: " + uid);
                merged.add(replacement.deepCopy());
            } else {
                merged.add(component.deepCopy());
            }
        }
        for (Map.Entry<String, JsonObject> replacement : replacements.entrySet()) {
            if (!replaced.contains(replacement.getKey())) merged.add(replacement.getValue().deepCopy());
        }
        return merged;
    }
}
