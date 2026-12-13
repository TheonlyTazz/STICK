package dev.stick.client;

/** An authored key is never in the same identity space as an automatic tree path. */
record WidgetKey(boolean authored, String value) {
    static WidgetKey of(String authoredKey, String treePath) {
        return authoredKey == null ? new WidgetKey(false, treePath) : new WidgetKey(true, authoredKey);
    }
}
