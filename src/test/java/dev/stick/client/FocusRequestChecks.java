package dev.stick.client;

public final class FocusRequestChecks {
    public static void main(String[] args) {
        var q = new FocusRequest();
        check(q.take()==null);
        check(!q.set(null));
        check(!q.set(""));
        check(!q.set(" "));
        check(!q.set("k".repeat(161)));
        check(q.set("root/3"));
        var result=q.take();
        check(result.authored() && result.value().equals("root/3"));
        check(!result.equals(WidgetKey.of(null,"root/3")));
        check(q.take()==null);
        check(q.set("one") && q.set("two"));
        check(!q.set(""));
        check(q.take().value().equals("two"));
        check(q.take()==null);
        System.out.println("STICK focus request checks passed (13 assertions)");
    }
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Invalid focus request behavior");
    }
}
