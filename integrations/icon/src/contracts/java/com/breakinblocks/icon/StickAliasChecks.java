package com.breakinblocks.icon;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class StickAliasChecks {
    private static int checked;
    public static void main(String[] args) {
        var active = Map.of("d", "minecraft:diamond", "lost", "missing:item");
        var rules = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,23}").asMatchPredicate();
        var draft = new StickAliasDraft<>(active, rules, 2);
        require(!draft.dirty() && !draft.pending(), "OPEN creates clean draft");
        draft.name = " :@d: ";
        draft.target = "minecraft:dirt";
        require(!draft.stage(x -> true), "pasted duplicate must not overwrite live alias");
        draft.edit("lost");
        require(!draft.stage(x -> !x.startsWith("missing")), "missing target cannot be staged as new");
        require(draft.entries.get("lost").equals("missing:item"), "uninstalled target preserved");
        draft.name = "@ore";
        draft.target = "minecraft:iron_ore";
        require(draft.stage(x -> true), "rename allowed at table capacity");
        require(draft.entries.equals(Map.of("d", "minecraft:diamond", "ore", "minecraft:iron_ore")),
                "rename updates one staged entry");
        require(active.containsKey("lost") && !active.containsKey("ore"), "controller cannot mutate live aliases");
        draft.name = "@extra";
        draft.target = "minecraft:coal";
        require(!draft.stage(x -> true), "new alias rejected at capacity");
        draft.remove("ore");
        draft.name = "@Extra";
        require(!draft.stage(x -> true), "uppercase rejected, not silently rewritten");
        draft.name = ":@extra:";
        require(draft.stage(x -> true) && !draft.pending(), "stage accepts full literal shortcode and clears controls");
        draft.edit("extra");
        draft.remove("extra");
        require(!draft.pending(), "removal resets a matching edit");
        require(StickAliasDraft.page(List.of(), 10, 4).isEmpty(), "empty list");
        require(StickAliasDraft.page(List.of(1,2,3,4,5), 99, 4).equals(List.of(5)), "page after shrinking results");
        require(StickAliasDraft.page(List.of(1,2,3,4,5), -1, 4).equals(List.of(1,2,3,4)), "page before start");
        require(StickAliasDraft.page(List.of(1,2,3,4,5), 0, 4).size() == 4, "only viewport results presented");
        require(StickAliasDraft.normalize("  DiAmOnD  ").equals("diamond"), "locale-neutral search normalization");
        System.out.println("ICON STICK alias editor: " + checked + " checks passed");
    }
    private static void require(boolean valid, String label) {
        ++checked;
        if (!valid) throw new AssertionError(label);
    }
}
