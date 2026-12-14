package dev.stick.client;

import dev.stick.template.TemplateEngine;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

public final class WindowedCatalogChecks {
    public static void main(String[] args) {
        var indexCalls = new AtomicInteger();
        var rows = IntStream.range(0, 20_000).mapToObj(i -> "artifact " + i + (i % 5 == 0 ? " GLASS" : " stone")).toList();
        var model = new WindowedCatalog<>(rows, row -> { indexCalls.incrementAndGet(); return row; }, 6);
        long initial = model.view().revision();
        check(model.view().rows().equals(rows.subList(0,6)));
        check(indexCalls.get() == rows.size());
        for (int i=0;i<rows.size();i+=73) {
            model.seek(i);
            var view=model.view();
            check(view.rows().equals(rows.subList(view.start(),view.end())));
            check(view.rows().size()==6);
        }
        check(model.view().revision()>initial && !model.seek(model.view().start()));
        check(model.move(Integer.MAX_VALUE) && model.view().lastStart()==19_994);
        check(model.view().rows().equals(rows.subList(19_994,20_000)) && !model.view().canMoveForward());
        check(model.seek(Long.MIN_VALUE) && !model.view().canMoveBack());
        check(model.seek(Long.MAX_VALUE) && model.view().start()==19_994);
        var original=Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            check(model.search("  ARTIFACT   glass "));
            check(model.view().total()==4_000 && model.view().start()==0);
            check(model.move(1) && model.view().rows().getFirst().equals(rows.get(5)));
            check(!model.search("ARTIFACT glass"));
            check(!model.search("artifact\u2003glass"));
            check(model.search("artifact UNMATCHABLE") && model.view().rows().isEmpty());
            check(!model.move(10) && model.view().total()==0);
            check(model.search("  ") && model.view().total()==20_000);
        } finally { Locale.setDefault(original); }
        check(indexCalls.get()==rows.size());
        check(new WindowedCatalog<>(List.of("one"), String::toString,40).view().rows().size()==1);
        check(!new WindowedCatalog<>(List.of(), Object::toString,1).view().canMoveForward());
        try { new WindowedCatalog<>(List.of("one"), String::toString,41); throw new AssertionError(); }
        catch(IllegalArgumentException expected) {}
        recipeCard();
        System.out.println("Windowed catalogue and recipe checks passed (20,000 rows, 275+ viewport slices).");
    }
    private static void recipeCard() {
        var engine=new TemplateEngine(id->{
            try(var in=WindowedCatalogChecks.class.getResourceAsStream("/assets/stick/stick/widgets/recipe-grid.stick")) {
                return new String(Objects.requireNonNull(in).readAllBytes(),StandardCharsets.UTF_8);
            } catch(java.io.IOException e){throw new AssertionError(e);}
        });
        String template="stick:widgets/recipe-grid";
        var entries=List.of("","minecraft:amethyst_shard","","","minecraft:copper_ingot","","","minecraft:copper_ingot","","ignore");
        var recipe=engine.render(template,Map.of("ingredients",entries,"result","minecraft:spyglass"));
        var grid=recipe.children().getFirst();
        check(grid.children().size()==3);
        check(grid.children().stream().allMatch(row->row.children().size()==3));
        var ids=grid.children().stream().flatMap(row->row.children().stream()).map(cell->cell.attrs().get("item")).toList();
        check(ids.equals(entries.subList(0,9)));
        check(recipe.children().getLast().attrs().get("item").equals("minecraft:spyglass"));
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Windowed catalogue assertion failed");
    }
}
