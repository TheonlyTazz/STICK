package dev.stickfixture.machine;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="stickfixture")
public final class ResonatorGameTests {
    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION,entries->entries.register(
            Identifier.fromNamespaceAndPath("stickfixture","resonator_native"),ResonatorGameTests::nativeMenu));
    }

    private static void nativeMenu(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var menu=new ResonatorMenu(42,player.getInventory(),player);
        player.containerMenu=menu;
        try {
            test.assertValueEqual(menu.slots.size(),38,"Bindings must not create server-side phantom slots");
            test.assertValueEqual(ResonatorMenu.bindings().size(),38,"All slots are named");
            test.assertFalse(menu.clickMenuButton(player,99),"Unknown button is not a setting");
            test.assertTrue(menu.clickMenuButton(player,ResonatorMenu.QUICK),"Owner can switch profile");
            test.assertValueEqual(menu.mode(),ResonatorMenu.QUICK,"Approved setting is authoritative");
            player.containerMenu=player.inventoryMenu;
            test.assertFalse(menu.clickMenuButton(player,ResonatorMenu.PATIENT),"A stale menu cannot change mode");
            player.containerMenu=menu;

            menu.getSlot(0).set(new ItemStack(Items.AMETHYST_SHARD,3));
            for(int i=0;i<100;i++) menu.advance(player);
            test.assertTrue(menu.getSlot(1).getItem().isEmpty(),"Three shards cannot craft an output");
            menu.getSlot(0).set(ItemStack.EMPTY);

            player.getInventory().setItem(9,new ItemStack(Items.AMETHYST_SHARD,8));
            menu.clicked(2,0,ContainerInput.QUICK_MOVE,player);
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),8,"Shift-click transfers actual items");
            test.assertTrue(player.getInventory().getItem(9).isEmpty(),"Transfer conserves the stack");
            for(int i=0;i<menu.duration()-1;i++) menu.advance(player);
            test.assertTrue(menu.getSlot(1).getItem().isEmpty(),"No craft before final tick");
            menu.advance(player);
            test.assertTrue(menu.getSlot(1).getItem().is(Items.AMETHYST_BLOCK),"Recipe has real item output");
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),4,"Successful craft consumes exactly four input");
            menu.getSlot(1).set(new ItemStack(Items.AMETHYST_BLOCK,64));
            for(int i=0;i<menu.duration()+2;i++) menu.advance(player);
            test.assertValueEqual(menu.getSlot(0).getItem().getCount(),4,"Full output cannot eat ingredients");
            menu.getSlot(1).set(new ItemStack(Items.AMETHYST_BLOCK,1));
            menu.clicked(1,0,ContainerInput.QUICK_MOVE,player);
            test.assertTrue(menu.getSlot(1).getItem().isEmpty(),"Result can shift-click to player inventory");

            menu.setCarried(new ItemStack(Items.AMETHYST_SHARD,8));
            menu.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,0),ContainerInput.QUICK_CRAFT,player);
            menu.clicked(2,AbstractContainerMenu.getQuickcraftMask(1,0),ContainerInput.QUICK_CRAFT,player);
            menu.clicked(3,AbstractContainerMenu.getQuickcraftMask(1,0),ContainerInput.QUICK_CRAFT,player);
            menu.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,0),ContainerInput.QUICK_CRAFT,player);
            test.assertValueEqual(menu.getSlot(2).getItem().getCount(),4,"Vanilla drag split, first slot");
            test.assertValueEqual(menu.getSlot(3).getItem().getCount(),4,"Vanilla drag split, second slot");
            test.assertTrue(menu.getCarried().isEmpty(),"Split leaves no duplicate carried items");

            menu.setCarried(new ItemStack(Items.AMETHYST_SHARD,2));
            menu.clicked(1,0,ContainerInput.PICKUP,player);
            test.assertTrue(menu.getSlot(1).getItem().isEmpty(),"Output rejects player insertion");
            test.assertValueEqual(menu.getCarried().getCount(),2,"Rejected write leaves carried stack untouched");
            menu.removed(player);
            test.assertFalse(menu.stillValid(player),"Closed session won't process requests");
            test.assertTrue(menu.getSlot(0).getItem().isEmpty(),"Close drains temporary storage");
            test.assertTrue(menu.getCarried().isEmpty(),"Close returns cursor stack");
            test.assertValueEqual(player.getInventory().countItem(Items.AMETHYST_SHARD),14,"Close conserves all remaining shards");
            test.assertValueEqual(player.getInventory().countItem(Items.AMETHYST_BLOCK),1,"Crafted result remains in inventory");
            test.succeed();
        } finally {
            player.containerMenu=player.inventoryMenu;
            player.connection.disconnect(Component.literal("STICK GameTest complete"));
        }
    }
}
