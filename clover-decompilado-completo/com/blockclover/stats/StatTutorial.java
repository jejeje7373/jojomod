package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverAttachments;
import net.minecraft.server.level.ServerPlayer;

public final class StatTutorial {
   private StatTutorial() {
   }

   public static int state(ServerPlayer player) {
      return (Integer)player.getData(CloverAttachments.STAT_TUTORIAL);
   }

   public static void levelled(ServerPlayer player, PlayerStats stats) {
      set(player, StatTutorialRules.afterLevelUp(state(player), stats.spent(), stats.unspent(CloverStats.table())));
   }

   public static void spent(ServerPlayer player) {
      set(player, StatTutorialRules.afterSpend(state(player)));
   }

   public static void skip(ServerPlayer player) {
      set(player, StatTutorialRules.afterSkip(state(player)));
   }

   public static void reset(ServerPlayer player, int state) {
      set(player, state);
   }

   private static void set(ServerPlayer player, int state) {
      if (state != state(player)) {
         player.setData(CloverAttachments.STAT_TUTORIAL, state);
         BlockClover.LOGGER.debug("Stats: {} stat tutorial -> {}", player.getPlainTextName(), state);
      }
   }
}
