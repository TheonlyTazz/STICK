package example.stickstarter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Plain Java state. The live screen and offline Gradle check share these registration names. */
final class LanternState {
    enum Sample {
        EMPTY("empty",""),
        EDITED("edited","Violet lantern"),
        INVALID("invalid","x");

        final String id;
        final String draft;
        Sample(String id,String draft) {this.id=id;this.draft=draft;}
    }

    private final boolean preview;
    private String edited="";
    private boolean attempted;
    private String applied="Lantern";
    private String lightId=PickerState.DEFAULT_LIGHT;
    private Sample sample=Sample.EMPTY;
    private final Map<String,Consumer<String>> inputs=Map.of("name",text->edited=text);
    private final Map<String,Consumer<String>> actions;

    LanternState(boolean preview) { this(preview, ignored->{}); }

    LanternState(boolean preview,Consumer<LanternState> openPicker) {
        this(preview,openPicker,()->{});
    }

    LanternState(boolean preview,Consumer<LanternState> openPicker,Runnable reviewErrors) {
        this.preview=preview;
        var bound=new LinkedHashMap<String,Consumer<String>>();
        bound.put("apply",arg->{
            if(canSave()) {
                applied=edited.strip();
                attempted=false;
            } else {
                attempted=true;
                reviewErrors.run();
            }
        });
        bound.put("reset",arg->loadSample(Sample.EMPTY));
        bound.put("open-picker",arg->openPicker.accept(this));
        if(preview) {
            for(var preset:Sample.values()) bound.put("sample-"+preset.id,arg->loadSample(preset));
        }
        actions=Map.copyOf(bound);
    }

    private boolean canSave() {
        var trimmed=edited.strip();
        return trimmed.codePointCount(0,trimmed.length())>=3;
    }

    void loadSample(Sample next) {
        sample=next;
        attempted=false;
        edited=next.draft;
        applied="Lantern";
        lightId=PickerState.DEFAULT_LIGHT;
    }

    String lightId() { return lightId; }

    void useLight(String id) {
        if(PickerState.supports(id)) lightId=id;
    }

    Map<String,?> snapshot() {
        boolean valid=canSave();
        String error=valid ? "" : edited.isBlank()
            ? (attempted ? "Enter a display name." : "") : "Use at least 3 characters.";
        return Map.of("draft",edited,"caption",applied,"lightId",lightId,"canSave",valid,"preview",preview,
            "sample",sample.id,"error",error);
    }
    Map<String,Consumer<String>> inputs() {return inputs;}
    Map<String,Consumer<String>> actions() {return actions;}
}
