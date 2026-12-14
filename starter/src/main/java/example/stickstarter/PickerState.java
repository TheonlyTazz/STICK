package example.stickstarter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Small client-local picker. A real catalogue can supply a bounded page in place of ITEMS. */
final class PickerState {
    private record Choice(String id,String label) {
        Map<String,String> snapshot() { return Map.of("id",id,"label",label); }
        boolean matches(String term) {
            return label.toLowerCase(Locale.ROOT).contains(term) || id.contains(term);
        }
    }

    static final String DEFAULT_LIGHT="minecraft:lantern";
    private static final List<Choice> ITEMS=List.of(
        new Choice(DEFAULT_LIGHT,"Lantern"),
        new Choice("minecraft:soul_lantern","Soul lantern"),
        new Choice("minecraft:glowstone","Glowstone"),
        new Choice("minecraft:sea_lantern","Sea lantern")
    );

    private String query="";
    private List<Choice> matches=ITEMS;
    private Choice selected;
    private final boolean modal;
    private final Map<String,Consumer<String>> inputs=Map.of("query",this::search);
    private final Map<String,Consumer<String>> actions;

    PickerState() { this(DEFAULT_LIGHT,null,null); }

    PickerState(String initial,Consumer<String> apply,Runnable cancel) {
        selected=ITEMS.stream().filter(item->item.id().equals(initial)).findFirst().orElse(ITEMS.getFirst());
        modal=apply!=null && cancel!=null;
        var bound=new LinkedHashMap<String,Consumer<String>>();
        bound.put("choose",this::choose);
        bound.put("clear-query",ignored->search(""));
        if(modal) {
            bound.put("use-light",ignored->apply.accept(selected.id()));
            bound.put("cancel-picker",ignored->cancel.run());
        }
        actions=Map.copyOf(bound);
    }

    static boolean supports(String id) { return ITEMS.stream().anyMatch(item->item.id().equals(id)); }

    private void search(String value) {
        query=value==null?"":value.substring(0,Math.min(value.length(),32));
        String term=query.strip().toLowerCase(Locale.ROOT);
        matches=term.isEmpty()?ITEMS:ITEMS.stream().filter(item->item.matches(term)).toList();
    }

    private void choose(String id) {
        // The template supplies data, not authority to change state to an arbitrary item ID.
        for(var item:matches) if(item.id().equals(id)) {selected=item;return;}
    }

    Map<String,?> snapshot() {
        return Map.of("query",query,"modal",modal,"rows",matches.stream().map(Choice::snapshot).toList(),
            "selected",selected.snapshot(),"hasQuery",!query.isEmpty());
    }
    Map<String,Consumer<String>> inputs() {return inputs;}
    Map<String,Consumer<String>> actions() {return actions;}
}
