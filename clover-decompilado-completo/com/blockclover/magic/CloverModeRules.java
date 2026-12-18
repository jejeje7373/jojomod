package com.blockclover.magic;

import net.minecraft.world.phys.Vec3;

public final class CloverModeRules {
   public static final int END_TICKS = 20;
   public static final double MAX_ORIGIN_DISTANCE = 8.0;

   private CloverModeRules() {
   }

   public static int endTicks(CloverMoveDef def) {
      double end = "mimosa_princess_healing_flower_robe".equals(def.id()) ? def.beat("end") : def.lastTick();
      return Math.max(20, (int)Math.ceil(end - def.mode().end()));
   }

   public static CloverModeRules.Refusal checkOn(boolean hasMode, boolean mainHand, boolean alive, boolean spectator, boolean casting, long now, long readyAt) {
      if (!hasMode) {
         return CloverModeRules.Refusal.NO_MODE;
      } else if (!mainHand) {
         return CloverModeRules.Refusal.NOT_MAIN_HAND;
      } else if (!alive) {
         return CloverModeRules.Refusal.NOT_ALIVE;
      } else if (spectator) {
         return CloverModeRules.Refusal.SPECTATOR;
      } else if (casting) {
         return CloverModeRules.Refusal.CASTING;
      } else {
         return now < readyAt ? CloverModeRules.Refusal.COOLDOWN : CloverModeRules.Refusal.NONE;
      }
   }

   public static CloverModeRules.Refusal checkOff(long modeTick, int hold, boolean ending) {
      if (ending) {
         return CloverModeRules.Refusal.ENDING;
      } else {
         return modeTick < hold ? CloverModeRules.Refusal.ACTIVATING : CloverModeRules.Refusal.NONE;
      }
   }

   public static boolean allowsHeldCast(boolean sameBookMode, long modeTick, int hold, boolean stillOn) {
      return sameBookMode && stillOn && modeTick >= hold;
   }

   public static int guardTicks(boolean on, int hold, int endTicks) {
      return Math.max(1, on ? hold : endTicks);
   }

   public static boolean over(long endTick, long now, int endTicks) {
      return endTick != Long.MAX_VALUE && now >= endTick + endTicks;
   }

   public static Vec3 clampOrigin(Vec3 entityPos, Vec3 origin) {
      return CloverCastRules.clampToRange(entityPos, origin, 8.0);
   }

   public static enum Refusal {
      NONE,
      NO_MODE,
      NOT_MAIN_HAND,
      NOT_ALIVE,
      SPECTATOR,
      CASTING,
      COOLDOWN,
      ACTIVATING,
      ENDING;
   }
}
