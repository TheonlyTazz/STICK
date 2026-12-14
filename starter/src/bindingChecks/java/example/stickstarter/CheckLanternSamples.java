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
        System.out.println("STICK live-preview sample checks passed");
    }

    private static void equal(Object actual,Object expected) {
        if(!Objects.equals(actual,expected)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
