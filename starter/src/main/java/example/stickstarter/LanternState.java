package example.stickstarter;

import java.util.Map;
import java.util.function.Consumer;

/** Plain Java state. The live screen and offline Gradle check share these exact registration names. */
final class LanternState {
    private String edited="";
    private String applied="Lantern";
    private final Map<String,Consumer<String>> inputs=Map.of("name",text->edited=text);
    private final Map<String,Consumer<String>> actions=Map.of("apply",arg->{
        if(!edited.isBlank()) applied=edited.trim();
    },"reset",arg->{edited="";applied="Lantern";});

    Map<String,?> snapshot() {
        return Map.of("draft",edited,"caption",applied,"canSave",!edited.isBlank());
    }
    Map<String,Consumer<String>> inputs() {return inputs;}
    Map<String,Consumer<String>> actions() {return actions;}
}
