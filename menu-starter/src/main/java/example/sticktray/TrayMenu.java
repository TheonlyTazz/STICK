package example.sticktray;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Temporary server-owned storage. The client constructor only mirrors slots for vanilla synchronization. */
final class TrayMenu extends AbstractContainerMenu {
    private static final int TRAY=0, FIRST_PLAYER=1, END=37;
    private static final Map<String,Integer> BINDINGS=createBindings();
    static final List<List<String>> ROWS=IntStream.range(0,4)
        .mapToObj(row->IntStream.range(row*9,row*9+9).mapToObj(TrayMenu::playerBinding).toList()).toList();

    private final ServerPlayer owner;
    private final SimpleContainer tray=new SimpleContainer(1);
    private boolean closed;

    TrayMenu(int id,Inventory inventory) {this(id,inventory,null);}

    TrayMenu(int id,Inventory inventory,ServerPlayer owner) {
        super(TrayMod.MENU.get(),id);
        this.owner=owner;
        addSlot(new Slot(tray,0,0,0) {
            @Override public boolean mayPlace(ItemStack stack) {return stack.is(Items.AMETHYST_SHARD);}
        });
        // Both sides use exactly the same order: tray, main inventory, then hotbar.
        for(int i=9;i<36;i++) addSlot(new Slot(inventory,i,0,0));
        for(int i=0;i<9;i++) addSlot(new Slot(inventory,i,0,0));
    }

    static Map<String,Integer> bindings() {return BINDINGS;}
    private static String playerBinding(int position) {return "p-"+position;}
    private static Map<String,Integer> createBindings() {
        var names=new LinkedHashMap<String,Integer>();
        names.put("tray",TRAY);
        for(int i=FIRST_PLAYER;i<END;i++) names.put(playerBinding(i-FIRST_PLAYER),i);
        return Map.copyOf(names);
    }

    @Override public boolean stillValid(Player player) {
        return !closed && (owner==null || owner==player && player.isAlive() && !player.isRemoved() && player.containerMenu==this);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if(!stillValid(player) || index<0 || index>=END) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if(!slot.mayPickup(player) || !slot.hasItem()) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var original=stack.copy();
        boolean moved=index==TRAY
            ?moveItemStackTo(stack,FIRST_PLAYER,END,true)
            :slots.get(TRAY).mayPlace(stack) && moveItemStackTo(stack,TRAY,TRAY+1,false);
        if(!moved || stack.getCount()==original.getCount()) return ItemStack.EMPTY;
        if(stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public void removed(Player player) {
        if(closed || owner!=null && player!=owner) return;
        closed=true;
        super.removed(player);
        if(owner!=null) clearContainer(player,tray);
    }
}
