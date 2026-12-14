package dev.stickfixture;

import java.nio.file.Files;
import java.util.Comparator;
import java.util.Objects;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import dev.stick.template.TemplateEngine;
import dev.stick.template.TemplateEngine.Node;

public final class SignalSettingsChecks {
    public static void main(String[] args) throws Exception {
        var root=Files.createTempDirectory("stick-fixture-settings-");
        try {
            var p=root.resolve("independent/signal-settings.txt");
            var form=new SignalSettings(p);
            eq(false,Files.exists(p));
            eq("North Lantern",form.view().get("savedName"));
            verifyTemplates(form, "SAVED", "North Lantern", "24 blocks of reach", "true");
            form.apply();
            eq(false,Files.exists(p));
            form.editName("!");
            form.editRange("99");
            eq(false,form.view().get("canSave"));
            eq(true,((String)form.view().get("nameError")).contains("3 to 20"));
            eq(true,((String)form.view().get("rangeError")).contains("1 to 64"));
            eq("name",form.firstError());
            form.editName("Valid Label");
            eq("range",form.firstError());
            verifyTemplates(form, "CHECK INPUT", "North Lantern", "24 blocks of reach", "true");
            form.apply();
            eq(false,Files.exists(p));
            form.discard();
            eq("24",form.view().get("range"));
            eq("North Lantern",form.view().get("name"));
            eq(false,form.view().get("dirty"));
            form.editName("Silver Beacon");
            form.editRange("42");
            eq(true,form.view().get("canSave"));
            verifyTemplates(form, "DRAFT", "North Lantern", "24 blocks of reach", "false");
            eq("North Lantern",form.view().get("savedName"));
            form.apply();
            eq("Silver Beacon\n42\n",Files.readString(p));
            verifyTemplates(form, "SAVED", "Silver Beacon", "42 blocks of reach", "true");
            eq(false,form.view().get("dirty"));
            var reopened=new SignalSettings(p);
            eq("Silver Beacon",reopened.view().get("name"));
            eq("42",reopened.view().get("range"));
            reopened.editRange("0");
            reopened.apply();
            eq("Silver Beacon\n42\n",Files.readString(p));
            reopened.discard();
            eq("42",reopened.view().get("range"));
            Files.writeString(p,"bad input that must not be overwritten");
            var bad=new SignalSettings(p);
            bad.editName("Valid name");
            eq(false,bad.view().get("canSave"));
            bad.apply();
            eq("bad input that must not be overwritten",Files.readString(p));
            Files.writeString(p,"x".repeat(220));
            eq(false,new SignalSettings(p).view().get("canSave"));
            var broken = root.resolve("write-test/settings.txt");
            var failed = new SignalSettings(broken);
            Files.writeString(broken.getParent(),"not a folder");
            failed.editName("Unwritten draft");
            failed.apply();
            eq("Unwritten draft",failed.view().get("name"));
            eq("North Lantern",failed.view().get("savedName"));
            eq(true,((String)failed.view().get("status")).contains("Could not save"));
            System.out.println("STICK independent form checks passed (26 state assertions and four packaged controller states across glass and inventory themes)");
        } finally {
            try(var walk=Files.walk(root)) {
                for(var path:walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void verifyTemplates(SignalSettings form,String badge,String savedName,String reach,String disabled) {
        var engine=new TemplateEngine(id->{
            var resource="/assets/"+id.replace(":","/stick/")+".stick";
            try(var in=SignalSettingsChecks.class.getResourceAsStream(resource)) {
                return in==null?null:new String(in.readAllBytes(),StandardCharsets.UTF_8);
            } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        });
        var hero=engine.render("stickfixture:hero",Map.of("motion",true,"reduced",false));
        eq("studio-button primary",widget(hero,"launch").attrs().get("class"));
        eq("settings",widget(hero,"launch").attrs().get("action"));
        var screen=engine.render("stickfixture:glass",form.view(),FixtureTemplates.STUDIO);
        eq("studio-button primary",widget(screen,"save-settings").attrs().get("class"));
        eq("save",widget(screen,"save-settings").attrs().get("action"));
        eq(disabled,widget(screen,"save-settings").attrs().get("disabled"));
        eq(true,contains(screen,badge));
        eq(true,contains(screen,savedName));
        eq(true,contains(screen,reach));
        var inventory=engine.render("stickfixture:inventory",form.view(),FixtureTemplates.STUDIO);
        eq("save",widget(inventory,"save-settings").attrs().get("action"));
        eq(disabled,widget(inventory,"save-settings").attrs().get("disabled"));
        eq("inspector",widget(inventory,"inspect-draft").attrs().get("action"));
        eq(true,contains(inventory,savedName));
        eq(true,contains(inventory,"Saved · "+form.view().get("savedRange")+" blocks"));
        eq(true,contains(inventory,switch(badge) {case "CHECK INPUT" -> "Check input"; case "DRAFT" -> "Draft"; default -> "Saved";}));
        eq("confirm",widget(engine.render("stickfixture:inventory-inspector",form.view()),"inspect-discard").attrs().get("action"));
        eq("cancel",widget(engine.render("stickfixture:inventory-confirm",form.view()),"keep-draft").attrs().get("action"));
    }

    private static Node widget(Node node,String key) {
        if (key.equals(node.attrs().get("key"))) return node;
        for(var child:node.children()) {
            var found=widget(child,key);
            if(found!=null)return found;
        }
        return null;
    }

    private static boolean contains(Node node,String text) {
        return node.text().equals(text) || node.children().stream().anyMatch(child->contains(child,text));
    }

    private static void eq(Object expected,Object actual) {
        if(!Objects.equals(expected,actual)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
