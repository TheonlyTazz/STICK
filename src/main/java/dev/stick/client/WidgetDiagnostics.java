package dev.stick.client;

import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.SourceLocation;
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
        throw new IllegalArgumentException(invalid + ". Use a name registered in " + registry + ".");
    }

    static IllegalArgumentException at(String entry,Node node,SourceLocation source,IllegalArgumentException cause) {
        String tag=IDENTIFIER.matcher(node.tag()).matches()?node.tag():"widget";
        String key=node.attrs().get("key");
        String desc="<"+tag+">";
        if(key!=null && IDENTIFIER.matcher(key).matches()) desc+=" ["+key+"]";
        return new IllegalArgumentException((source==null?entry:source.toString())+" "+desc+": "+cause.getMessage(),cause);
    }
}
