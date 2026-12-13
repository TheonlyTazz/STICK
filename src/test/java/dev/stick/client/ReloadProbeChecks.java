package dev.stick.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReloadProbeChecks {
    public static void main(String[] args) {
        var probe=new ReloadProbe("demo:root","demo:theme");
        var root="demo:root.stick";
        var theme="demo:theme.css";
        var absent="demo:missing.stick";
        var original=Map.of(root,"<panel/>",theme,"panel {color:red}");
        var assets=new HashMap<>(original);
        var keys=probe.keys(List.of(root,theme));
        eq(Set.of(root,theme),keys,"core assets are always watched");
        eq(ReloadProbe.loaded(assets),ReloadProbe.capture(keys,assets::get),"packaged state and a read yield the same signature");
        assets.put(root,"<panel>{% include 'demo:missing' %}</panel>");
        ne(ReloadProbe.loaded(original),ReloadProbe.capture(keys,assets::get),"editing root changes revision");
        probe.failed(List.of(root,absent));
        keys=probe.keys(List.of(root,theme));
        if(!keys.contains(absent)) throw new AssertionError("A failed dependency must stay watched");
        var without=ReloadProbe.capture(keys,k->{
            if(!assets.containsKey(k))throw new IllegalArgumentException("missing");
            return assets.get(k);
        });
        if(without.get(absent).readable())throw new AssertionError("Missing state must retain the failure tag");
        assets.put(absent,"<text>Now exists</text>");
        ne(without,ReloadProbe.capture(keys,assets::get),"creating only the dependency changes revision");
        var optional = new HashMap<>(assets);
        optional.put(absent,null);
        var absentRevision=ReloadProbe.loaded(optional);
        eq(absentRevision,ReloadProbe.capture(keys,optional::get),"Optional absence matches the accepted baseline without repeated reloads");
        ne(absentRevision,ReloadProbe.capture(keys,assets::get),"Creating only an optional fragment changes revision once");
        optional.put(absent,"");
        ne(absentRevision,ReloadProbe.loaded(optional),"An empty existing fragment is distinct from an absent fragment");
        probe.accepted();
        eq(Set.of(root,theme),probe.keys(List.of(root,theme)),"old failed dependencies do not accumulate");
        probe.failed(java.util.stream.IntStream.range(0,200).mapToObj(i->"demo:d"+i+".stick").toList());
        if(probe.keys(List.of()).size()>ReloadProbe.CAP)throw new AssertionError("Unbounded dependency subscription");
        System.out.println("STICK reload probe checks passed (11 assertions)");
    }
    private static void eq(Object a,Object b,String message){if(!a.equals(b))throw new AssertionError(message);}
    private static void ne(Object a,Object b,String message){if(a.equals(b))throw new AssertionError(message);}
}
