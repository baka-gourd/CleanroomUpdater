package cc.nptr.cleanroomupdater.runtime;

public final class UpdateStatus {
    public enum State { IDLE, DISABLED, CHECKING, UP_TO_DATE, PREPARING, READY, FAILED, ROLLED_BACK }

    private volatile Snapshot snapshot = new Snapshot(State.IDLE, "Updater has not started", false);

    public void set(State state, String message) {
        snapshot = new Snapshot(state, message, false);
    }

    public void ready(String message, boolean launcherRestartRequired) {
        snapshot = new Snapshot(State.READY, message, launcherRestartRequired);
    }

    public Snapshot snapshot() { return snapshot; }
    public State state() { return snapshot.state(); }
    public String message() { return snapshot.message(); }
    public boolean launcherRestartRequired() { return snapshot.launcherRestartRequired(); }

    public static final class Snapshot {
        private final State state;
        private final String message;
        private final boolean launcherRestartRequired;

        private Snapshot(State state, String message, boolean launcherRestartRequired) {
            if (state == null || message == null) throw new IllegalArgumentException("Update status is incomplete");
            this.state = state;
            this.message = message;
            this.launcherRestartRequired = launcherRestartRequired;
        }

        public State state() { return state; }
        public String message() { return message; }
        public boolean launcherRestartRequired() { return launcherRestartRequired; }
    }
}
