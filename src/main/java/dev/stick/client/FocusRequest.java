package dev.stick.client;

/** One latest explicit request per visible screen; never retains an unresolved target into another frame. */
final class FocusRequest {
    sealed interface Request permits Target, FirstInvalid {}
    record Target(WidgetKey widget, WidgetKey region) implements Request {}
    enum FirstInvalid implements Request { FIELD }
    private Request next;

    boolean set(String authoredKey, String regionKey) {
        if (!key(authoredKey) || regionKey!=null && !key(regionKey)) return false;
        next=new Target(WidgetKey.of(authoredKey,""),regionKey==null ? null : WidgetKey.of(regionKey,""));
        return true;
    }

    private static boolean key(String key) { return key!=null && !key.isBlank() && key.length()<=160; }

    void firstInvalid() { next=FirstInvalid.FIELD; }

    Request take() {
        var request=next;
        next=null;
        return request;
    }
}
