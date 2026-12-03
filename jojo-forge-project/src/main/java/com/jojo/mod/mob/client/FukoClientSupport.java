package com.jojo.mod.mob.client;

import com.jojo.mod.mob.ModCustomMobs;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;

public final class FukoClientSupport {
   private FukoClientSupport() {
   }

   public static void onRegisterRenderers(RegisterRenderers var0) {
      var0.registerEntityRenderer((EntityType)ModCustomMobs.FUKO.get(), FukoRenderer::new);
   }
}
