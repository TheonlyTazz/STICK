package example.stickstarter;

import java.util.Map;
import java.util.function.Consumer;

/** Demo controller state. A screen owns its draft; the client owns the session value. */
final class ExplorerSettings {
    record Values(int radius, int opacity, boolean markers, boolean distance) {}
    static final Values DEFAULTS=new Values(32,80,true,true);
    private final Values initial;
    private Values draft;
    private final Map<String,Consumer<String>> inputs;
    private final Map<String,Consumer<String>> actions;

    ExplorerSettings(Values saved,Consumer<Values> apply,Runnable cancel,Consumer<Values> preview) {
        initial=saved;
        draft=saved;
        inputs=Map.of(
            "radius",raw->update(raw,8,64,n->draft=new Values(n,draft.opacity(),draft.markers(),draft.distance())),
            "opacity",raw->update(raw,20,100,n->draft=new Values(draft.radius(),n,draft.markers(),draft.distance())));
        actions=Map.of(
            "toggle-markers",ignored->draft=new Values(draft.radius(),draft.opacity(),!draft.markers(),draft.distance()),
            "toggle-distance",ignored->{if(draft.markers()) draft=new Values(draft.radius(),draft.opacity(),true,!draft.distance());},
            "defaults",ignored->draft=DEFAULTS,
            "preview",ignored->preview.accept(draft),
            "apply",ignored->{if(!draft.equals(initial)) apply.accept(draft);},
            "cancel",ignored->cancel.run());
    }

    private static void update(String raw,int min,int max,java.util.function.IntConsumer accept) {
        try {
            int value=Integer.parseInt(raw);
            if(value>=min && value<=max) accept.accept(value);
        } catch(NumberFormatException ignored) { /* Keep the last valid draft. */ }
    }

    Map<String,?> snapshot() {
        return Map.of("radius",draft.radius(),"opacity",draft.opacity(),"markers",draft.markers(),
            "distance",draft.distance(),"dirty",!draft.equals(initial),"atDefaults",draft.equals(DEFAULTS));
    }

    static Map<String,?> preview(Values values) {
        return Map.of("radius",values.radius(),"opacity",values.opacity(),"markers",values.markers(),
            "distance",values.markers() && values.distance());
    }

    Map<String,Consumer<String>> inputs() { return inputs; }
    Map<String,Consumer<String>> actions() { return actions; }
}
