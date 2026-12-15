package dev.stick.client;

public final class FocusRequestChecks {
    public static void main(String[] args) {
        var q = new FocusRequest();
        check(q.take()==null);
        check(!q.set(null,null));
        check(!q.set("",null));
        check(!q.set(" ",null));
        check(!q.set("k".repeat(161),null));
        check(q.set("root/3",null));
        var result=(FocusRequest.Target) q.take();
        check(result.widget().authored() && result.widget().value().equals("root/3"));
        check(!result.widget().equals(WidgetKey.of(null,"root/3")) && result.region()==null);
        check(q.take()==null);
        check(q.set("one",null) && q.set("two",null));
        check(!q.set("",null));
        check(((FocusRequest.Target) q.take()).widget().value().equals("two"));
        check(q.take()==null);
        check(!q.set("field",""));
        check(!q.set("field","x".repeat(161)));
        check(q.set("field","group"));
        var scoped=(FocusRequest.Target) q.take();
        check(scoped.widget().value().equals("field") && scoped.region().authored() && scoped.region().value().equals("group"));
        var window=new ScrollViewport(15,50,45,65);
        check(FocusReveal.offsets(5,35,100,java.util.List.of(window))[0]==35);
        check(FocusReveal.offsets(5,51,100,java.util.List.of(window))==null);
        check(FocusReveal.offsets(14,12,100,java.util.List.of(window))[0]==44);
        var compact=new ScrollViewport(40,42,0,95);
        check(FocusReveal.offsets(65,22,120,java.util.List.of(compact))[0]==5);
        check(FocusReveal.offsets(54,22,120,java.util.List.of(compact))[0]==0);
        check(FocusReveal.offsets(65,43,120,java.util.List.of(compact))==null);
        q.firstInvalid();
        check(!q.set(" ",null) && q.take()==FocusRequest.FirstInvalid.FIELD);
        check(q.take()==null);
        check(q.set("name",null));
        q.firstInvalid();
        check(q.take()==FocusRequest.FirstInvalid.FIELD && q.take()==null);
        q.firstInvalid();
        check(q.set("label",null));
        check(q.take() instanceof FocusRequest.Target last && last.widget().value().equals("label"));
        check(!q.hasPending());
        check(q.set("row-7",null) && q.hasPending());
        q.take();
        check(!q.hasPending());
        q.firstInvalid();
        check(q.hasPending());
        q.take();
        var rows=new ScrollViewport(40,100,60,220);
        check(FocusReveal.offsets(110,20,180,java.util.List.of(rows))[0]==60);
        // Prepending rows moves the focused control down; just enough scroll exposes it.
        check(FocusReveal.offsets(185,20,180,java.util.List.of(rows))[0]==125);
        check(FocusReveal.offsets(185,20,180,java.util.List.of(new ScrollViewport(40,100,60,120)))==null);
        System.out.println("STICK focus request checks passed (36 assertions)");
    }
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Invalid focus request behavior");
    }
}
