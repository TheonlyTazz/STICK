package dev.stick.client;

import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.InspectedView;
import dev.stick.template.TemplateEngine.SourceLocation;
import dev.stick.validation.RenderedKeys;
import java.util.Set;
import java.util.regex.Pattern;

/** Authored identifiers only: never print interpolated field values or Java callback arguments. */
final class WidgetDiagnostics {
    private static final Pattern IDENTIFIER=Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9_.:/-]{0,63}");
    private WidgetDiagnostics() {}

    static void require(Node node,String attr,Set<String> registered,String registry) {
        var name=node.attrs().get(attr);
        if(name!=null && registered.contains(name)) return;
        String invalid=name==null || name.isBlank()?"Missing '"+attr+"'"
            :IDENTIFIER.matcher(name).matches()?"Unknown "+attr+" '"+name+"'":"Invalid or unregistered '"+attr+"'";
        throw new InvalidBinding(invalid + ". Use a name registered in " + registry + ".");
    }

    private static final class InvalidBinding extends IllegalArgumentException {
        private InvalidBinding(String message) { super(message); }
    }

    /** Keep the editable call site first, but don't blame callers for component layout errors. */
    static IllegalArgumentException at(String entry,Node node,SourceLocation source,SourceLocation invocation,
                                       IllegalArgumentException cause) {
        boolean called=cause instanceof InvalidBinding && invocation!=null && !invocation.equals(source);
        String primary=called?invocation.toString():source==null?entry:source.toString();
        String detail=describe(node)+": "+cause.getMessage();
        if(called && source!=null) return new ComponentBindingError(primary,detail,source,cause);
        return new IllegalArgumentException(primary+" "+detail,cause);
    }

    private static String describe(Node node) {
        String tag=IDENTIFIER.matcher(node.tag()).matches()?node.tag():"widget";
        String key=node.attrs().get("key");
        return "<"+tag+">"+(key!=null && IDENTIFIER.matcher(key).matches()?" ["+key+"]":"");
    }

    static KeyError key(String entry,Node node,InspectedView traced,RenderedKeys.Issue issue) {
        var source=RenderedKeys.location(traced,node);
        var first=RenderedKeys.location(traced,issue.first());
        var definition=traced==null?null:traced.sourceOf(node);
        String repeated=first==null?"":first.equals(source)?"\nThis source rendered more than once.":
            "\nFirst rendered at: "+first;
        String defined=definition!=null && !definition.equals(source)?"\nWidget defined at: "+definition:"";
        return new KeyError((source==null?entry:source)+"\n"+issue.message()+repeated+defined);
    }

    static final class KeyError extends IllegalArgumentException {
        private KeyError(String banner) { super(banner); }
    }

    static MenuGeometryError menuGeometry(String entry,Node socket,Node related,InspectedView traced,
                                           MenuPlacements.InvalidSocket cause) {
        var source=traced==null?null:traced.sourceOf(socket);
        var other=traced==null || related==null?null:traced.sourceOf(related);
        String bound=socket.attrs().get("bind");
        String label=describe(socket);
        if(bound!=null && IDENTIFIER.matcher(bound).matches()) label+=" ("+bound+")";
        String relatedLine=related==null?"":"\nConflicts with: "+(other==null?"":other+" ")+describe(related);
        return new MenuGeometryError((source==null?entry:source)+" "+label+"\n"+cause.getMessage()+relatedLine,cause);
    }

    static final class MenuGeometryError extends IllegalArgumentException {
        private MenuGeometryError(String banner,MenuPlacements.InvalidSocket cause) {
            super(banner,cause);
        }
    }

    /** Separate authored locations from the detail so the in-game banner can wrap each legibly. */
    static final class ComponentBindingError extends IllegalArgumentException {
        private final String location,detail;
        private final SourceLocation definition;

        private ComponentBindingError(String location,String detail,SourceLocation definition,IllegalArgumentException cause) {
            super(location+" "+detail+" (defined at "+definition+")",cause);
            this.location=location;
            this.detail=detail;
            this.definition=definition;
        }

        String banner() {
            return "Used at: "+location+"\n"+detail+"\nDefined: "+definition;
        }
    }
}
