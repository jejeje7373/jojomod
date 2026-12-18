package com.blockclover.client.relic;

import com.blockclover.registry.CloverEntities;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.bus.api.IEventBus;

public final class ClientGreatTree {
   private ClientGreatTree() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.registerEntityRenderer(CloverEntities.GREAT_TREE.get(), NoopRenderer::new));
   }
}
