package cc.nptr.cleanroomupdater.version;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Stack;

/**
 * Self-contained implementation of Maven's ComparableVersion rules.
 * It deliberately has no Forge or Maven runtime dependency because it is
 * loaded while Cleanroom is still assembling its class loader.
 */
public final class MavenComparableVersion implements Comparable<MavenComparableVersion> {
    private final String value;
    private final ListItem items;

    public MavenComparableVersion(String version) {
        if (version == null) throw new IllegalArgumentException("Version is missing");
        value = version;
        items = parse(version);
    }

    @Override public int compareTo(MavenComparableVersion other) {
        if (other == null) throw new NullPointerException("other");
        return items.compareTo(other.items);
    }

    @Override public String toString() { return value; }

    private static ListItem parse(String rawVersion) {
        String version = rawVersion.toLowerCase(Locale.ROOT);
        ListItem root = new ListItem();
        ListItem list = root;
        Stack<ListItem> stack = new Stack<ListItem>();
        stack.push(list);
        boolean digit = false;
        int start = 0;

        for (int index = 0; index < version.length(); index++) {
            char character = version.charAt(index);
            if (character == '.') {
                list.add(index == start ? IntegerItem.ZERO : parseItem(digit, version.substring(start, index), false));
                start = index + 1;
            } else if (character == '-') {
                list.add(index == start ? IntegerItem.ZERO : parseItem(digit, version.substring(start, index), false));
                start = index + 1;
                if (digit) {
                    list.normalize();
                    if (index + 1 < version.length() && Character.isDigit(version.charAt(index + 1))) {
                        ListItem nested = new ListItem();
                        list.add(nested);
                        list = nested;
                        stack.push(list);
                    }
                }
            } else if (Character.isDigit(character)) {
                if (!digit && index > start) {
                    list.add(parseItem(false, version.substring(start, index), true));
                    start = index;
                }
                digit = true;
            } else {
                if (digit && index > start) {
                    list.add(parseItem(true, version.substring(start, index), false));
                    start = index;
                }
                digit = false;
            }
        }
        if (version.length() > start) list.add(parseItem(digit, version.substring(start), false));
        while (!stack.isEmpty()) stack.pop().normalize();
        return root;
    }

    private static Item parseItem(boolean digit, String token, boolean followedByDigit) {
        return digit ? new IntegerItem(token) : new StringItem(token, followedByDigit);
    }

    private interface Item {
        int INTEGER = 0;
        int STRING = 1;
        int LIST = 2;

        int type();
        boolean isNull();
        int compareTo(Item other);
    }

    private static final class IntegerItem implements Item {
        private static final BigInteger ZERO_VALUE = BigInteger.ZERO;
        private static final IntegerItem ZERO = new IntegerItem();
        private final BigInteger number;

        private IntegerItem() { number = ZERO_VALUE; }
        private IntegerItem(String value) { number = new BigInteger(value); }

        @Override public int type() { return INTEGER; }
        @Override public boolean isNull() { return ZERO_VALUE.equals(number); }

        @Override public int compareTo(Item other) {
            if (other == null) return isNull() ? 0 : 1;
            switch (other.type()) {
                case INTEGER: return number.compareTo(((IntegerItem) other).number);
                case STRING:
                case LIST: return 1;
                default: throw new IllegalStateException("Unknown version item");
            }
        }
    }

    private static final class StringItem implements Item {
        private static final List<String> QUALIFIERS = Arrays.asList(
                "alpha", "beta", "milestone", "rc", "snapshot", "", "sp");
        private static final String RELEASE_INDEX = String.valueOf(QUALIFIERS.indexOf(""));
        private final String text;

        private StringItem(String raw, boolean followedByDigit) {
            String value = raw;
            if (followedByDigit && value.length() == 1) {
                if ("a".equals(value)) value = "alpha";
                else if ("b".equals(value)) value = "beta";
                else if ("m".equals(value)) value = "milestone";
            }
            if ("ga".equals(value) || "final".equals(value)) value = "";
            else if ("cr".equals(value)) value = "rc";
            text = value;
        }

        @Override public int type() { return STRING; }
        @Override public boolean isNull() { return comparableQualifier(text).equals(RELEASE_INDEX); }

        @Override public int compareTo(Item other) {
            if (other == null) return comparableQualifier(text).compareTo(RELEASE_INDEX);
            switch (other.type()) {
                case INTEGER:
                case LIST: return -1;
                case STRING: return comparableQualifier(text).compareTo(comparableQualifier(((StringItem) other).text));
                default: throw new IllegalStateException("Unknown version item");
            }
        }

        private static String comparableQualifier(String qualifier) {
            int index = QUALIFIERS.indexOf(qualifier);
            return index < 0 ? QUALIFIERS.size() + "-" + qualifier : String.valueOf(index);
        }
    }

    private static final class ListItem extends ArrayList<Item> implements Item {
        private static final long serialVersionUID = 1L;

        @Override public int type() { return LIST; }
        @Override public boolean isNull() { return isEmpty(); }

        private void normalize() {
            for (ListIterator<Item> iterator = listIterator(size()); iterator.hasPrevious();) {
                if (iterator.previous().isNull()) iterator.remove();
                else break;
            }
        }

        @Override public int compareTo(Item other) {
            if (other == null) return isEmpty() ? 0 : get(0).compareTo(null);
            switch (other.type()) {
                case INTEGER: return -1;
                case STRING: return 1;
                case LIST:
                    Iterator<Item> left = iterator();
                    Iterator<Item> right = ((ListItem) other).iterator();
                    while (left.hasNext() || right.hasNext()) {
                        Item leftItem = left.hasNext() ? left.next() : null;
                        Item rightItem = right.hasNext() ? right.next() : null;
                        int result = leftItem == null ? -rightItem.compareTo(null) : leftItem.compareTo(rightItem);
                        if (result != 0) return result;
                    }
                    return 0;
                default: throw new IllegalStateException("Unknown version item");
            }
        }
    }
}
