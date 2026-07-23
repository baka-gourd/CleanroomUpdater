package cc.nptr.cleanroomupdater.transaction;

import java.util.ArrayList;
import java.util.List;

public final class ActivationRecord {
    public int schema = 1;
    public String id;
    public String state;
    public String kind;
    public String version;
    public String scopeRoot;
    public List<Change> changes = new ArrayList<Change>();

    public static final class Change {
        public String target;
        public String backup;
        public String oldSha256;
        public String newSha256;
    }
}
