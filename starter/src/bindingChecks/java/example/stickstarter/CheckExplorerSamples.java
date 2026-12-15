package example.stickstarter;

import dev.stick.template.TemplateEngine;
import dev.stick.tool.BindingLint;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class CheckExplorerSamples {
    public static void main(String[] args) {
        var applied=new ArrayList<ExplorerSettings.Values>();
        var previews=new ArrayList<ExplorerSettings.Values>();
        var cancelled=new ArrayList<Boolean>();
        var settings=new ExplorerSettings(ExplorerSettings.DEFAULTS,applied::add,()->cancelled.add(true),previews::add);
        var samples=new ArrayList<BindingLint.Sample>();
        samples.add(new BindingLint.Sample("saved",settings.snapshot()));
        settings.actions().get("apply").accept("");
        require(applied.isEmpty());
        settings.inputs().get("radius").accept("49");
        settings.inputs().get("opacity").accept("1");
        settings.actions().get("toggle-markers").accept("");
        settings.actions().get("toggle-distance").accept("");
        samples.add(new BindingLint.Sample("changed",settings.snapshot()));
        require(settings.snapshot().get("opacity").equals(80) && settings.snapshot().get("distance").equals(true));
        settings.actions().get("preview").accept("");
        require(applied.isEmpty());
        require(previews.getFirst().equals(new ExplorerSettings.Values(49,80,false,true)));
        require(ExplorerSettings.preview(previews.getFirst()).get("distance").equals(false));
        settings.actions().get("cancel").accept("");
        require(cancelled.size()==1 && applied.isEmpty());
        settings.actions().get("apply").accept("");
        require(applied.equals(previews));
        settings.actions().get("defaults").accept("");
        require(settings.snapshot().get("dirty").equals(false));
        require(previews.getFirst().radius()==49);
        var reopened=new ExplorerSettings(applied.getFirst(),ignored->{},()->{},ignored->{});
        require(reopened.snapshot().get("radius").equals(49) && reopened.snapshot().get("dirty").equals(false));
        var engine=new TemplateEngine(CheckLanternBindings::template);
        var bindings=new BindingLint.Bindings(settings.actions().keySet(),settings.inputs().keySet(),Set.of(),Set.of());
        require(BindingLint.check(engine,"stickstarter:settings/main",bindings,samples).ok());
        require(BindingLint.check(engine,"stickstarter:settings/preview",
            new BindingLint.Bindings(Set.of("back"),Set.of(),Set.of(),Set.of()),
            List.of(new BindingLint.Sample("markers-off",ExplorerSettings.preview(previews.getFirst())),
                new BindingLint.Sample("markers-on",ExplorerSettings.preview(ExplorerSettings.DEFAULTS)))).ok());
        System.out.println("STICK explorer settings: bounded input, read-only preview, draft and save checks passed.");
    }
    private static void require(boolean valid) {
        if(!valid) throw new AssertionError("Explorer settings contract failed");
    }
}
