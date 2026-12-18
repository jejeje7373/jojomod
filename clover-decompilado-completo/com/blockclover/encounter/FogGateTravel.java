package com.blockclover.encounter;

import net.minecraft.world.entity.player.Player;

public final class FogGateTravel {
   private static final ScopedValue<Player> TRANSFER = ScopedValue.newInstance();

   private FogGateTravel() {
   }

   public static void transfer(Player player, Runnable send) {
      ScopedValue.where(TRANSFER, player).run(send);
   }

   public static boolean transferring(Player player) {
      return TRANSFER.isBound() && TRANSFER.get() == player;
   }
}
