package dev.stick.client;

import java.util.List;
import java.util.function.Predicate;

/** Use the last authored order. Newly inserted actions are not safe continuation targets. */
final class ListFocusFallback {
    private ListFocusFallback() {}

    static boolean restore(List<WidgetKey> order,WidgetKey previous,Predicate<WidgetKey> tryFocus) {
        int base=order.indexOf(previous);
        if(base<0) return false;
        for(int i=base+1;i<order.size();i++) if(tryFocus.test(order.get(i))) return true;
        for(int i=base-1;i>=0;i--) if(tryFocus.test(order.get(i))) return true;
        return false;
    }
}
