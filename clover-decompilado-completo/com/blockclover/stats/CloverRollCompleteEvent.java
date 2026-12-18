package com.blockclover.stats;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public class CloverRollCompleteEvent extends PlayerEvent {
   public CloverRollCompleteEvent(ServerPlayer player) {
      super(player);
   }

   public ServerPlayer getEntity() {
      return (ServerPlayer)super.getEntity();
   }
}
