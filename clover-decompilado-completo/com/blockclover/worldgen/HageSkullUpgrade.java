package com.blockclover.worldgen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;

public final class HageSkullUpgrade {
   private HageSkullUpgrade() {
   }

   public static void prepareLighting(CompoundTag tag) {
      HageLayoutUpgrade.SKULL_RELEASES.forEach(release -> release.prepareLighting(tag));
   }

   public static void repairDecoded(ServerLevel level, ProtoChunk chunk) {
      HageLayoutUpgrade.SKULL.repairDecoded(level, chunk);
   }

   public static int apply(LevelChunk chunk) {
      return HageLayoutUpgrade.SKULL.apply(chunk);
   }
}
