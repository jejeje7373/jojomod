package com.blockclover.worldevent;

import net.minecraft.world.phys.Vec3;

public final class WitchFlightSyncRules {
   private WitchFlightSyncRules() {
   }

   public static boolean suppressHeadAndMotion(boolean witchMounted) {
      return witchMounted;
   }

   public static float headRotForSync(boolean witchMounted, float actualHeadRot, byte lastSentHeadRot) {
      return !witchMounted ? actualHeadRot : (lastSentHeadRot + 0.5F) * 360.0F / 256.0F;
   }

   public static Vec3 movementForSync(boolean witchMounted, Vec3 actualMovement, Vec3 lastSentMovement) {
      return witchMounted ? lastSentMovement : actualMovement;
   }

   public static boolean shouldSendHurtMotion(boolean witchMounted, boolean hurtMarked) {
      return !witchMounted && hurtMarked;
   }
}
