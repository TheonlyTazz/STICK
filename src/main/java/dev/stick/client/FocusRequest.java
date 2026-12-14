package dev.stick.client;

/** One latest explicit request per visible screen; never retains an unresolved target into another frame. */
final class FocusRequest {
    private WidgetKey next;

    boolean set(String authoredKey) {
        if (authoredKey==null || authoredKey.isBlank() || authoredKey.length()>160) return false;
        next=WidgetKey.of(authoredKey,"");
        return true;
    }

    WidgetKey take() {
        var request=next;
        next=null;
        return request;
    }
}
