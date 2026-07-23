package cc.nptr.cleanroomupdater.security;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Digest {
    private static final Pattern SHA256 = Pattern.compile("sha256:([0-9a-f]{64})");
    private final String hex;

    private Digest(String hex) {
        this.hex = hex;
    }

    public static Digest parseSha256(String value) {
        if (value == null) throw new IllegalArgumentException("Missing SHA-256 digest");
        Matcher matcher = SHA256.matcher(value);
        if (!matcher.matches()) throw new IllegalArgumentException("Invalid digest: " + value);
        return new Digest(matcher.group(1));
    }

    public String hex() {
        return hex;
    }

    public boolean matches(byte[] actual) {
        byte[] expected = decode(hex);
        if (actual == null || actual.length != expected.length) return false;
        int difference = 0;
        for (int i = 0; i < expected.length; i++) difference |= expected[i] ^ actual[i];
        return difference == 0;
    }

    public static byte[] decode(String hex) {
        if (hex == null || (hex.length() & 1) != 0) throw new IllegalArgumentException("Invalid hex");
        byte[] result = new byte[hex.length() / 2];
        for (int i = 0; i < result.length; i++) {
            int high = Character.digit(hex.charAt(i * 2), 16);
            int low = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) throw new IllegalArgumentException("Invalid hex");
            result[i] = (byte) ((high << 4) | low);
        }
        return result;
    }

    public static String encode(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    @Override public String toString() { return "sha256:" + hex; }
    @Override public boolean equals(Object value) { return value instanceof Digest && hex.equals(((Digest) value).hex); }
    @Override public int hashCode() { return Objects.hash(hex); }
}
