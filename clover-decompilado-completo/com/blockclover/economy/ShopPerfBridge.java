package com.blockclover.economy;

import java.util.List;
import net.minecraft.server.MinecraftServer;

public final class ShopPerfBridge {
   private ShopPerfBridge() {
   }

   public static List<OutfitShop.Item> activeOffers(MinecraftServer server) {
      if (!Boolean.getBoolean("blockclover.serverAudit")) {
         throw new IllegalStateException("QA audit property required");
      } else {
         RotationRules.State state = ShopShelf.today(server);
         return OutfitShop.get().offers(state.shelf());
      }
   }
}
