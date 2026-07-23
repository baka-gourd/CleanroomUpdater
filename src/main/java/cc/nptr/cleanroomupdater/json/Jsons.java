package cc.nptr.cleanroomupdater.json;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Jsons {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private Jsons() {}

    public static JsonObject parseObject(Reader reader, String description) {
        JsonElement element = new JsonParser().parse(reader);
        if (!element.isJsonObject()) throw new IllegalArgumentException(description + " must be a JSON object");
        return element.getAsJsonObject();
    }

    public static JsonObject readObject(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return parseObject(reader, path.toString());
        }
    }

    public static String requiredString(JsonObject object, String name) {
        if (!object.has(name) || !object.get(name).isJsonPrimitive() || !object.get(name).getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Missing or invalid string field: " + name);
        }
        String value = object.get(name).getAsString();
        if (value.isEmpty()) throw new IllegalArgumentException("Empty string field: " + name);
        return value;
    }

    public static long requiredLong(JsonObject object, String name) {
        if (!object.has(name) || !object.get(name).isJsonPrimitive() || !object.get(name).getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Missing or invalid number field: " + name);
        }
        long value = object.get(name).getAsLong();
        if (value < 0) throw new IllegalArgumentException("Negative field: " + name);
        return value;
    }
}
