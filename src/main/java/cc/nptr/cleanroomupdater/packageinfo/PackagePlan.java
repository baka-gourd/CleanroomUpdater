package cc.nptr.cleanroomupdater.packageinfo;

import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class PackagePlan {
    public enum Kind { INSTALLER, MMC }

    private final Kind kind;
    private final String version;
    private final Path archive;
    private final List<LibrarySpec> libraries;
    private final LibrarySpec universal;
    private final String universalEntry;
    private final Map<String, JsonObject> metadata;

    public PackagePlan(Kind kind, String version, Path archive, List<LibrarySpec> libraries,
                       LibrarySpec universal, String universalEntry, Map<String, JsonObject> metadata) {
        this.kind = kind;
        this.version = version;
        this.archive = archive;
        this.libraries = Collections.unmodifiableList(libraries);
        this.universal = universal;
        this.universalEntry = universalEntry;
        this.metadata = Collections.unmodifiableMap(metadata);
    }

    public Kind kind() { return kind; }
    public String version() { return version; }
    public Path archive() { return archive; }
    public List<LibrarySpec> libraries() { return libraries; }
    public LibrarySpec universal() { return universal; }
    public String universalEntry() { return universalEntry; }
    public Map<String, JsonObject> metadata() { return metadata; }
}
