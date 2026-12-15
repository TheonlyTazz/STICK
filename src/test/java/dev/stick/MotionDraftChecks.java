package dev.stick;

import dev.stick.template.TemplateEngine;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class MotionDraftChecks {
    public static void main(String[] args) {
        var writes=new ArrayList<Boolean>();
        var draft=new MotionDraft(false,false);
        check(!draft.apply(writes::add) && writes.isEmpty());
        draft.choose(true);
        check(draft.snapshot().equals(Map.of("still",true,"forced",false,"changed",true)));
        check(writes.isEmpty() && draft.previewStill());
        verifyBundledPreview();
        check(new MotionDraft(false,false).snapshot().get("still").equals(false));
        check(draft.apply(writes::add) && writes.equals(List.of(true)));
        var restore=new MotionDraft(true,false);
        restore.choose(false);
        restore.choose(true);
        check(!restore.apply(writes::add));
        restore.choose(false);
        check(restore.apply(writes::add) && writes.equals(List.of(true,false)));
        var forced=new MotionDraft(false,true);
        forced.choose(false);
        check(forced.snapshot().equals(Map.of("still",true,"forced",true,"changed",false)));
        check(forced.previewStill() && !forced.apply(writes::add) && writes.size()==2);
        System.out.println("STICK motion settings: draft, discard, explicit save, and launch override checks passed.");
    }
    private static void verifyBundledPreview() {
        var loader=MotionDraftChecks.class.getClassLoader();
        var engine=new TemplateEngine(id -> {
            try(var in=loader.getResourceAsStream("assets/stick/stick/"+id.substring("stick:".length())+".stick")) {
                if(in==null) return null;
                return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            } catch(java.io.IOException failure) { throw new UncheckedIOException(failure); }
        });
        String template="stick:settings/motion-preview";
        var animated=engine.render(template,Map.of("still",false));
        var still=engine.render(template,Map.of("still",true));
        check(contains(animated,"text-key","stick.settings.preview.animated"));
        check(!contains(animated,"text-key","stick.settings.preview.still"));
        check(contains(still,"text-key","stick.settings.preview.still"));
        check(contains(still,"type","stick:motion-sample") && contains(animated,"type","stick:motion-sample"));
        check(contains(still,"action","back") && !contains(still,"action","apply"));
    }
    private static boolean contains(TemplateEngine.Node node,String key,String value) {
        return value.equals(node.attrs().get(key)) ||
            node.children().stream().anyMatch(child -> contains(child,key,value));
    }
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Invalid STICK motion setting behavior");
    }
}
