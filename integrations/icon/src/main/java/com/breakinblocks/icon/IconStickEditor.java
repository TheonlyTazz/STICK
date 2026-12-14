package com.breakinblocks.icon;

import dev.stick.client.StickUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Client-only view over ICON's original table and glyph registry; no duplicate config or resolver. */
final class IconStickEditor {
    private static final String THEME = "icon:stick-aliases";
    private static final int PAGE_SIZE = 4;
    private static boolean commandQueued;
    private final Screen parent;
    private final AliasTable.Settings opened = AliasTable.current();
    private final StickAliasDraft<Identifier> draft =
            new StickAliasDraft<>(opened.aliases(), AliasTable::validName, AliasTable.LIMIT);
    private String status = "";
    private int page;
    private Screen editor;

    private IconStickEditor(Screen parent) { this.parent = parent; }

    static void register() {
        NeoForge.EVENT_BUS.addListener(IconStickEditor::registerCommands);
        NeoForge.EVENT_BUS.addListener(IconStickEditor::clientTick);
    }
    private static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("iconaliases").executes(context -> {
            commandQueued = true;
            return 1;
        }));
    }
    private static void clientTick(ClientTickEvent.Post event) {
        if (!commandQueued) return;
        commandQueued = false;
        var client = Minecraft.getInstance();
        client.setScreen(create(client.screen));
    }
    static Screen create(Screen parent) {
        var controller = new IconStickEditor(parent);
        controller.editor = StickUi.window(new StickUi.Definition(Component.literal("ICON  |  Aliases"), THEME, THEME),
                new StickUi.Controller(controller::view,
                        Map.of("name", value -> { controller.draft.name = value; controller.status = ""; }),
                        Map.of("pick", key -> controller.pick(),
                               "stage", key -> controller.stage(),
                               "edit", controller::edit,
                               "remove", controller::remove,
                               "page", controller::page,
                               "reset-entry", key -> { controller.draft.clear(); controller.status = ""; },
                               "classic", key -> controller.classic(),
                               "apply", key -> controller.apply(),
                               "close", key -> StickUi.close(controller.editor))),
                parent, StickUi.WindowOptions.inventory(338, 254, 250, 168));
        return controller.editor;
    }
    private Map<String, ?> view() {
        String loadError = AliasTable.loadError();
        String error = draft.error(IconStickEditor::usable);
        int pageCount = pageCount(draft.entries.size());
        var rows = StickAliasDraft.page(new ArrayList<>(draft.entries.entrySet()), page, PAGE_SIZE);
        var model = new LinkedHashMap<String,Object>();
        model.put("name", draft.name);
        model.put("headerIcon", Items.NAME_TAG.builtInRegistryHolder().areComponentsBound());
        model.put("chosen", draft.target == null ? "" : draft.target.toString());
        model.put("token", draft.key().isEmpty() ? ":@alias:" : ":@" + draft.key() + ":");
        model.put("pending", draft.pending());
        model.put("editing", draft.editing != null);
        model.put("canStage", loadError == null && draft.pending() && error.isEmpty());
        model.put("canApply", loadError == null && (draft.dirty() || (draft.pending() && error.isEmpty()))
                && (!draft.pending() || error.isEmpty()));
        model.put("status", loadError != null ? loadError : !error.isEmpty() ? error : status);
        model.put("state", draft.dirty() || draft.pending() ? "Unapplied" : "Saved");
        model.put("canClassic", !draft.dirty() && !draft.pending());
        model.put("pageLabel", (page + 1) + " / " + pageCount + "   ·   " + draft.entries.size() + " aliases");
        model.put("prev", page > 0);
        model.put("next", page + 1 < pageCount);
        model.put("entries", rows.stream().map(row -> Map.of("key", row.getKey(),
                "id", row.getValue().toString(), "label", ":@" + row.getKey() + ":",
                "available", BuiltInRegistries.ITEM.get(row.getValue())
                        .filter(holder -> holder.areComponentsBound()).isPresent())).toList());
        return model;
    }
    private static boolean usable(Identifier item) {
        return IconMapper.isReady() && IconMapper.codepointForOptional(item).isPresent();
    }
    private static int pageCount(int count) { return Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE); }
    private void page(String direction) {
        int delta = direction.equals("prev") ? -1 : direction.equals("next") ? 1 : 0;
        page = Math.clamp(page + delta, 0, pageCount(draft.entries.size()) - 1);
    }
    private void edit(String key) {
        if (draft.pending()) {
            status = "Stage or clear the current entry first.";
            return;
        }
        draft.edit(key);
        status = "";
        StickUi.requestFocus(editor, "alias-name");
    }
    private void remove(String key) {
        if (!draft.entries.containsKey(key)) return;
        draft.remove(key);
        page = Math.min(page, pageCount(draft.entries.size()) - 1);
        status = "Removal staged. Apply to publish.";
    }
    private void stage() {
        if (AliasTable.loadError() != null) return;
        String key = draft.key();
        if (!draft.stage(IconStickEditor::usable)) return;
        page = draft.entries.headMap(key).size() / PAGE_SIZE;
        status = "Staged :@" + key + ":. Apply to use it.";
        StickUi.requestFocus(editor, "alias-name");
    }
    private void classic() {
        if (draft.dirty() || draft.pending()) return;
        Minecraft.getInstance().setScreen(new AliasScreen(parent));
    }
    private void apply() {
        if (AliasTable.loadError() != null) return;
        if (draft.pending() && !draft.stage(IconStickEditor::usable)) return;
        if (!draft.dirty()) { StickUi.close(editor); return; }
        if (!AliasTable.current().equals(opened)) {
            status = "ICON aliases changed underneath this editor. Reopen to avoid overwriting them.";
            return;
        }
        try {
            AliasTable.save(new AliasTable.Settings(draft.entries, opened.preferred()));
            StickUi.close(editor);
        } catch (IOException | IllegalStateException failure) {
            status = "ICON could not save the alias table. Your draft is still here.";
        }
    }
    private void pick() {
        var picker = new Picker();
        StickUi.openModal(new StickUi.Definition(Component.literal("Pick an ICON target"), "icon:stick-picker", THEME),
                new StickUi.Controller(picker::view,
                        Map.of("search", picker::search),
                        Map.of("pick-target", picker::select, "filter", unused -> picker.toggle(),
                               "browse", picker::page, "back", unused -> StickUi.close(Minecraft.getInstance().screen))),
                StickUi.WindowOptions.inventory(306, 218, 234, 151));
    }

    private record Entry(Identifier id, String label, String searchable, boolean block, boolean preview) {}

    private final class Picker {
        private final List<Entry> catalog;
        private List<Entry> results;
        private String query = "";
        private boolean blocksOnly;
        private int page;
        Picker() {
            var cache = new HashMap<String, String>();
            var items = new ArrayList<Entry>();
            for (var item : BuiltInRegistries.ITEM) {
                if (item == Items.AIR) continue;
                Identifier id = BuiltInRegistries.ITEM.getKey(item);
                if (id == null) continue;
                // Do not request unbound item components from the title-screen registry.
                var stack = item.builtInRegistryHolder().areComponentsBound() ? item.getDefaultInstance() : null;
                if (stack != null && stack.isEmpty()) continue;
                var label = stack != null ? stack.getHoverName().getString() : Component.translatable(item.getDescriptionId()).getString();
                String mod = cache.computeIfAbsent(id.getNamespace(), ns -> ModList.get().getModContainerById(ns)
                        .map(container -> container.getModInfo().getDisplayName()).orElse(ns));
                items.add(new Entry(id, label, AliasPicker.searchText(label, id.toString(), mod, List.of()), item instanceof BlockItem, stack != null));
            }
            items.sort(Comparator.comparing(Entry::id));
            catalog = List.copyOf(items);
            results = catalog;
        }
        Map<String, ?> view() {
            var rows = StickAliasDraft.page(results, page, PAGE_SIZE);
            return Map.of("search", query, "blocksOnly", blocksOnly, "prev", page > 0,
                     "next", page + 1 < pageCount(results.size()),
                     "summary", results.size() + " results   ·   " + (page + 1) + " / " + pageCount(results.size()),
                     "results", rows.stream().map(item -> Map.of("id", item.id().toString(), "label", item.label(),
                                                            "preview", item.preview())).toList());
        }
        void search(String value) { query = value; update(); }
        void toggle() { blocksOnly = !blocksOnly; update(); }
        void page(String direction) {
            int delta = direction.equals("prev") ? -1 : direction.equals("next") ? 1 : 0;
            page = Math.clamp(page + delta, 0, pageCount(results.size()) - 1);
        }
        void update() {
            var tokens = AliasPicker.tokens(query);
            results = catalog.stream().filter(item -> (!blocksOnly || item.block()) &&
                    AliasPicker.matchesSearch(item.searchable(), tokens)).toList();
            page = 0;
        }
        void select(String id) {
            var chosen = StickAliasDraft.page(results, page, PAGE_SIZE).stream()
                    .filter(item -> item.id().toString().equals(id)).findFirst();
            if (chosen.isEmpty()) return;
            draft.target = chosen.get().id();
            status = "";
            if (StickUi.close(Minecraft.getInstance().screen)) StickUi.refresh(editor);
        }
    }
}
