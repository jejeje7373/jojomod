package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class HageWorld {
   public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, BlockClover.id("hage"));
   public static final int WEST = -1152;
   public static final int EAST = 3392;
   public static final int NORTH = -768;
   public static final int SOUTH = 768;
   public static final int FORMER_WEST = -768;
   public static final int FORMER_EAST = 768;
   public static final int MAP_WEST = -10226;
   public static final int MAP_EAST = 7204;
   public static final int MAP_NORTH = -9376;
   public static final int MAP_SOUTH = 12223;
   public static final double BORDER_CENTER_X = -1511.0;
   public static final double BORDER_CENTER_Z = 1423.5;
   public static final double BORDER_SIZE = Math.max(17430, 21599);
   public static final int SPAWN_X = HageLandmarks.CURRENT.spawn().getX();
   public static final int SPAWN_Y = HageLandmarks.CURRENT.spawn().getY();
   public static final int SPAWN_Z = HageLandmarks.CURRENT.spawn().getZ();
   public static final float SPAWN_YAW = -90.0F;
   public static final float SPAWN_PITCH = -24.0F;

   private HageWorld() {
   }

   public static boolean inRegion(int x, int z) {
      return x >= -1152 && x < 3392 && z >= -768 && z < 768;
   }

   public static boolean inEasternExtension(int x, int z) {
      return x >= 768 && inRegion(x, z);
   }
}
