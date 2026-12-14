package dev.stick.gametest;

import dev.stick.style.StyleSheet;
import dev.stick.template.TemplateEngine;
import dev.stick.template.TemplateExtensions;
import dev.stick.template.TemplateEngine.Node;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@EventBusSubscriber(modid = "stick")
public final class StickGameTests {
    private static final String FIXTURE = "stick:workbench";
    private static final BlockPos CENTER = BlockPos.ZERO;

    private StickGameTests() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, entries -> {
            entries.register(id("live_registry_binding"), StickGameTests::liveRegistryBinding);
            entries.register(id("selection_updates"), StickGameTests::selectionUpdates);
            entries.register(id("world_state_styling"), StickGameTests::worldStateStyling);
            entries.register(id("keyed_world_choices"), StickGameTests::keyedWorldChoices);
            entries.register(id("registered_template_helpers"), StickGameTests::registeredTemplateHelpers);
        });
    }

    private static void registeredTemplateHelpers(GameTestHelper test) {
        BlockPos second = CENTER.east();
        test.setBlock(CENTER, Blocks.BOOKSHELF);
        test.setBlock(second, Blocks.AMETHYST_BLOCK);
        var ids = List.of(CENTER, second).stream()
            .map(pos -> BuiltInRegistries.ITEM.getKey(test.getBlockState(pos).getBlock().asItem()).toString())
            .toList();
        var helpers = TemplateExtensions.builder()
            .test("workbench::gem", 0, args -> "minecraft:amethyst_block".equals(args.getFirst()))
            .function("workbench::selection", 1, args -> args.getFirst() == null ? "missing" : args.getFirst())
            .filter("workbench::caption", 0, args -> "Found " + args.getFirst())
            .build();
        var engine = new TemplateEngine(id -> """
            <panel>{% set ids = packed | split(';') %}
              {% set rows = ids | map(item => {itemId: item}) %}
              {% set {itemId: result, title} = {itemId: rows | column('itemId') | find(item => item is workbench::gem)} %}
              <item-icon item="{{ workbench::selection(result) }}" />
              <text>{{ title ?? (result | workbench::caption) }}</text>
            </panel>
            """);
        var rendered = engine.render("stick:helpers", Map.of("packed", String.join(";", ids)), helpers);
        test.assertValueEqual(child(rendered, "item-icon").attrs().get("item"), "minecraft:amethyst_block",
            "The helper predicate must find the real placed amethyst block");
        test.assertValueEqual(child(rendered, "text").text(), "Found minecraft:amethyst_block",
            "Function and filter use controller data without exposing the world");
        test.succeed();
    }

    private static void liveRegistryBinding(GameTestHelper test) {
        test.setBlock(CENTER, Blocks.BOOKSHELF);
        ItemStack stack = test.getBlockState(CENTER).getBlock().asItem().getDefaultInstance();
        Identifier registryId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        test.assertTrue(stack.is(Items.BOOKSHELF), "The world bookshelf must resolve to its real vanilla item");

        var storage = new SimpleContainer(2);
        storage.setItem(0, stack.copyWithCount(64));
        storage.setItem(1, new ItemStack(Items.AMETHYST_SHARD, 7));
        var bounds = new TemplateEngine(id -> "<text>{{ min(counts) }}–{{ max(counts) }}</text>");
        test.assertValueEqual(bounds.render("stick:stack_bounds", Map.of(
                "counts", List.of(storage.getItem(0).getCount(), storage.getItem(1).getCount()))).text(),
                "7–64", "Stack count bounds come from the server's actual container data");

        Node tree = engine(test).render(FIXTURE, view(stack));
        Node icon = child(tree, "item-icon");
        test.assertValueEqual(icon.attrs().get("item"), registryId.toString(),
                "The template must bind the item ID derived from the world");
        test.assertValueEqual(child(tree, "button").attrs().get("action"), "select",
                "The bundled button retains its declarative action");
        test.succeed();
    }

    private static void selectionUpdates(GameTestHelper test) {
        SimpleContainer inventory = new SimpleContainer(1);
        TemplateEngine engine = engine(test);
        Node empty = engine.render(FIXTURE, view(inventory.getItem(0)));
        test.assertTrue(empty.children().stream().noneMatch(n -> n.tag().equals("item-icon")),
                "Empty inventory must not render an icon");
        test.assertValueEqual(child(empty, "button").attrs().get("label"), "No item to select",
                "The empty selection explains why the button cannot be used");
        test.assertValueEqual(child(empty, "button").attrs().get("disabled"), "true",
                "The declarative selection action is disabled when the input is empty");

        inventory.setItem(0, Items.ENCHANTED_GOLDEN_APPLE.getDefaultInstance());
        Node filled = engine.render(FIXTURE, view(inventory.getItem(0)));
        test.assertValueEqual(child(filled, "item-icon").attrs().get("item"), "minecraft:enchanted_golden_apple",
                "Rerendering must replace the empty branch with the real stack preview");
        test.assertValueEqual(child(filled, "button").attrs().get("label"), "Select item",
                "The accessible label updates when the inventory changes");
        test.assertValueEqual(child(filled, "button").attrs().get("disabled"), "false",
                "The action becomes available when the inventory changes");
        test.succeed();
    }

    private static void worldStateStyling(GameTestHelper test) {
        StyleSheet styles = StyleSheet.parse(resource(test, "stick_tests/workbench.css"));
        test.setBlock(CENTER, Blocks.AIR);
        Map<String, String> empty = selectedStyle(styles, test);
        test.assertValueEqual(empty.get("border-color"), "#405060", "Base style applies before selection");

        test.setBlock(CENTER, Blocks.AMETHYST_BLOCK);
        Map<String, String> picked = selectedStyle(styles, test);
        test.assertValueEqual(picked.get("border-color"), "#ffd479",
                "The selected rule must cascade once the world contains the selected block");
        test.assertValueEqual(picked.get("color"), "#f0e0b0", "Selection does not discard less specific properties");
        test.succeed();
    }

    private static void keyedWorldChoices(GameTestHelper test) {
        BlockPos second = CENTER.east();
        test.setBlock(CENTER, Blocks.BOOKSHELF);
        test.setBlock(second, Blocks.AMETHYST_BLOCK);
        var choices = new LinkedHashMap<String, String>();
        for (BlockPos pos : List.of(CENTER, second)) {
            var item = test.getBlockState(pos).getBlock().asItem();
            choices.put(BuiltInRegistries.ITEM.getKey(item).toString(), "Shelf " + pos.getX());
        }
        var engine = new TemplateEngine(name -> switch(name) {
            case "stick:keyed" -> resource(test, "stick_tests/keyed_choices.stick");
            case "stick:choice" -> resource(test, "stick_tests/composed_choice.stick");
            case "stick:optional/label" -> resource(test, "stick_tests/fallback_label.stick");
            default -> null;
        });
        var full = engine.render("stick:keyed", Map.of("choices", choices, "caller", "Private state"));
        test.assertValueEqual(full.children().getFirst().text(), "Shelf 0 and Shelf 1", "Actual choices form a human-readable summary");
        test.assertValueEqual(full.children().getLast().text(), "Default prompt", "The fallback receives its declared input, not the surrounding controller state");
        var rows = full.children().stream().filter(n -> n.tag().equals("button")).toList();
        test.assertValueEqual(rows.stream().map(n -> n.attrs().get("key")).toList(),
                List.of("minecraft:bookshelf", "minecraft:amethyst_block"), "Key order follows the model");
        test.assertValueEqual(rows.stream().map(n -> n.attrs().get("class")).toList(),
                List.of("stripe-a", "stripe-b"), "Alternating row styles follow the observed iteration order");
        test.assertValueEqual(rows.getLast().attrs().get("arg"), "minecraft:amethyst_block",
                "The stable registry key also becomes the action argument");
        var page = child(engine.render("stick:keyed", Map.of("choices", choices, "pageStart", 1, "pageLength", 1)), "button");
        test.assertValueEqual(page.attrs().get("key"), "minecraft:amethyst_block",
                "Paging keeps the original registry key for the visible row");
        test.assertValueEqual(page.attrs().get("label"), "1 of 1", "Loop counters describe the visible page");
        test.assertValueEqual(page.attrs().get("native-item"), "true", "The actual registry key has the vanilla namespace");
        var reversed = engine.render("stick:keyed", Map.of("choices", choices, "newestFirst", true))
                .children().stream().filter(n -> n.tag().equals("button")).toList();
        test.assertValueEqual(reversed.stream().map(n -> n.attrs().get("key")).toList(),
                List.of("minecraft:amethyst_block", "minecraft:bookshelf"), "Reversing display order must retain both registry keys");
        test.assertValueEqual(reversed.getFirst().attrs().get("arg"), "minecraft:amethyst_block",
                "The newest row's action still selects the correct block");
        var newest = child(engine.render("stick:keyed", Map.of("choices", choices, "newestFirst", true, "pageLength", 1)), "button");
        test.assertValueEqual(newest.attrs().get("key"), "minecraft:amethyst_block", "Reverse must run before the page slice");
        test.assertValueEqual(choices.firstEntry().getKey(), "minecraft:bookshelf", "Reverse must not reorder the controller model");
        var overrides = Map.of("minecraft:amethyst_block", "Selected shelf", "minecraft:diamond", "Not in world");
        var relabeled = engine.render("stick:keyed", Map.of("choices", choices, "overrides", overrides)).children()
                .stream().filter(n -> n.tag().equals("button")).toList();
        test.assertValueEqual(relabeled.size(), 2, "Labels cannot add a choice absent from the model");
        test.assertValueEqual(relabeled.getLast().text(), "Selected shelf",
                "Display overrides apply without replacing stable registry key");
        var restricted = engine.render("stick:keyed", Map.of("choices", choices, "allowed", List.of("minecraft:amethyst_block")))
                .children().stream().filter(n -> n.tag().equals("button")).toList();
        test.assertValueEqual(restricted.stream().map(n -> n.attrs().get("disabled")).toList(),
                List.of("true", "false"), "The controller's allowed registry IDs control which choices can be activated");

        var filtered = engine.render("stick:keyed", Map.of(
                "choices", choices, "shown", List.of("minecraft:amethyst_block", "minecraft:diamond")));
        test.assertTrue(filtered.children().stream().anyMatch(n -> "shown-labels".equals(n.attrs().get("key"))
                && n.text().equals("minecraft:amethyst_block")), "Mapped data uses the real filtered registry key");
        var filteredRows = filtered.children().stream().filter(n -> n.tag().equals("button")).toList();
        test.assertValueEqual(filteredRows.stream().map(n -> n.attrs().get("key")).toList(),
                List.of("minecraft:amethyst_block"), "Template filtering retains the registry key and cannot invent an entry");
        test.assertValueEqual(filteredRows.getFirst().attrs().get("label"), "1 of 1", "Loop counters describe the filtered result");

        choices.remove("minecraft:bookshelf");
        var remaining = child(engine.render("stick:keyed", Map.of("choices", choices)), "button");
        test.assertValueEqual(remaining.attrs().get("key"), "minecraft:amethyst_block",
                "Removing an earlier entry cannot change this widget's identity");
        test.assertValueEqual(remaining.attrs().get("label"), "1 of 1", "Loop metadata reflects the updated map");
        choices.clear();
        test.assertValueEqual(engine.render("stick:keyed", Map.of("choices", choices)).children().getFirst().text(),
                "No choices", "A supplied empty map uses its own empty state");
        test.assertValueEqual(engine.render("stick:keyed", Map.of()).children().getFirst().text(),
                "Choices unavailable", "An unavailable map is distinct from an empty collection");
        test.succeed();
    }

    private static Map<String, String> selectedStyle(StyleSheet styles, GameTestHelper test) {
        Set<String> states = test.getBlockState(CENTER).isAir() ? Set.of() : Set.of("selected");
        return styles.resolve(List.of(
                new StyleSheet.Element("panel", "", Set.of("workbench"), Set.of()),
                new StyleSheet.Element("button", "", Set.of("preview"), states)
        ));
    }

    private static TemplateEngine engine(GameTestHelper test) {
        return new TemplateEngine(name -> FIXTURE.equals(name)
                ? resource(test, "stick_tests/workbench.stick") : null);
    }

    private static Map<String, ?> view(ItemStack stack) {
        return Map.of(
                "hasItem", !stack.isEmpty(),
                "item", Map.of("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
        );
    }

    private static Node child(Node tree, String tag) {
        return tree.children().stream().filter(n -> n.tag().equals(tag)).findFirst().orElseThrow();
    }

    private static String resource(GameTestHelper test, String path) {
        try (var stream = test.getLevel().getServer().getResourceManager().open(id(path))) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(path, ex);
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("stick", path);
    }
}
