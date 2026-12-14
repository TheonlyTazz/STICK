package dev.stickfixture.machine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.Map;

/** An isolated, per-open session. Closing returns both working stacks via vanilla inventory rules. */
public final class ResonatorMenu extends AbstractContainerMenu {
    public static final int PATIENT=0, QUICK=1;
    private static final int INPUT=0, OUTPUT=1, FIRST_INV=2, FIRST_HOTBAR=29, END=38;
    private static final int COST=4;
    private final ServerPlayer owner;
    private final SimpleContainer storage = new SimpleContainer(2);
    private final DataSlot mode=DataSlot.standalone();
    private final DataSlot progress=DataSlot.standalone();
    private boolean closed;

    public ResonatorMenu(int id,Inventory inventory) { this(id,inventory,null); }

    ResonatorMenu(int id,Inventory inventory,ServerPlayer owner) {
        super(ResonatorFixture.MENU.get(),id);
        this.owner=owner;
        addSlot(new Slot(storage,INPUT,0,0) {
            @Override public boolean mayPlace(ItemStack stack) {return stack.is(Items.AMETHYST_SHARD);}
        });
        addSlot(new Slot(storage,OUTPUT,0,0) {
            @Override public boolean mayPlace(ItemStack stack) {return false;}
        });
        for(int i=9;i<36;i++) addSlot(new Slot(inventory,i,0,0));
        for(int i=0;i<9;i++) addSlot(new Slot(inventory,i,0,0));
        addDataSlot(mode);
        addDataSlot(progress);
    }

    public static Map<String,Integer> bindings() {
        var ids = new LinkedHashMap<String,Integer>();
        ids.put("input",INPUT);
        ids.put("output",OUTPUT);
        for(int i=0;i<36;i++) ids.put("p-"+i,FIRST_INV+i);
        return Map.copyOf(ids);
    }

    public int mode() {return mode.get();}
    public int progress() {return progress.get();}
    public int duration() {return mode()==QUICK?42:95;}

    @Override public boolean stillValid(Player player) {
        return !closed && (owner==null || owner==player && owner.isAlive() && !owner.isRemoved());
    }

    @Override public boolean clickMenuButton(Player player,int buttonId) {
        if(owner==null || player.containerMenu!=this || !stillValid(player) ||
            (buttonId!=PATIENT && buttonId!=QUICK)) return false;
        if(mode()!=buttonId) {
            mode.set(buttonId);
            progress.set(0);
        }
        return true;
    }

    void advance(ServerPlayer ticking) {
        if(owner==null || ticking.containerMenu!=this || !stillValid(ticking)) return;
        var source=storage.getItem(INPUT);
        var target=storage.getItem(OUTPUT);
        if(!source.is(Items.AMETHYST_SHARD) || source.getCount()<COST ||
            !target.isEmpty() && (!target.is(Items.AMETHYST_BLOCK) || target.getCount()>=target.getMaxStackSize())) {
            if(progress()!=0) progress.set(0);
            return;
        }
        if(progress()+1<duration()) {
            progress.set(progress()+1);
            return;
        }
        source.shrink(COST);
        if(source.isEmpty()) storage.setItem(INPUT,ItemStack.EMPTY);
        if(target.isEmpty()) storage.setItem(OUTPUT,new ItemStack(Items.AMETHYST_BLOCK));
        else target.grow(1);
        storage.setChanged();
        progress.set(0);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if(!stillValid(player)||index<0||index>=END) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if(!slot.mayPickup(player)||!slot.hasItem()) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var original=stack.copy();
        boolean moved;
        if(index<FIRST_INV) moved=moveItemStackTo(stack,FIRST_INV,END,true);
        else if(stack.is(Items.AMETHYST_SHARD)) moved=moveItemStackTo(stack,INPUT,INPUT+1,false);
        else if(index<FIRST_HOTBAR) moved=moveItemStackTo(stack,FIRST_HOTBAR,END,false);
        else moved=moveItemStackTo(stack,FIRST_INV,FIRST_HOTBAR,false);
        if(!moved || stack.getCount()==original.getCount()) return ItemStack.EMPTY;
        if(stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if(player==owner && !closed) {
            closed=true;
            clearContainer(player,storage);
        }
    }
}
