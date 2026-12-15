package dev.stick.client;

/** Scroll math in logical GUI pixels, independent of Minecraft's input and render threads. */
record ScrollViewport(int top, int height, int offset, int maxOffset) {
    ScrollViewport {
        height = Math.max(0, height);
        maxOffset = Math.max(0, maxOffset);
        offset = clamp(offset, maxOffset);
    }

    int step(int delta) { return stepFrom(offset,delta,maxOffset); }

    static int stepFrom(int pendingOffset,int delta,int maxOffset) {
        return clamp((long)pendingOffset+delta,maxOffset);
    }

    /**
     * Return the nearest offset that exposes an entry with coordinates from the current layout.
     * If the entry is taller than the viewport, align its top rather than oscillating.
     */
    int reveal(int entryTop, int entryHeight) {
        long bottom = (long) entryTop + Math.max(0, entryHeight);
        long viewportBottom = (long) top + height;
        if (height == 0) return offset;
        if (entryHeight > height || entryTop < top) return clamp((long) offset + entryTop - top, maxOffset);
        if (bottom > viewportBottom) return clamp(offset + bottom - viewportBottom, maxOffset);
        return offset;
    }

    private static int clamp(long value, int max) {
        return (int) Math.max(0, Math.min(value, max));
    }
}
