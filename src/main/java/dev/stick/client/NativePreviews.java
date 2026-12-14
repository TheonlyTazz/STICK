package dev.stick.client;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.function.Supplier;

/** Opt-in read-only native model widgets. Register with a local controller, not a template script. */
public final class NativePreviews {
    private NativePreviews() {}

    /** A centered vanilla item; the caller owns the stack. A null/empty stack draws nothing. */
    public static StickUi.CustomWidget item(Supplier<? extends ItemStack> source,int maxScale) {
        Objects.requireNonNull(source);
        if(maxScale<1||maxScale>6) throw new IllegalArgumentException("Item preview scale must be 1–6");
        return (graphics,x,y,w,h,attrs)->{
            if(w<16||h<16) return;
            ItemStack stack=source.get();
            if(stack==null||stack.isEmpty()) return;
            int scale=Math.min(maxScale,Math.min(w,h)/16);
            var pose=graphics.pose();
            pose.pushMatrix();
            try {
                pose.translate(x+(w-16*scale)/2,y+(h-16*scale)/2);
                pose.scale(scale);
                graphics.item(stack,0,0);
            } finally { pose.popMatrix(); }
        };
    }

    /**
     * A native inventory-style living model. The supplier must return a client-side,
     * already available entity. This renderer does not add, spawn, tick or edit it.
     */
    public static StickUi.CustomWidget entity(Supplier<? extends LivingEntity> source,int maxScale) {
        Objects.requireNonNull(source);
        if(maxScale<8||maxScale>64) throw new IllegalArgumentException("Living preview scale must be 8–64");
        return (graphics,x,y,w,h,attrs)->{
            if(w<16||h<16) return;
            var subject=source.get();
            if(subject==null||subject.isRemoved()||!subject.level().isClientSide()) return;
            float longest=Math.max(1f,Math.max(subject.getBbWidth(),subject.getBbHeight()));
            int scale=Math.clamp((int)((Math.min(w,h)-6)/longest),1,maxScale);
            InventoryScreen.renderEntityInInventoryFollowsAngle(graphics,x,y,x+w,y+h,
                scale,0.0f,-0.36f,0.12f,subject);
        };
    }
}
