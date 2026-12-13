package dev.stick.style;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.*;
import static dev.stick.style.StyleSheet.Element;
/** Optional uncached selector pressure fixture; not a Minecraft FPS benchmark. */
public final class StyleAllocation {
    static volatile Object sink;
    public static void main(String[] args) {
        var css = new StringBuilder("button {color: white;} ");
        for (int i=0;i<180;i++) css.append(".c").append(i).append(" > column .row button {padding: 3px;} ");
        var style=StyleSheet.parse(css.toString());
        var path = new ArrayList<Element>();
        for(int i=0;i<12;i++) path.add(new Element(i%2==0?"panel":"column","",Set.of(i<4?"c"+i:"plain"),Set.of()));
        path.add(new Element("row","",Set.of("row"),Set.of()));
        path.add(new Element("button","",Set.of(),Set.of()));
        for(int i=0;i<8_000;i++) sink=style.cascade(path);
        var bean=(ThreadMXBean)ManagementFactory.getThreadMXBean();
        var alloc=new long[5]; var time=new long[5];
        for(int n=0;n<5;n++){
            long id=Thread.currentThread().threadId(), before=bean.getThreadAllocatedBytes(id), start=System.nanoTime();
            for(int i=0;i<8_000;i++) sink=style.cascade(path);
            time[n]=System.nanoTime()-start;
            alloc[n]=(bean.getThreadAllocatedBytes(id)-before)/8_000;
        }
        Arrays.sort(alloc); Arrays.sort(time);
        System.out.printf("median bytes/resolve=%d; 8000 resolves median %.2f ms; outcome=%s%n",alloc[2],time[2]/1e6,sink);
    }
}
