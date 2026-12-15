package example.stickstarter;

import java.util.Objects;

public final class CheckLanternSamples {
    public static void main(String[] args) {
        var ordinary=new LanternState(false);
        equal(ordinary.actions().keySet(),java.util.Set.of("apply","reset","open-picker"));
        equal(ordinary.snapshot().get("preview"),false);
        var preview=new LanternState(true);
        equal(preview.snapshot().get("preview"),true);
        for(var preset:LanternState.Sample.values()) {
            preview.inputs().get("name").accept("My unsaved draft");
            preview.actions().get("apply").accept("");
            equal(preview.snapshot().get("caption"),"My unsaved draft");
            preview.actions().get("sample-"+preset.id).accept("");
            equal(preview.snapshot().get("sample"),preset.id);
            equal(preview.snapshot().get("draft"),preset.draft);
            equal(preview.snapshot().get("caption"),"Lantern");
            equal(preview.snapshot().get("lightId"),PickerState.DEFAULT_LIGHT);
            equal(preview.snapshot().get("canSave"),preset==LanternState.Sample.EDITED);
            equal(preview.snapshot().get("error"),preset==LanternState.Sample.INVALID?"Use at least 3 characters.":"");
            preview.actions().get("apply").accept("");
            equal(preview.snapshot().get("caption"),preset==LanternState.Sample.EDITED?preset.draft:"Lantern");
        }
        equal(ordinary.snapshot().get("draft"),"");
        ordinary.inputs().get("name").accept("  New lantern  ");
        ordinary.actions().get("apply").accept("");
        equal(ordinary.snapshot().get("caption"),"New lantern");
        ordinary.inputs().get("name").accept(" 🔥🔥 ");
        ordinary.actions().get("apply").accept("");
        equal(ordinary.snapshot().get("canSave"),false);
        equal(ordinary.snapshot().get("caption"),"New lantern");
        ordinary.useLight("minecraft:glowstone");
        ordinary.actions().get("reset").accept("");
        equal(ordinary.lightId(),PickerState.DEFAULT_LIGHT);
        equal(ordinary.snapshot().get("caption"),"Lantern");
        equal(ordinary.snapshot().get("draft"),"");
        var focusCalls=new java.util.concurrent.atomic.AtomicInteger();
        var invalid=new LanternState(false,ignored->{},focusCalls::incrementAndGet);
        var apply=invalid.actions().get("apply");
        equal(invalid.snapshot().get("error"),"");
        apply.accept("");
        equal(focusCalls.get(),1);
        equal(invalid.snapshot().get("error"),"Enter a display name.");
        equal(invalid.snapshot().get("caption"),"Lantern");
        invalid.inputs().get("name").accept("x");
        equal(invalid.snapshot().get("error"),"Use at least 3 characters.");
        equal(focusCalls.get(),1); // Editing alone never moves focus.
        apply.accept("");
        equal(focusCalls.get(),2);
        invalid.inputs().get("name").accept("Moon lantern");
        apply.accept("");
        equal(focusCalls.get(),2);
        equal(invalid.snapshot().get("caption"),"Moon lantern");
        equal(invalid.snapshot().get("error"),"");
        invalid.actions().get("reset").accept("");
        equal(invalid.snapshot().get("error"),"");
        var engine=new dev.stick.template.TemplateEngine(CheckLanternBindings::template);
        apply.accept("");
        var view=engine.render("stickstarter:main",invalid.snapshot());
        equal(find(view,"name").attrs().get("field-error"),"Enter a display name.");
        equal(find(view,"save").attrs().get("disabled"),"false");
        System.out.println("STICK live-preview sample and explicit invalid submission checks passed");
    }

    private static dev.stick.template.TemplateEngine.Node find(
            dev.stick.template.TemplateEngine.Node node,String key) {
        if(key.equals(node.attrs().get("key"))) return node;
        for(var child:node.children()) {
            var match=find(child,key);
            if(match!=null) return match;
        }
        return null;
    }

    private static void equal(Object actual,Object expected) {
        if(!Objects.equals(actual,expected)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
