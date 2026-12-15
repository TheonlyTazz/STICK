package dev.stick.client;

import java.util.Objects;

/** Window chrome geometry in logical GUI pixels; no Minecraft dependencies. */
final class WindowGeometry {
    private static final int MARGIN = 4;
    private WindowGeometry() {}

    record Bounds(int x, int y, int width, int height) {}

    static Bounds centered(int wantedWidth, int wantedHeight, int minWidth, int minHeight,
                           int screenWidth, int screenHeight) {
        Axis horizontal = new Axis(screenWidth, minWidth);
        Axis vertical = new Axis(screenHeight, minHeight);
        int width = horizontal.size(wantedWidth);
        int height = vertical.size(wantedHeight);
        return new Bounds(horizontal.center(width), vertical.center(height), width, height);
    }

    /** Reconcile an existing frame with the current viewport after a GUI resize or scale change. */
    static Bounds fit(Bounds original, int minWidth, int minHeight, int screenWidth, int screenHeight) {
        return move(original, 0, 0, minWidth, minHeight, screenWidth, screenHeight);
    }

    /** Deltas are relative to the frame at gesture start, not the last clamped pointer sample. */
    static Bounds move(Bounds original, int dx, int dy, int minWidth, int minHeight,
                       int screenWidth, int screenHeight) {
        Objects.requireNonNull(original);
        Axis horizontal = new Axis(screenWidth, minWidth);
        Axis vertical = new Axis(screenHeight, minHeight);
        int width = horizontal.size(original.width);
        int height = vertical.size(original.height);
        return new Bounds(horizontal.position(original.x + (long) dx, width),
                vertical.position(original.y + (long) dy, height), width, height);
    }

    /** Keep the reconciled top-left anchored while resizing from the bottom-right. */
    static Bounds resize(Bounds original, int dx, int dy, int minWidth, int minHeight,
                         int screenWidth, int screenHeight) {
        var anchor = fit(original, minWidth, minHeight, screenWidth, screenHeight);
        Axis horizontal = new Axis(screenWidth, minWidth);
        Axis vertical = new Axis(screenHeight, minHeight);
        return new Bounds(anchor.x, anchor.y,
                horizontal.extent(original.width + (long) dx, anchor.x),
                vertical.extent(original.height + (long) dy, anchor.y));
    }

    /** Restore only the dimensions the player may change, clamped to this viewport. */
    static Bounds restore(Bounds original, int wantedWidth, int wantedHeight, int minWidth, int minHeight,
                          int screenWidth, int screenHeight, boolean movable, boolean resizable) {
        var fitted = fit(original, minWidth, minHeight, screenWidth, screenHeight);
        if (!movable && !resizable) return fitted;
        int targetWidth = resizable ? wantedWidth : fitted.width;
        int targetHeight = resizable ? wantedHeight : fitted.height;
        if (movable) return centered(targetWidth, targetHeight, minWidth, minHeight, screenWidth, screenHeight);
        var horizontal = new Axis(screenWidth, minWidth);
        var vertical = new Axis(screenHeight, minHeight);
        return new Bounds(fitted.x, fitted.y, horizontal.extent(targetWidth, fitted.x), vertical.extent(targetHeight, fitted.y));
    }

    private record Axis(int start, int end, int minimum) {
        Axis(int viewport, int requestedMinimum) {
            this(margin(viewport, requestedMinimum),
                    Math.max(0, viewport) - margin(viewport, requestedMinimum),
                    minimum(viewport, requestedMinimum));
        }

        private static int minimum(int viewport, int requested) {
            return Math.max(0, Math.min(viewport, Math.max(1, requested)));
        }

        private static int margin(int viewport, int minimum) {
            return Math.min(MARGIN, (Math.max(0, viewport) - minimum(viewport, minimum)) / 2);
        }

        int center(int size) { return start + (end - start - size) / 2; }
        int size(int requested) { return extent(requested, start); }
        int extent(long requested, int position) { return clamp(requested, minimum, end - position); }
        int position(long requested, int size) { return clamp(requested, start, end - size); }
    }

    private static int clamp(long value, int lower, int upper) {
        return (int) Math.max(lower, Math.min(value, upper));
    }
}
