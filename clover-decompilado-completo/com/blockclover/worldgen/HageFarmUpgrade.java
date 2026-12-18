package com.blockclover.worldgen;

import net.minecraft.world.level.chunk.LevelChunk;

public final class HageFarmUpgrade {
   private HageFarmUpgrade() {
   }

   public static int apply(LevelChunk chunk) {
      return HageStampUpgrade.FARMING.apply(chunk);
   }
}
