package dev.stickfixture;

import dev.stick.client.NativePreviews;
import dev.stick.client.StickUi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

import java.util.Map;

/** The preview instance is never admitted to a Minecraft level. */
final class ArchiveAttendant {
    static void open() {
        var client=Minecraft.getInstance();
        if(client.level==null) return;
        var level=client.level;
        var preview=EntityType.ALLAY.create(level,EntitySpawnReason.LOAD);
        if(preview==null) return;
        var definition=new StickUi.Definition(Component.literal("Archive Attendant"),
            "stickfixture:attendant","stickfixture:attendant");
        StickUi.open(definition,new StickUi.Controller(()->Map.of(),Map.of(),
            Map.of("return",arg->ArtifactDossier.open()),
            Map.of("stickfixture:allay",NativePreviews.entity(()->client.level==level?preview:null,60))));
    }
}
