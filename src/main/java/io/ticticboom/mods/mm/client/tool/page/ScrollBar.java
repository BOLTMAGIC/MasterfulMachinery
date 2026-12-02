package io.ticticboom.mods.mm.client.tool.page;

import net.minecraft.util.Mth;

/**
 * A vertical scroll bar's arithmetic: a {@code track} pixels tall track for content that scrolls by up to {@code max}
 * pixels. The thumb shrinks as the content grows (never below 10 px), and dragging it maps back to a scroll offset.
 */
public record ScrollBar(int track, int max) {
    private static final int MIN_THUMB = 10;

    public int thumb() {
        if (max <= 0) return track;
        return Math.min(track, Math.max(MIN_THUMB, track * track / (track + max)));
    }

    /** The thumb's top, from the track's top, at this scroll offset. */
    public int thumbTop(int scroll) {
        if (max <= 0) return 0;
        return scroll * (track - thumb()) / max;
    }

    /** The scroll offset that puts the thumb's top {@code offset} pixels below the track's top; clamped to the ends. */
    public int scrollFor(double offset) {
        int room = track - thumb();
        if (room <= 0 || max <= 0) return 0;
        return Mth.clamp((int) Math.round(offset * max / room), 0, max);
    }
}
