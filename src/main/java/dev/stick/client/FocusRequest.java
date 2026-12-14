package dev.stick.client;

/** One latest explicit request per visible screen; never retains an unresolved target into another frame. */
final class FocusRequest {
    record Target(WidgetKey widget, WidgetKey region) {}
    private Target next;

    boolean set(String authoredKey, String regionKey) {
        if (!key(authoredKey) || regionKey!=null && !key(regionKey)) return false;
        next=new Target(WidgetKey.of(authoredKey,""),regionKey==null ? null : WidgetKey.of(regionKey,""));
        return true;
    }

    private static boolean key(String key) { return key!=null && !key.isBlank() && key.length()<=160; }

    Target take() {
        var request=next;
        next=null;
        return request;
    }
}
