package dev.stick.client;

import java.util.function.Predicate;

/** Try the workflow's next field and then the original invoker, never twice. */
final class ModalReturnFocus {
    private ModalReturnFocus() {}

    static boolean restore(WidgetKey preferred,WidgetKey original,Predicate<WidgetKey> tryFocus) {
        if(preferred!=null && tryFocus.test(preferred)) return true;
        return original!=null && !original.equals(preferred) && tryFocus.test(original);
    }
}
