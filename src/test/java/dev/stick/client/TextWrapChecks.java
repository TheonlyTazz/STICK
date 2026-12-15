package dev.stick.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TextWrapChecks {
    private static int checks;
    public static void main(String[] args) {
        check(TextWrap.lineLimit("text",Map.of())==0);
        check(TextWrap.lineLimit("text",Map.of("wrap","false"))==0);
        check(TextWrap.lineLimit("text",Map.of("wrap","true"))==4);
        for(int i=1;i<=12;i++) check(TextWrap.lineLimit("text",Map.of("wrap","true","max-lines",""+i))==i);
        for(String bad:List.of("", "0", "13", "01", " 2", "+2", "2.0", "99", "123", "１"))
            rejects("text",Map.of("wrap","true","max-lines",bad));
        rejects("text",Map.of("max-lines","1"));
        rejects("text",Map.of("wrap","false","max-lines","1"));
        rejects("text",Map.of("wrap","yes"));
        rejects("button",Map.of("wrap","true"));
        var reserve=TextWrap.policy("text",Map.of("wrap","true","max-lines","3","reserve-lines","2"));
        check(reserve.limit()==3 && reserve.reserve()==2);
        check(TextWrap.policy("text",Map.of("wrap","true","reserve-lines","4")).reserve()==4);
        for(String bad:List.of("", "0", "01", " 2", "+2", "2.0", "3", "１"))
            rejects("text",Map.of("wrap","true","max-lines","2","reserve-lines",bad));
        rejects("text",Map.of("wrap","true","reserve-lines","5"));
        rejects("text",Map.of("reserve-lines","2"));
        rejects("text",Map.of("wrap","false","reserve-lines","2"));
        rejects("button",Map.of("wrap","true","reserve-lines","2"));
        check(TextWrap.contentHeight(Math.max(0,reserve.reserve()),11,9)==20);
        check(TextWrap.contentHeight(Math.max(1,reserve.reserve()),11,9)==20);
        check(TextWrap.contentHeight(Math.max(2,reserve.reserve()),11,9)==20);
        check(TextWrap.contentHeight(Math.max(3,reserve.reserve()),11,9)==31);
        check(TextWrap.visibleCount(0,20,11,9)==0);
        check(TextWrap.bounded("🍎日本語").equals("🍎日本語"));
        check(TextWrap.bounded("x".repeat(4095)+"🍎").length()==4095);
        check(TextWrap.bounded("x".repeat(4094)+"🍎z").endsWith("🍎"));
        check(TextWrap.bounded("x".repeat(10000)).length()==4096);
        var original=new ArrayList<>(List.of("日本語","🍎","third"));
        var clipped=TextWrap.capped(original,2);
        original.clear();
        check(clipped.equals(List.of("日本語","🍎")));
        check(TextWrap.capped(original,12).isEmpty());
        check(TextWrap.contentHeight(0,11,9)==9);
        check(TextWrap.contentHeight(3,11,9)==31);
        check(TextWrap.visibleCount(3,8,11,9)==0);
        check(TextWrap.visibleCount(3,19,11,9)==1);
        check(TextWrap.visibleCount(3,20,11,9)==2);
        check(TextWrap.visibleCount(3,31,11,9)==3);
        check(TextWrap.visibleCount(3,300,11,9)==3);
        check(!TextWrap.needsEllipsis(2,2,false));
        check(TextWrap.needsEllipsis(2,2,true));
        check(TextWrap.needsEllipsis(4,2,false));
        check(TextWrap.needsEllipsis(4,2,true));
        check(!TextWrap.needsEllipsis(3,0,true));
        check(!TextWrap.needsEllipsis(0,0,false));
        var widths=RowWidths.fit(105,5,new int[]{-1,-1},new int[]{0,0},new int[]{100,35});
        check(widths[0]==65 && widths[1]==35);
        check(caption("OK",2).equals(new TextWrap.FittedCaption("OK",false)));
        check(caption("Préférences",5).equals(new TextWrap.FittedCaption("Pré…",true)));
        check(caption("🍎日本語文",5).equals(new TextWrap.FittedCaption("🍎日…",true)));
        check(caption("long",2).equals(new TextWrap.FittedCaption("…",true)));
        check(caption("long",1).equals(new TextWrap.FittedCaption("",true)));
        check(caption("long",0).equals(new TextWrap.FittedCaption("",true)));
        check(caption("",-1).equals(new TextWrap.FittedCaption("",false)));
        System.out.println("Text wrap: "+checks+" checks passed");
    }
    private static TextWrap.FittedCaption caption(String text,int room) {
        // Deliberately non-uniform metrics: the marker and supplementary glyph take two pixels.
        java.util.function.ToIntFunction<String> width=value->value.codePoints()
            .map(cp->cp=='…' || cp>Character.MAX_VALUE?2:1).sum();
        return TextWrap.fitCaption(text,room,width,limit->{
            int end=0;
            while(end<text.length()) {
                int next=text.offsetByCodePoints(end,1);
                if(width.applyAsInt(text.substring(0,next))>limit) break;
                end=next;
            }
            return text.substring(0,end);
        });
    }
    private static void rejects(String tag,Map<String,String> attrs) {
        try {
            TextWrap.lineLimit(tag,attrs);
            throw new AssertionError("Accepted invalid wrap attributes: "+attrs);
        } catch(IllegalArgumentException expected) { checks++; }
    }
    private static void check(boolean value) {
        if(!value) throw new AssertionError("Text wrapping contract failed");
        checks++;
    }
}
