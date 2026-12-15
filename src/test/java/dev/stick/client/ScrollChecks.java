package dev.stick.client;

/** Standalone contracts for native scroll geometry. */
public final class ScrollChecks {
    public static void main(String[] args) {
        var middle=new ScrollViewport(40,100,60,220);
        eq(60,middle.reveal(58,25),"visible row never jumps");
        eq(85,middle.reveal(140,25),"offscreen lower row is revealed");
        eq(40,middle.reveal(20,25),"offscreen upper row is revealed");
        eq(0,middle.reveal(-900,25),"top clamps");
        eq(220,middle.reveal(900,25),"bottom clamps");
        eq(80,middle.reveal(60,200),"tall row aligns top");
        eq(220,middle.step(Integer.MAX_VALUE),"step does not overflow");
        eq(0,middle.step(Integer.MIN_VALUE),"negative step does not overflow");
        eq(220,new ScrollViewport(40,100,400,220).offset(),"shorter content clamps retained scroll");
        eq(0,new ScrollViewport(40,0,50,0).reveal(80,40),"empty viewport stays at origin");
        wheel();
        focusReveal();
        identities();
        rows();
        referenceRows();
        referenceFocus();
        System.out.println("STICK scroll and widget identity checks passed (47 targeted assertions; 512 row and 1,024 nested focus reference cases)");
    }
    private static void wheel() {
        var wheel=new WheelScroll();
        eq(25,wheel.pixels("inner",-1),"standard wheel notch");
        eq(-50,wheel.pixels("inner",2),"multi-notch input keeps magnitude");
        eq(250,wheel.pixels("inner",-Double.MAX_VALUE),"bounded pathological delta");
        eq(0,wheel.pixels("inner",Double.NaN),"invalid delta ignored");
        eq(0,wheel.pixels("inner",0),"zero delta ignored");
        wheel.reset();
        eq(0,wheel.pixels("inner",-.02),"subpixel gesture retained");
        eq(1,wheel.pixels("inner",-.02),"subpixel gesture accumulates");
        eq(0,wheel.pixels("inner",-.02),"another subpixel gesture");
        eq(0,wheel.pixels("outer",-.02),"subpixel does not leak to a different viewport");
        eq(0,wheel.pixels("outer",.02),"direction reversal discards old fraction");
        eq(-1,wheel.pixels("outer",.02),"new direction accumulates its own movement");
        int rendered=10;
        int first=ScrollViewport.stepFrom(rendered,25,100);
        int second=ScrollViewport.stepFrom(first,25,100);
        eq(60,second,"two callbacks advance even without layout between them");
        int clamped=ScrollViewport.stepFrom(second,50,80);
        eq(80,clamped,"inner consumes only distance to edge");
        eq(40,ScrollViewport.stepFrom(10,50-(clamped-second),99),"unused distance moves outer viewport");
    }

    private static void focusReveal() {
        var outer = new ScrollViewport(8,100,10,160);
        var inner = new ScrollViewport(80,60,30,130);
        row(new int[]{30,10}, FocusReveal.offsets(84,20,116,java.util.List.of(inner,outer)));
        row(new int[]{100,42}, FocusReveal.offsets(190,20,116,java.util.List.of(inner,outer)));
        row(new int[]{0,10}, FocusReveal.offsets(40,20,116,java.util.List.of(
                new ScrollViewport(55,60,15,80),outer)));
        row(new int[]{22}, FocusReveal.offsets(112,8,116,java.util.List.of(outer)));
        row(new int[]{69,0},FocusReveal.offsets(127,20,116,java.util.List.of(
                inner,new ScrollViewport(8,100,0,0))));
        check(FocusReveal.offsets(100,61,116,java.util.List.of(inner,outer))==null, "oversize inner child skipped");
        check(FocusReveal.offsets(190,20,116,java.util.List.of(
                new ScrollViewport(80,60,30,50),outer))==null,"outer cannot fix a clipped inner entry");
        check(FocusReveal.offsets(125,10,116,java.util.List.of())==null,"cannot focus past physical screen");
        check(FocusReveal.offsets(Integer.MAX_VALUE,10,116,java.util.List.of(outer))==null,"coordinates do not wrap");
    }

    private static void referenceFocus() {
        var random=new java.util.Random(402612L);
        for(int i=0;i<1024;i++) {
            int screen=1+random.nextInt(20), top=random.nextInt(36)-12, height=1+random.nextInt(12);
            var windows=new java.util.ArrayList<ScrollViewport>();
            for(int j=random.nextInt(4);j>0;j--)
                windows.add(new ScrollViewport(random.nextInt(24)-8,random.nextInt(21),
                        random.nextInt(6),random.nextInt(7)));
            var offsets=FocusReveal.offsets(top,height,screen,windows);
            check((offsets!=null)==reachable(top,height,screen,windows,0),"nested focus matches exhaustive offsets");
            if(offsets==null) continue;
            int y=top;
            for(int j=0;j<offsets.length;j++) {
                var w=windows.get(j);
                check(offsets[j]>=0 && offsets[j]<=w.maxOffset(),"offset within bounds");
                y+=w.offset()-offsets[j];
                check(y>=w.top() && y+height<=w.top()+w.height(),"control fits viewport");
            }
            check(y>=0 && y+height<=screen,"control fits physical screen");
        }
    }

    private static boolean reachable(int y,int height,int screen,java.util.List<ScrollViewport> windows,int i) {
        if(i==windows.size())return y>=0 && y+height<=screen;
        var w=windows.get(i);
        for(int offset=0;offset<=w.maxOffset();offset++) {
            int next=y+w.offset()-offset;
            if(next>=w.top() && next+height<=w.top()+w.height() && reachable(next,height,screen,windows,i+1))
                return true;
        }
        return false;
    }

    private static void rows() {
        var flex = new int[]{-1,-1,-1};
        var zeros = new int[]{0,0,0};
        var roomy = new int[]{100,100,100};
        row(new int[]{3,3,4}, RowWidths.fit(10,0,flex,zeros,roomy));
        row(new int[]{10,42,44}, RowWidths.fit(100,2,flex,new int[]{0,0,2},new int[]{10,100,100}));
        row(new int[]{30,10,20}, RowWidths.fit(100,0,new int[]{90,4,-1},new int[]{0,10,0},new int[]{30,100,20}));
        row(new int[]{15,5,0}, RowWidths.fit(10,0,flex,new int[]{15,5,0},roomy));
        row(new int[]{0,8,2}, RowWidths.fit(10,0,flex,new int[]{0,0,0},new int[]{0,8,2}));
        row(new int[]{1,1,3}, RowWidths.fit(5,0,flex,zeros,new int[]{1,1,100}));
        row(new int[]{2,2,2}, RowWidths.fit(100,2,flex,zeros,new int[]{2,2,2}));
        row(new int[]{3,4,0}, RowWidths.fit(4,4,flex,new int[]{3,4,0},new int[]{1,2,0}));
        row(new int[]{}, RowWidths.fit(0,4,new int[]{},new int[]{},new int[]{}));
    }

    private static void referenceRows() {
        var random = new java.util.Random(2612L);
        for (int c = 0; c < 512; c++) {
            int n = 1 + random.nextInt(7), available = random.nextInt(80), gap = random.nextInt(5);
            int[] preferred = new int[n], minimum = new int[n], maximum = new int[n];
            int[] expected = new int[n], extra = new int[n];
            int remaining = Math.max(0, available - (n - 1) * gap);
            for (int i = 0; i < n; i++) {
                preferred[i] = random.nextBoolean() ? -1 : random.nextInt(26);
                minimum[i] = random.nextInt(11);
                maximum[i] = random.nextInt(36);
                expected[i] = preferred[i] < 0 ? minimum[i] :
                    Math.clamp(preferred[i], minimum[i], Math.max(minimum[i], maximum[i]));
                remaining -= expected[i];
            }
            // Slow specification: level uncapped flexible cells one pixel at a time.
            while (remaining-- > 0) {
                int next = -1;
                for (int i = 0; i < n; i++)
                    if (preferred[i] < 0 && expected[i] < maximum[i] && (next < 0 || extra[i] <= extra[next]))
                        next = i;
                if (next < 0) break;
                expected[next]++;
                extra[next]++;
            }
            row(expected, RowWidths.fit(available,gap,preferred,minimum,maximum));
        }
    }

    private static void row(int[] expected,int[] actual) {
        if (!java.util.Arrays.equals(expected,actual))
            throw new AssertionError(java.util.Arrays.toString(expected)+" != "+java.util.Arrays.toString(actual));
    }

    private static void identities() {
        var explicit = WidgetKey.of("root/4", "root/1");
        var implicit = WidgetKey.of(null, "root/4");
        check(!explicit.equals(implicit), "Authored key cannot shadow an automatic path");
        check(explicit.equals(WidgetKey.of("root/4", "root/2")), "Authored identity moves with the widget");
        check(!implicit.equals(WidgetKey.of(null, "root/2")), "Automatic identity follows the path");
        var widgets = new java.util.HashMap<WidgetKey,String>();
        widgets.put(explicit, "grid");
        widgets.put(implicit, "reset");
        check("grid".equals(widgets.get(explicit)), "Grid retains its own widget and hit target");
        check("reset".equals(widgets.get(implicit)), "Reset retains separate state");
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static void eq(int expected,int actual,String name) {
        if(expected!=actual)throw new AssertionError(name+": expected "+expected+", got "+actual);
    }
}
