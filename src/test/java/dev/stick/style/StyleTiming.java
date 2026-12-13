package dev.stick.style;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import static dev.stick.style.StyleSheet.Element;

/** Optional local comparison for repeat selector lookups, not an in-game FPS benchmark. */
public final class StyleTiming {
    private static volatile long sink;
    private static long time(StyleSheet sheet,List<List<Element>> paths,boolean cached,int repeats) {
        long value=0, start=System.nanoTime();
        for(int i=0;i<repeats;i++){
            var path=paths.get(i%paths.size());
            var result=cached?sheet.resolve(path):sheet.cascade(path);
            value+=result.size()+result.get("color").length();
        }
        sink=value;
        return System.nanoTime()-start;
    }
    public static void main(String[] args) {
        var css=new StringBuilder("panel .row {color:red;} .row:hover {color:gold;}");
        for(int i=0;i<100;i++) css.append(".row#row-").append(i).append(" {padding: 3px; border-width:1px;}\n");
        var sheet=StyleSheet.parse(css.toString());
        var root=new Element("panel","book",Set.of(),Set.of());
        var panel=new Element("column","",Set.of("rows"),Set.of());
        List<List<Element>> paths=new ArrayList<>();
        for(int i=0;i<48;i++)
            paths.add(List.of(root,panel,new Element("button","row-"+i,Set.of("row"),i%2==0?Set.of("hover"):Set.of())));
        for(var path:paths) if(!sheet.resolve(path).equals(sheet.cascade(path)))throw new AssertionError("Cascade mismatch");
        for(int i=0;i<4;i++){time(sheet,paths,false,20_000);time(sheet,paths,true,20_000);}
        long[] baseline=new long[5],cached=new long[5];
        for(int i=0;i<5;i++){
            if(i%2==0){baseline[i]=time(sheet,paths,false,100_000);cached[i]=time(sheet,paths,true,100_000);}
            else {cached[i]=time(sheet,paths,true,100_000);baseline[i]=time(sheet,paths,false,100_000);}
        }
        Arrays.sort(baseline);Arrays.sort(cached);
        System.out.printf("102 rules, 48 repeating paths, 100000 resolves per round: median uncached %.2f ms; cached %.2f ms%n",
            baseline[2]/1e6,cached[2]/1e6);
    }
}
