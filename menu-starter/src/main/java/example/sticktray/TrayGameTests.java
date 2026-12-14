package example.sticktray;

import dev.stick.template.TemplateEngine;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;

@EventBusSubscriber(modid="sticktray")
public final class TrayGameTests {
    @SubscribeEvent public static void tests(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION,entries->entries.register(
            Identifier.fromNamespaceAndPath("sticktray","inventory"),TrayGameTests::inventory));
    }

    private static void inventory(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var menu=new TrayMenu(22,player.getInventory(),player);
        player.containerMenu=menu;
        try {
            var slots=new ArrayList<String>();
            var root=new TemplateEngine(TrayGameTests::read).render("sticktray:tray",Map.of("rows",TraySlotContract.ROWS));
            collect(root,slots);
            test.assertValueEqual(slots.size(),37,"Every native slot is authored exactly once");
            test.assertValueEqual(menu.slots.size(),37,"No phantom slots");
            test.assertValueEqual(new HashSet<>(slots),TraySlotContract.BINDINGS.keySet(),"Template and native slot IDs agree");
            test.assertValueEqual(TraySlotContract.BINDINGS.get("p-27"),28,"Hotbar begins at the expected native index");

            var inv=player.getInventory();
            var outsider=test.makeMockPlayer(GameType.SURVIVAL);
            test.assertFalse(menu.stillValid(outsider),"Another player does not own this tray");
            inv.setItem(9,new ItemStack(Items.AMETHYST_SHARD,8));
            inv.setItem(10,new ItemStack(Items.DIRT,3));
            menu.clicked(2,0,ContainerInput.QUICK_MOVE,player);
            test.assertValueEqual(inv.getItem(10).getCount(),3,"Shift-click rejects a non-shard");
            test.assertTrue(menu.getSlot(0).getItem().isEmpty(),"Rejected item never enters the tray");
            menu.getSlot(0).set(new ItemStack(Items.AMETHYST_SHARD,64));
            menu.clicked(1,0,ContainerInput.QUICK_MOVE,player);
            test.assertValueEqual(inv.getItem(9).getCount(),8,"Full tray does not consume any source item");
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),64,"Full tray cannot be overfilled");
            menu.getSlot(0).set(ItemStack.EMPTY);
            menu.clicked(1,0,ContainerInput.QUICK_MOVE,player);
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),8,"Shift-click moves the shard stack");
            test.assertTrue(inv.getItem(9).isEmpty(),"No copy remains at the source");
            menu.clicked(0,0,ContainerInput.QUICK_MOVE,player);
            test.assertTrue(menu.getSlot(0).getItem().isEmpty(),"Shift-click returns shards");
            test.assertValueEqual(inv.countItem(Items.AMETHYST_SHARD),8,"Round trip conserves items");

            menu.setCarried(new ItemStack(Items.DIRT,1));
            menu.clicked(0,0,ContainerInput.PICKUP,player);
            test.assertTrue(menu.getSlot(0).getItem().isEmpty(),"Direct placement also rejects dirt");
            test.assertValueEqual(menu.getCarried().getCount(),1,"Rejected carried item is not consumed");
            player.containerMenu=player.inventoryMenu;
            test.assertFalse(menu.stillValid(player),"Replaced menu is stale");
            test.assertTrue(menu.quickMoveStack(player,2).isEmpty(),"Stale shift-click mutates nothing");
            player.containerMenu=menu;

            menu.getSlot(0).set(new ItemStack(Items.AMETHYST_SHARD,4));
            menu.removed(outsider);
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),4,"Another player cannot drain the owner's tray");
            menu.removed(player);
            menu.removed(player);
            test.assertFalse(menu.stillValid(player),"Closed menu is no longer valid");
            test.assertTrue(menu.getSlot(0).getItem().isEmpty(),"Close drains temporary tray");
            test.assertTrue(menu.getCarried().isEmpty(),"Vanilla close returns the carried stack");
            test.assertValueEqual(inv.countItem(Items.AMETHYST_SHARD),12,"Double close cannot duplicate shards");
            test.assertValueEqual(inv.countItem(Items.DIRT),4,"Rejected dirt returns to inventory");
            test.succeed();
        } finally {
            player.containerMenu=player.inventoryMenu;
            player.connection.disconnect(Component.literal("Tray test complete"));
        }
    }

    private static void collect(TemplateEngine.Node node,ArrayList<String> names) {
        if(node.tag().equals("menu-slot")) names.add(node.attrs().get("bind"));
        for(var child:node.children()) collect(child,names);
    }

    private static String read(String id) {
        if(!id.startsWith("sticktray:")) return null;
        try(var in=TrayGameTests.class.getResourceAsStream("/assets/sticktray/stick/"+id.substring("sticktray:".length())+".stick")) {
            return in==null?null:new String(in.readAllBytes(),StandardCharsets.UTF_8);
        } catch(java.io.IOException e) {throw new UncheckedIOException(e);}
    }
}
