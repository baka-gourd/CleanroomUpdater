package cc.nptr.cleanroomupdater.packageinfo;

import java.util.Locale;

public final class Platform {
    private final String os;
    private final String arch;

    public Platform(String os, String arch) {
        this.os = os;
        this.arch = arch;
    }

    public static Platform current() {
        String rawOs = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String os = rawOs.contains("win") ? "windows" : rawOs.contains("mac") || rawOs.contains("darwin") ? "osx" : "linux";
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return new Platform(os, arch);
    }

    public String os() { return os; }
    public String arch() { return arch; }
}
