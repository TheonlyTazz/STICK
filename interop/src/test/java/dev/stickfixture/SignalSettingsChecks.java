package dev.stickfixture;

import java.nio.file.Files;
import java.util.Comparator;
import java.util.Objects;

public final class SignalSettingsChecks {
    public static void main(String[] args) throws Exception {
        var root=Files.createTempDirectory("stick-fixture-settings-");
        try {
            var p=root.resolve("independent/signal-settings.txt");
            var form=new SignalSettings(p);
            eq(false,Files.exists(p));
            eq("North Lantern",form.view().get("savedName"));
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
            form.apply();
            eq(false,Files.exists(p));
            form.discard();
            eq("24",form.view().get("range"));
            eq("North Lantern",form.view().get("name"));
            eq(false,form.view().get("dirty"));
            form.editName("Silver Beacon");
            form.editRange("42");
            eq(true,form.view().get("canSave"));
            eq("North Lantern",form.view().get("savedName"));
            form.apply();
            eq("Silver Beacon\n42\n",Files.readString(p));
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
            System.out.println("STICK independent form checks passed (26 assertions)");
        } finally {
            try(var walk=Files.walk(root)) {
                for(var path:walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void eq(Object expected,Object actual) {
        if(!Objects.equals(expected,actual)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
