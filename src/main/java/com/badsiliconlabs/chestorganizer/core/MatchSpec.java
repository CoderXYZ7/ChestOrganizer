package com.badsiliconlabs.chestorganizer.core;

import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * One "match" expression from the category rules file. Pure logic so it can be unit tested.
 *
 * <ul>
 *   <li>{@code #c:ingots} - item is in the tag</li>
 *   <li>{@code @create} - item comes from the mod with that id</li>
 *   <li>{@code minecraft:torch} - exact item id</li>
 *   <li>{@code minecraft:*_slab} - item id with {@code *} wildcards</li>
 *   <li>{@code /.*_ore$/} - item id matches the regular expression</li>
 * </ul>
 */
public final class MatchSpec {

    public enum Kind { TAG, NAMESPACE, EXACT, GLOB, REGEX }

    private final Kind kind;
    private final String value;
    private final Pattern pattern;

    private MatchSpec(Kind kind, String value, Pattern pattern) {
        this.kind = kind;
        this.value = value;
        this.pattern = pattern;
    }

    public static MatchSpec parse(String raw) {
        if (raw == null)
            throw new IllegalArgumentException("match is missing");
        String s = raw.trim();
        if (s.isEmpty())
            throw new IllegalArgumentException("match is empty");

        if (s.startsWith("#"))
            return new MatchSpec(Kind.TAG, withNamespace(s.substring(1)), null);
        if (s.startsWith("@"))
            return new MatchSpec(Kind.NAMESPACE, s.substring(1).toLowerCase(Locale.ROOT), null);
        if (s.length() >= 2 && s.startsWith("/") && s.endsWith("/")) {
            try {
                return new MatchSpec(Kind.REGEX, s, Pattern.compile(s.substring(1, s.length() - 1)));
            } catch (PatternSyntaxException ex) {
                throw new IllegalArgumentException("bad regular expression " + s + ": " + ex.getDescription());
            }
        }
        String id = withNamespace(s);
        if (id.contains("*")) {
            StringBuilder re = new StringBuilder();
            for (String part : id.split("\\*", -1)) {
                if (!re.isEmpty())
                    re.append(".*");
                re.append(Pattern.quote(part));
            }
            return new MatchSpec(Kind.GLOB, id, Pattern.compile(re.toString()));
        }
        return new MatchSpec(Kind.EXACT, id, null);
    }

    private static String withNamespace(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.contains(":") ? lower : "minecraft:" + lower;
    }

    public Kind kind() {
        return kind;
    }

    /** For TAG specs, the tag id without the leading '#'. */
    public String value() {
        return value;
    }

    /**
     * @param itemId namespaced item id, e.g. {@code minecraft:stone}
     * @param hasTag answers whether the item is in a tag (given as a namespaced tag id)
     */
    public boolean matches(String itemId, Predicate<String> hasTag) {
        return switch (kind) {
            case TAG -> hasTag.test(value);
            case NAMESPACE -> itemId.startsWith(value + ":");
            case EXACT -> itemId.equals(value);
            case GLOB, REGEX -> pattern.matcher(itemId).matches();
        };
    }

    @Override
    public String toString() {
        return kind == Kind.TAG ? "#" + value : kind == Kind.NAMESPACE ? "@" + value : value;
    }
}
