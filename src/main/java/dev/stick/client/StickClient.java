package dev.stick.client;

import dev.stick.Stick;
import dev.stick.demo.AliasBook;
import dev.stick.demo.CatalogPager;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.*;

@EventBusSubscriber(modid=Stick.ID,value=Dist.CLIENT)
public final class StickClient {
    private static final StickUi.Definition DEMO=new StickUi.Definition(Component.literal("STICK | Add an alias"),
            "stick:demo/alias","stick:demo/alias");
    private static int openQueued;
    private StickClient() {}

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stick").executes(c->{openQueued=1;return 1;})
                .then(Commands.literal("demo").executes(c->{openQueued=1;return 1;}))
                .then(Commands.literal("map").executes(c->{openQueued=2;return 1;}))
                .then(Commands.literal("range").executes(c->{openQueued=3;return 1;})));
    }

    @SubscribeEvent public static void onTick(ClientTickEvent.Post event) {
        int request=openQueued;
        openQueued=0;
        if(request==1)open();
        if(request==2)ShelfMapDemo.open();
        if(request==3)RangeDemo.open();
    }

    /** Opens the sample from integrations and client tests. */
    public static void open() {
        var client=Minecraft.getInstance();
        client.execute(()->{
            try {
                Demo demo=new Demo(new AliasBook(FMLPaths.CONFIGDIR.get().resolve("stick/demo-aliases.txt")));
                StickUi.open(DEMO,demo.controller());
            } catch (Exception e) {
                if(client.player!=null)client.gui.getChat().addClientSystemMessage(Component.literal("STICK: "+e.getMessage()));
            }
        });
    }

    private record Entry(String id, String label,Map<String,String> data,String search) {
        Entry(String id,String label){this(id,label,Map.of("id",id,"name",label),(label+" "+id).toLowerCase(Locale.ROOT));}
    }
    private static final class Demo {
        final AliasBook book;
        final CatalogPager<Entry> items;
        String alias="",query="apple";
        Map<String,String> savedNotice=Map.of();
        Entry selected;
        boolean showIds=true;
        Demo(AliasBook book) {
            this.book=book;
            List<Entry> all=BuiltInRegistries.ITEM.stream().filter(item->!item.getDefaultInstance().isEmpty())
                    .map(item->new Entry(BuiltInRegistries.ITEM.getKey(item).toString(),new ItemStack(item).getHoverName().getString()))
                    .sorted(Comparator.comparing(Entry::label,String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id)).toList();
            items=new CatalogPager<>(all,Entry::search,12);
            items.search(query);
        }
        Map<String,?> snapshot() {
            var out=new LinkedHashMap<String,Object>();
            var page=items.view();
            out.put("alias",alias);out.put("query",query);out.put("matches",page.rows().stream().map(Entry::data).toList());
            out.put("matchesCount",page.total());out.put("selected",selected==null?null:selected.data);
            out.put("page",Map.of("first",page.first(),"last",page.last(),"number",page.number(),"pages",page.pages(),
                    "previous",page.hasPrevious(),"next",page.hasNext(),"revision",page.revision()));
            out.put("showIds",showIds);
            out.put("canSave",selected!=null&&AliasBook.validAlias(alias));
            out.put("savedNotice",savedNotice);out.put("savedCount",book.aliases().size());
            return out;
        }
        StickUi.Controller controller(){
            return new StickUi.Controller(this::snapshot,Map.of(
                    "alias",value->{alias=value;savedNotice=Map.of();},"query",value->{query=value;items.search(value);savedNotice=Map.of();}),
                    Map.of("pickItem",this::pick,"saveAlias",arg->save(),"toggleIds",arg->showIds=!showIds,
                           "previousPage",arg->items.move(-1),"nextPage",arg->items.move(1),"reload",arg->{
                        if(Minecraft.getInstance().screen instanceof StickScreen s)s.reloadAssets();
                    }));
        }
        private void pick(String id) { selected=items.view().rows().stream().filter(e->e.id.equals(id)).findFirst().orElse(selected);savedNotice=Map.of(); }
        private void save() {
            if(selected==null || !AliasBook.validAlias(alias))return;
            try {
                book.save(alias,selected.id);
                savedNotice=Map.of("alias",":@"+AliasBook.normalize(alias)+":","item",selected.label);
            } catch (Exception e) {throw new IllegalArgumentException("Could not save alias: "+e.getMessage(),e);}
        }
    }
}
