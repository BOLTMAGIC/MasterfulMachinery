package io.ticticboom.mods.mm.builder.structure.generated;

import java.util.List;
import java.util.Map;

/**
 * One setting of a generated machine: a number (optionally with "Auto"), an on/off toggle (0/1) or a choice (an index
 * into {@code choices}, which are lang keys). Values outside the range are clamped.
 */
public record Param(String key, Kind kind, int min, int max, int def, List<String> choices) {
    /** "Let the generator choose" for {@link Kind#AUTO_NUMBER}. */
    public static final int AUTO = -1;

    public enum Kind { NUMBER, AUTO_NUMBER, TOGGLE, CHOICE }

    public static Param number(String key, int min, int max, int def) {
        return new Param(key, Kind.NUMBER, min, max, def, List.of());
    }

    public static Param autoNumber(String key, int min, int max) {
        return new Param(key, Kind.AUTO_NUMBER, min, max, AUTO, List.of());
    }

    public static Param toggle(String key, boolean def) {
        return new Param(key, Kind.TOGGLE, 0, 1, def ? 1 : 0, List.of());
    }

    public static Param choice(String key, List<String> choices, int def) {
        return new Param(key, Kind.CHOICE, 0, choices.size() - 1, def, List.copyOf(choices));
    }

    /** This setting's value in {@code values}, or its default; clamped, with {@link #AUTO} kept where allowed. */
    public int value(Map<String, Integer> values) {
        int value = values.getOrDefault(key, def);
        if (kind == Kind.AUTO_NUMBER && value == AUTO) return AUTO;
        return Math.max(min, Math.min(max, value));
    }

    /** The next value for a ◀ / ▶ click: Auto sits before the minimum and after the maximum. */
    public int step(int current, int direction) {
        if (kind == Kind.AUTO_NUMBER) {
            if (current == AUTO) return direction > 0 ? min : max;
            int next = current + direction;
            return next < min || next > max ? AUTO : next;
        }
        int span = max - min + 1;
        return min + Math.floorMod(current - min + direction, span);
    }
}
