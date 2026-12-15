package dev.stick.validation;

import dev.stick.template.TemplateEngine.InspectedView;
import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.SourceLocation;
import java.util.HashMap;
import java.util.Map;

/** Authored keys are unique in one rendered screen, including noninteractive layout widgets. */
public final class RenderedKeys {
    public record Issue(Node first) {
        public boolean duplicate() { return first!=null; }
        public String message() {
            return duplicate()
                ? "Duplicate widget key. Give each repeated widget a stable, unique key."
                : "Invalid widget key. Use 1–160 characters, or omit the key.";
        }
    }

    private final Map<String,Node> seen=new HashMap<>();

    /** Visit nodes in authored preorder, with a new tracker for each rendered view. */
    public Issue add(Node node) {
        var key=node.attrs().get("key");
        if(key==null) return null;
        if(key.isEmpty() || key.length()>160) return new Issue(null);
        var first=seen.putIfAbsent(key,node);
        return first==null ? null : new Issue(first);
    }

    /** First occurrence from this snapshot; duplicate validation is independent. */
    public Node firstFor(String key) { return seen.get(key); }

    /** For a component, repairing the invocation can be preferable to editing its definition. */
    public static SourceLocation location(InspectedView view,Node node) {
        if(view==null || node==null) return null;
        var invocation=view.invocationOf(node);
        return invocation==null ? view.sourceOf(node) : invocation;
    }
}
