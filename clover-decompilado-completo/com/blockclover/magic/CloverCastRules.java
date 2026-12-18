package com.blockclover.magic;

import com.blockclover.combat.CombatTable;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverCastRules {
   public static final double AIM_RANGE = 16.0;
   public static final double GROUND_DEPTH = 24.0;
   public static final int MAX_CAST_TICKS = 1200;
   public static final int MAX_START_LEAD = 40;
   public static final float NPC_TURN = 18.0F;

   private CloverCastRules() {
   }

   public static CloverCastRules.Refusal check(boolean hasMove, boolean mainHand, boolean alive, boolean spectator, long now, long readyAt) {
      if (!hasMove) {
         return CloverCastRules.Refusal.NO_MOVE;
      } else if (!mainHand) {
         return CloverCastRules.Refusal.NOT_MAIN_HAND;
      } else if (!alive) {
         return CloverCastRules.Refusal.NOT_ALIVE;
      } else if (spectator) {
         return CloverCastRules.Refusal.SPECTATOR;
      } else {
         return now < readyAt ? CloverCastRules.Refusal.COOLDOWN : CloverCastRules.Refusal.NONE;
      }
   }

   public static double manaCost(double base, double multiplier) {
      return Math.max(0.0, base * multiplier);
   }

   public static CloverCastRules.Refusal checkMana(double cost, boolean exhausted, double mana) {
      return cost <= 0.0
         ? CloverCastRules.Refusal.NONE
         : (exhausted ? CloverCastRules.Refusal.EXHAUSTED : (mana == 0.0 ? CloverCastRules.Refusal.NO_MANA : CloverCastRules.Refusal.NONE));
   }

   public static CloverCastRules.Refusal checkNpc(boolean hasMove, boolean alive, long now, long busyUntil) {
      return check(hasMove, true, alive, false, now, busyUntil);
   }

   public static int cooldownTicks(CloverGrimoires.Move move) {
      return Math.max(1, Math.max(move.endTick(), CombatTable.get().cooldown(move.id())));
   }

   public static float useCooldownSeconds(int ticks) {
      return (ticks + 0.5F) / 20.0F;
   }

   public static Vec3 lookVector(float yawDegrees, float pitchDegrees) {
      double yaw = Math.toRadians(yawDegrees);
      double pitch = Math.toRadians(pitchDegrees);
      double horizontal = Math.cos(pitch);
      return new Vec3(-Math.sin(yaw) * horizontal, -Math.sin(pitch), Math.cos(yaw) * horizontal);
   }

   public static Vec3 aimEnd(Vec3 eye, Vec3 look) {
      return eye.add(look.normalize().scale(16.0));
   }

   public static Vec3 pickAim(Vec3 eye, Vec3 look, @Nullable Vec3 blockHit, @Nullable Vec3 entityHit) {
      Vec3 best = null;
      double bestSqr = 256.0;

      for (Vec3 hit : new Vec3[]{blockHit, entityHit}) {
         if (hit != null && finite(hit)) {
            double d = eye.distanceToSqr(hit);
            if (d <= bestSqr) {
               best = hit;
               bestSqr = d;
            }
         }
      }

      return best != null ? best : aimEnd(eye, look);
   }

   public static double groundY(double aimY, double hitY, boolean hitSolid) {
      return hitSolid && Double.isFinite(hitY) && !(hitY > aimY + 1.0E-6) && !(hitY < aimY - 24.0) ? hitY : aimY;
   }

   public static Vec3 clampToRange(Vec3 origin, Vec3 point, double range) {
      Vec3 d = point.subtract(origin);
      double len = d.length();
      return len <= range ? point : origin.add(d.scale(range / len));
   }

   public static boolean aimLocked(double castTick, int launchTick) {
      return castTick >= launchTick;
   }

   public static boolean startTickPlayable(long startTick, long now, int lastTick) {
      return startTick <= now + 40L && now - startTick <= Math.min(lastTick, 1200);
   }

   public static boolean finite(Vec3 v) {
      return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
   }

   public static double finiteOr(double value, double fallback) {
      return Double.isFinite(value) ? value : fallback;
   }

   public static enum Refusal {
      NONE,
      NO_MOVE,
      NOT_MAIN_HAND,
      NOT_ALIVE,
      SPECTATOR,
      COOLDOWN,
      EXHAUSTED,
      NO_MANA;
   }
}
