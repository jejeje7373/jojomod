package com.blockclover.config;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.CreateSpawnPosition;

public final class CloverWorldDefaults {
   private CloverWorldDefaults() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(CloverWorldDefaults::onWorldCreated);
   }

   private static void onWorldCreated(CreateSpawnPosition event) {
      if (event.getLevel() instanceof ServerLevel level && level.getServer().isDedicatedServer()) {
         level.getServer().getGameRules().set(GameRules.KEEP_INVENTORY, true, level.getServer());
      }
   }
}
