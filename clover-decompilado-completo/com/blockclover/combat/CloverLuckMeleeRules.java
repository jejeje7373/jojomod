package com.blockclover.combat;

import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMeleeTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverLuckMeleeRules {
   public static final double MAX_ORIGIN_CONVERGENCE = 0.45;
   public static final double ENDPOINT_SYNC_TOLERANCE = 0.08;
   public static final double BOOTS_KICK_CLEARANCE = 1.25;
   public static final double BOOTS_KICK_HEIGHT = 1.8;
   private static final double STANDARD_HALF_WIDTH = 0.3;

   private CloverLuckMeleeRules() {
   }

   public static double smoothstep(double u) {
      double x = Math.clamp(u, 0.0, 1.0);
      return x * x * (3.0 - 2.0 * x);
   }

   public static double rootTravelFraction(double ageTicks, int totalTicks) {
      return totalTicks <= 0 ? 1.0 : smoothstep(ageTicks / totalTicks);
   }

   public static double rootTravelDelta(int tickIndex, int totalTicks, double rootTravel) {
      return rootTravel > 0.0 && totalTicks > 0 && tickIndex >= 0 && tickIndex < totalTicks
         ? rootTravel * (rootTravelFraction(tickIndex + 1, totalTicks) - rootTravelFraction(tickIndex, totalTicks))
         : 0.0;
   }

   public static double subTickMoveAlpha(int prevMovedTicks, int totalMoveTicks, double partialTick) {
      double p = Math.clamp(partialTick, 0.0, 1.0);
      if (totalMoveTicks > 0 && prevMovedTicks >= 0 && prevMovedTicks < totalMoveTicks) {
         double f0 = rootTravelFraction(prevMovedTicks, totalMoveTicks);
         double f1 = rootTravelFraction(prevMovedTicks + 1, totalMoveTicks);
         double span = f1 - f0;
         if (span <= 1.0E-8) {
            return p;
         } else {
            double fNow = rootTravelFraction(prevMovedTicks + p, totalMoveTicks);
            return Math.clamp((fNow - f0) / span, 0.0, 1.0);
         }
      } else {
         return p;
      }
   }

   public static double blendSpanTicks(double configuredTicks, int hitTicks) {
      double maxBeforeHit = Math.max(0.5, hitTicks - 0.5);
      return Math.min(Math.max(0.5, configuredTicks), maxBeforeHit);
   }

   public static double bootsDirectionalMultiplier(boolean boots, boolean blocked, double strafe, double forward, double strafeBackBonus) {
      if (boots && !blocked && strafeBackBonus > 0.0) {
         double len = Math.hypot(strafe, forward);
         if (len < 1.0E-4) {
            return 1.0;
         } else {
            double forwardDot = forward / len;
            if (forwardDot >= 0.9999) {
               return 1.0;
            } else {
               double weight = forwardDot <= 0.0 ? 1.0 : smoothstep(1.0 - forwardDot);
               return 1.0 + strafeBackBonus * weight;
            }
         }
      } else {
         return 1.0;
      }
   }

   @Nullable
   public static CloverLuckKit.ComboStep stepDef(int form, int step) {
      List<CloverLuckKit.ComboStep> list = switch (form) {
         case 1 -> CloverLuckKit.DATA.combos().gloves();
         case 2 -> CloverLuckKit.DATA.combos().boots();
         case 3 -> CloverLuckKit.DATA.combos().both();
         case 4 -> List.of(CloverLuckKit.DATA.combos().sprint());
         default -> List.of();
      };
      return step >= 0 && step < list.size() ? list.get(step) : null;
   }

   public static Vec3 limitStep(Player actor, int stepIndex, float yaw, int targetId, Vec3 step, Predicate<LivingEntity> enemyFilter) {
      if (step.horizontalDistanceSqr() <= 1.0E-10) {
         return Vec3.ZERO;
      } else {
         double gap = MeleeFooting.fistGap(Math.clamp((long)stepIndex, 0, 3)) * actor.getScale();
         if (targetId >= 0) {
            Entity target = CloverMeleeTarget.continueTarget(actor, targetId, false);
            if (target != null) {
               return MeleeFooting.limit(actor.getBoundingBox(), target.getBoundingBox(), step, gap);
            }
         }

         AABB ahead = actor.getBoundingBox().expandTowards(step).inflate(1.2, 0.5, 1.2);
         Vec3 limited = step;

         for (LivingEntity cand : actor.level().getEntitiesOfClass(LivingEntity.class, ahead, enemyFilter)) {
            if (CombatRules.faces(yaw, cand.getX() - actor.getX(), cand.getZ() - actor.getZ(), 85.0)) {
               limited = MeleeFooting.limit(actor.getBoundingBox(), cand.getBoundingBox(), limited, gap);
            }
         }

         return limited;
      }
   }

   public static CloverLuckMeleeRules.BootsKickResult bootsKickTravel(
      double actorX,
      double actorY,
      double actorZ,
      double dirX,
      double dirZ,
      double requested,
      double actorScale,
      List<CloverLuckMeleeRules.KickBlocker> blockers
   ) {
      double req = Math.max(0.0, requested);
      if (!(req <= 1.0E-10) && blockers != null && !blockers.isEmpty()) {
         double scale = Math.max(0.1, actorScale);
         double baseClearance = 1.25 * scale;
         double maxDy = 1.8 * scale;
         double stdHalf = 0.3 * scale;
         double travel = req;

         for (CloverLuckMeleeRules.KickBlocker other : blockers) {
            if (!(Math.abs(other.y() - actorY) >= maxDy)) {
               double clearance = baseClearance + Math.max(0.0, other.halfWidth() - stdHalf);
               double dx = other.x() - actorX;
               double dz = other.z() - actorZ;
               double ahead = dx * dirX + dz * dirZ;
               double side = dx * dirZ - dz * dirX;
               if (!(ahead <= 0.0) && !(Math.abs(side) >= clearance)) {
                  double entry = ahead - Math.sqrt(clearance * clearance - side * side);
                  travel = Math.min(travel, Math.max(0.0, entry));
               }
            }
         }

         return new CloverLuckMeleeRules.BootsKickResult(travel, Math.max(0.0, req - travel));
      } else {
         return new CloverLuckMeleeRules.BootsKickResult(req, 0.0);
      }
   }

   public static CloverLuckMeleeRules.BootsKickResult limitBootsKickStep(Player actor, Vec3 forward, double requested, Predicate<LivingEntity> enemyFilter) {
      double req = Math.max(0.0, requested);
      double fLen = Math.hypot(forward.x, forward.z);
      if (!(req <= 1.0E-10) && !(fLen <= 1.0E-7)) {
         double dirX = forward.x / fLen;
         double dirZ = forward.z / fLen;
         double scale = Math.max(0.1, (double)actor.getScale());
         double pad = 1.25 * scale + 1.5;
         AABB search = actor.getBoundingBox().expandTowards(dirX * req, 0.0, dirZ * req).inflate(pad, 1.8 * scale, pad);
         List<LivingEntity> enemies = actor.level().getEntitiesOfClass(LivingEntity.class, search, enemyFilter);
         if (enemies.isEmpty()) {
            return new CloverLuckMeleeRules.BootsKickResult(req, 0.0);
         } else {
            List<CloverLuckMeleeRules.KickBlocker> blockers = new ArrayList<>(enemies.size());

            for (LivingEntity e : enemies) {
               blockers.add(new CloverLuckMeleeRules.KickBlocker(e.getX(), e.getY(), e.getZ(), e.getBbWidth() * 0.5));
            }

            return bootsKickTravel(actor.getX(), actor.getY(), actor.getZ(), dirX, dirZ, req, scale, blockers);
         }
      } else {
         return new CloverLuckMeleeRules.BootsKickResult(0.0, 0.0);
      }
   }

   public record BootsKickResult(double travel, double heldTravel) {
   }

   public record KickBlocker(double x, double y, double z, double halfWidth) {
   }
}
