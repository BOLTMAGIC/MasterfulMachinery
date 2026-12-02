package io.ticticboom.mods.mm.builder.structure.variant;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Which block goes into each variant slot. Choices with a count take that many slots first, in order; the slots left
 * are split evenly among the "auto" choices (the remainder to the first ones); whatever stays empty keeps the slot
 * block ({@code null} here).
 */
public final class VariantDistribution {
    /** A count meaning "share the slots left with the other auto choices". */
    public static final int AUTO = -1;

    /** One category's pick: its block ({@code null} = none) and how many slots it takes ({@link #AUTO} = share). */
    public record Choice<T>(@Nullable T block, int count) {
    }

    /**
     * @param slots    the block for each slot in slot order, {@code null} where the slot block stays
     * @param overflow whether the picks asked for more slots than there are
     */
    public record Result<T>(List<@Nullable T> slots, boolean overflow) {
    }

    private VariantDistribution() {
    }

    public static <T> Result<T> assign(int slots, List<Choice<T>> choices) {
        List<T> out = new ArrayList<>(slots);
        boolean overflow = false;
        int remaining = slots;
        List<T> auto = new ArrayList<>();
        for (Choice<T> choice : choices) {
            if (choice.block() == null) continue;
            if (choice.count() == AUTO) {
                auto.add(choice.block());
                continue;
            }
            int take = Math.min(Math.max(0, choice.count()), remaining);
            if (take < choice.count()) overflow = true;
            for (int i = 0; i < take; i++) out.add(choice.block());
            remaining -= take;
        }
        if (!auto.isEmpty()) {
            int base = remaining / auto.size();
            int extra = remaining % auto.size();
            for (int i = 0; i < auto.size(); i++) {
                int take = base + (i < extra ? 1 : 0);
                if (take == 0) overflow = true;
                for (int j = 0; j < take; j++) out.add(auto.get(i));
            }
        }
        while (out.size() < slots) out.add(null);
        return new Result<>(out, overflow);
    }
}
