package com.jojo.mod.vampire;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.vampire.skill.impl.LaserSkill;
import java.lang.reflect.Method;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class VampireStunHandler {
   private static final String KEY_STUN_TICKS = "jojo.vampire_stun_ticks";
   private static final String KEY_HARD_LOCK_TICKS = "jojo.vampire_hard_stun_ticks";
   private static final String KEY_FORCED_KNOCKBACK_TICKS = "jojo.vampire_forced_knockback_ticks";
   private static final String KEY_FORCED_KNOCKBACK_X = "jojo.vampire_forced_knockback_x";
   private static final String KEY_FORCED_KNOCKBACK_Y = "jojo.vampire_forced_knockback_y";
   private static final String KEY_FORCED_KNOCKBACK_Z = "jojo.vampire_forced_knockback_z";
   private static final String KEY_MOB_ORIGINAL_NO_AI = "jojo.vampire_stun_original_no_ai";
   private static final String KEY_HAS_MOB_ORIGINAL_NO_AI = "jojo.vampire_stun_has_original_no_ai";
   private static final String KEY_SKELETON_BOW_RESET_PENDING = "jojo.vampire_skeleton_bow_reset_pending";
   private static final String KEY_SKELETON_SAVED_TARGET = "jojo.vampire_skeleton_saved_target";
   private static final String KEY_SKELETON_SAVED_TARGET_UUID = "jojo.vampire_skeleton_saved_target_uuid";
   private static Method skeletonReassessWeaponGoalMethod;
   private static boolean skeletonReassessWeaponGoalLookupDone;

   private VampireStunHandler() {
   }

   public static void stun(LivingEntity entity, int ticks) {
      stun(entity, ticks, 0, false);
   }

   public static void stun(LivingEntity entity, int ticks, int knockbackMotionTicks) {
      stun(entity, ticks, knockbackMotionTicks, false);
   }

   public static void hardStun(LivingEntity entity, int ticks) {
      stun(entity, ticks, 0, true);
   }

   public static void hardStun(LivingEntity entity, int ticks, int knockbackMotionTicks) {
      stun(entity, ticks, knockbackMotionTicks, true);
   }

   public static void stun(LivingEntity entity, int ticks, int knockbackMotionTicks, boolean hardLock) {
      if (entity != null && ticks > 0) {
         if (!LaserSkill.isSuperArmorActive(entity) && !TheWorldCombatRuntime.isTimeStopSuperArmor(entity)) {
            int current = getStunTicks(entity);
            entity.getPersistentData().putInt("jojo.vampire_stun_ticks", Math.max(current, ticks));
            if (hardLock) {
               int currentHard = Math.max(0, entity.getPersistentData().getInt("jojo.vampire_hard_stun_ticks"));
               entity.getPersistentData().putInt("jojo.vampire_hard_stun_ticks", Math.max(currentHard, ticks));
               captureMobNoAi(entity);
            }

            if (knockbackMotionTicks > 0) {
               entity.getPersistentData().putInt("jojo.vampire_forced_knockback_ticks", knockbackMotionTicks);
               entity.getPersistentData().remove("jojo.vampire_forced_knockback_x");
               entity.getPersistentData().remove("jojo.vampire_forced_knockback_y");
               entity.getPersistentData().remove("jojo.vampire_forced_knockback_z");
            } else {
               clearForcedKnockback(entity);
            }

            resetCurrentAttackOnce(entity, hardLock);
            forceActionLock(entity);
            if (entity instanceof ServerPlayer serverPlayer) {
               ModNetwork.sendVampireStunToPlayer(serverPlayer, ticks);
            }
         }
      }
   }

   public static void clear(LivingEntity entity) {
      if (entity != null) {
         entity.getPersistentData().remove("jojo.vampire_stun_ticks");
         entity.getPersistentData().remove("jojo.vampire_hard_stun_ticks");
         clearForcedKnockback(entity);
         restoreMobAiIfNeeded(entity);
         resumeSkeletonBowGoalIfNeeded(entity);
         if (entity instanceof ServerPlayer serverPlayer) {
            ModNetwork.sendVampireStunToPlayer(serverPlayer, 0);
         }
      }
   }

   public static int getStunTicks(LivingEntity entity) {
      return entity == null ? 0 : Math.max(0, entity.getPersistentData().getInt("jojo.vampire_stun_ticks"));
   }

   public static boolean isStunned(LivingEntity entity) {
      return getStunTicks(entity) > 0;
   }

   public static boolean isHardStunned(LivingEntity entity) {
      return entity != null && Math.max(0, entity.getPersistentData().getInt("jojo.vampire_hard_stun_ticks")) > 0;
   }

   public static void tickStun(LivingEntity entity) {
      int ticks = getStunTicks(entity);
      if (ticks <= 0) {
         entity.getPersistentData().remove("jojo.vampire_hard_stun_ticks");
         clearForcedKnockback(entity);
         restoreMobAiIfNeeded(entity);
         resumeSkeletonBowGoalIfNeeded(entity);
      } else {
         int hardTicks = Math.max(0, entity.getPersistentData().getInt("jojo.vampire_hard_stun_ticks"));
         if (hardTicks > 0) {
            entity.getPersistentData().putInt("jojo.vampire_hard_stun_ticks", hardTicks - 1);
         }

         entity.getPersistentData().putInt("jojo.vampire_stun_ticks", ticks - 1);
         forceActionLock(entity);
         applyStunMotionLock(entity);
         if (ticks - 1 <= 0) {
            clear(entity);
         }
      }
   }

   private static void resetCurrentAttackOnce(LivingEntity entity, boolean hardLock) {
      if (entity instanceof Player player) {
         entity.stopUsingItem();
         player.setSprinting(false);
         if (player instanceof ServerPlayer serverPlayer) {
            VampireCombatHandler.cancelPendingPunch(serverPlayer);
            VampireData.setAttackCooldown(serverPlayer, Math.max(VampireData.getAttackCooldown(serverPlayer), 2));
         }
      } else {
         if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            if (hardLock) {
               entity.stopUsingItem();
            } else if (entity instanceof AbstractSkeleton skeleton) {
               beginSkeletonBowLock(skeleton);
            }

            if (hardLock) {
               captureMobNoAi(entity);
               mob.setTarget(null);
               mob.setAggressive(false);
               mob.setNoAi(true);
            }
         }
      }
   }

   private static void forceActionLock(LivingEntity entity) {
      boolean hardLock = isHardStunned(entity);
      if (entity instanceof Player player) {
         player.setSprinting(false);
         if (player instanceof ServerPlayer serverPlayer) {
            VampireCombatHandler.cancelPendingPunch(serverPlayer);
            VampireData.setAttackCooldown(serverPlayer, Math.max(VampireData.getAttackCooldown(serverPlayer), 1));
         }
      } else {
         if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            if (hardLock) {
               entity.stopUsingItem();
               captureMobNoAi(entity);
               mob.setTarget(null);
               mob.setAggressive(false);
               mob.setNoAi(true);
            } else if (mob instanceof AbstractSkeleton skeleton) {
               maintainSkeletonBowLock(skeleton);
            }
         }
      }
   }

   private static void applyStunMotionLock(LivingEntity entity) {
      int knockbackMotionTicks = Math.max(0, entity.getPersistentData().getInt("jojo.vampire_forced_knockback_ticks"));
      if (knockbackMotionTicks > 0) {
         entity.getPersistentData().putInt("jojo.vampire_forced_knockback_ticks", knockbackMotionTicks - 1);
         entity.hasImpulse = true;
         entity.hurtMarked = true;
         syncEntityMotion(entity);
      } else {
         clearForcedKnockback(entity);
         if (isHardStunned(entity)) {
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hasImpulse = true;
            entity.hurtMarked = true;
            syncEntityMotion(entity);
         } else {
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, Math.min(0.0, motion.y), 0.0);
            entity.hasImpulse = true;
            entity.hurtMarked = true;
            syncEntityMotion(entity);
         }
      }
   }

   private static void beginSkeletonBowLock(AbstractSkeleton skeleton) {
      if (skeleton != null) {
         if (!skeleton.getPersistentData().getBoolean("jojo.vampire_skeleton_bow_reset_pending")) {
            LivingEntity target = skeleton.getTarget();
            if (target != null && target.isAlive()) {
               skeleton.getPersistentData().putBoolean("jojo.vampire_skeleton_saved_target", true);
               skeleton.getPersistentData().putUUID("jojo.vampire_skeleton_saved_target_uuid", target.getUUID());
            }

            skeleton.getPersistentData().putBoolean("jojo.vampire_skeleton_bow_reset_pending", true);
         }

         resetSkeletonBowNow(skeleton);
      }
   }

   private static void maintainSkeletonBowLock(AbstractSkeleton skeleton) {
      if (skeleton != null) {
         if (skeleton.getPersistentData().getBoolean("jojo.vampire_skeleton_bow_reset_pending")) {
            resetSkeletonBowNow(skeleton);
         }
      }
   }

   private static void resetSkeletonBowNow(AbstractSkeleton skeleton) {
      skeleton.getNavigation().stop();
      skeleton.setTarget(null);
      skeleton.stopUsingItem();
   }

   private static void resumeSkeletonBowGoalIfNeeded(LivingEntity entity) {
      if (entity instanceof AbstractSkeleton skeleton) {
         if (entity.getPersistentData().getBoolean("jojo.vampire_skeleton_bow_reset_pending")) {
            entity.getPersistentData().remove("jojo.vampire_skeleton_bow_reset_pending");
            LivingEntity restoredTarget = getSavedSkeletonTarget(skeleton);
            entity.getPersistentData().remove("jojo.vampire_skeleton_saved_target");
            entity.getPersistentData().remove("jojo.vampire_skeleton_saved_target_uuid");
            skeleton.stopUsingItem();
            invokeSkeletonReassessWeaponGoal(skeleton);
            if (restoredTarget != null && restoredTarget.isAlive()) {
               skeleton.setTarget(restoredTarget);
            }

            invokeSkeletonReassessWeaponGoal(skeleton);
         }
      }
   }

   private static void invokeSkeletonReassessWeaponGoal(AbstractSkeleton skeleton) {
      if (skeleton != null) {
         try {
            if (!skeletonReassessWeaponGoalLookupDone) {
               skeletonReassessWeaponGoalLookupDone = true;

               try {
                  skeletonReassessWeaponGoalMethod = AbstractSkeleton.class.getDeclaredMethod("reassessWeaponGoal");
                  skeletonReassessWeaponGoalMethod.setAccessible(true);
               } catch (NoSuchMethodException var2) {
                  skeletonReassessWeaponGoalMethod = null;
               }
            }

            if (skeletonReassessWeaponGoalMethod != null) {
               skeletonReassessWeaponGoalMethod.invoke(skeleton);
            }
         } catch (Throwable var3) {
         }
      }
   }

   private static LivingEntity getSavedSkeletonTarget(AbstractSkeleton skeleton) {
      if (skeleton != null && skeleton.getPersistentData().getBoolean("jojo.vampire_skeleton_saved_target")) {
         if (skeleton.level() instanceof ServerLevel serverLevel) {
            try {
               if (serverLevel.getEntity(skeleton.getPersistentData().getUUID("jojo.vampire_skeleton_saved_target_uuid")) instanceof LivingEntity living
                  && living.isAlive()) {
                  return living;
               }
            } catch (IllegalArgumentException var4) {
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static void captureMobNoAi(LivingEntity entity) {
      if (entity instanceof Mob mob) {
         if (!entity.getPersistentData().getBoolean("jojo.vampire_stun_has_original_no_ai")) {
            entity.getPersistentData().putBoolean("jojo.vampire_stun_has_original_no_ai", true);
            entity.getPersistentData().putBoolean("jojo.vampire_stun_original_no_ai", mob.isNoAi());
         }
      }
   }

   private static void restoreMobAiIfNeeded(LivingEntity entity) {
      if (entity instanceof Mob mob) {
         boolean hasSavedState = entity.getPersistentData().getBoolean("jojo.vampire_stun_has_original_no_ai")
            || entity.getPersistentData().contains("jojo.vampire_stun_original_no_ai");
         if (hasSavedState) {
            boolean originalNoAi = entity.getPersistentData().getBoolean("jojo.vampire_stun_original_no_ai");
            mob.setNoAi(originalNoAi);
            entity.getPersistentData().remove("jojo.vampire_stun_has_original_no_ai");
            entity.getPersistentData().remove("jojo.vampire_stun_original_no_ai");
         }
      }
   }

   private static void clearForcedKnockback(LivingEntity entity) {
      entity.getPersistentData().remove("jojo.vampire_forced_knockback_ticks");
      entity.getPersistentData().remove("jojo.vampire_forced_knockback_x");
      entity.getPersistentData().remove("jojo.vampire_forced_knockback_y");
      entity.getPersistentData().remove("jojo.vampire_forced_knockback_z");
   }

   private static void syncEntityMotion(LivingEntity entity) {
      entity.hasImpulse = true;
      entity.hurtMarked = true;
      if (entity.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(entity, new ClientboundSetEntityMotionPacket(entity));
      }

      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
      }
   }
}
