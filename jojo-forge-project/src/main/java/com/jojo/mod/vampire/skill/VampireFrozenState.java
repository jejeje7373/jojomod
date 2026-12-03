package com.jojo.mod.vampire.skill;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.vampire.VampireStunHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public final class VampireFrozenState {
   private static final String KEY_FROZEN_TICKS = "jojo.vampire_new_frozen_ticks";
   private static final String KEY_NEXT_DAMAGE_DOUBLE = "jojo.vampire_new_frozen_next_damage_double";
   private static final String KEY_SAVED_MOB_NO_AI = "jojo.vampire_new_frozen_saved_mob_no_ai";
   private static final String KEY_HAS_SAVED_MOB_NO_AI = "jojo.vampire_new_frozen_has_saved_mob_no_ai";
   private static final String KEY_VISUAL_DELAY_TICKS = "jojo.vampire_new_frozen_visual_delay_ticks";
   private static final String KEY_VISUAL_ACTIVE = "jojo.vampire_new_frozen_visual_active";
   private static final String KEY_LOCK_X = "jojo.vampire_new_frozen_lock_x";
   private static final String KEY_LOCK_Y = "jojo.vampire_new_frozen_lock_y";
   private static final String KEY_LOCK_Z = "jojo.vampire_new_frozen_lock_z";
   private static final String KEY_LOCK_YAW = "jojo.vampire_new_frozen_lock_yaw";
   private static final String KEY_LOCK_PITCH = "jojo.vampire_new_frozen_lock_pitch";
   private static final String KEY_LOCK_HEAD_YAW = "jojo.vampire_new_frozen_lock_head_yaw";
   private static final String KEY_LOCK_BODY_YAW = "jojo.vampire_new_frozen_lock_body_yaw";
   private static final String KEY_SAVED_NO_GRAVITY = "jojo.vampire_new_frozen_saved_no_gravity";
   private static final String KEY_HAS_SAVED_NO_GRAVITY = "jojo.vampire_new_frozen_has_saved_no_gravity";
   private static final String KEY_SAVED_GLOWING = "jojo.vampire_new_frozen_saved_glowing";
   private static final String KEY_HAS_SAVED_GLOWING = "jojo.vampire_new_frozen_has_saved_glowing";
   private static final String KEY_SAVED_TEAM_NAME = "jojo.vampire_new_frozen_saved_team_name";
   private static final String KEY_HAS_SAVED_TEAM = "jojo.vampire_new_frozen_has_saved_team";
   private static final String FREEZER_OUTLINE_TEAM = "jojo_freezer";

   private VampireFrozenState() {
   }

   public static void freeze(LivingEntity entity, int ticks, boolean doubleNextDamage) {
      freeze(entity, ticks, doubleNextDamage, 0);
   }

   public static void freeze(LivingEntity entity, int ticks, boolean doubleNextDamage, int visualDelayTicks) {
      if (entity != null && ticks > 0) {
         int current = getFrozenTicks(entity);
         if (current <= 0) {
            captureTimeStopLock(entity);
            captureMobAi(entity);
         }

         int frozenTicks = Math.max(current, ticks);
         entity.getPersistentData().putInt("jojo.vampire_new_frozen_ticks", frozenTicks);
         int delay = Math.max(0, visualDelayTicks);
         if (delay > 0) {
            entity.getPersistentData().putInt("jojo.vampire_new_frozen_visual_delay_ticks", delay);
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_visual_active", false);
         } else {
            entity.getPersistentData().remove("jojo.vampire_new_frozen_visual_delay_ticks");
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_visual_active", true);
            ModNetwork.sendVampireFrozenVisualToTracking(entity, frozenTicks, false);
         }

         if (doubleNextDamage) {
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_next_damage_double", true);
         }

         entity.stopUsingItem();
         entity.setNoGravity(true);
         entity.setDeltaMovement(Vec3.ZERO);
         entity.fallDistance = 0.0F;
         entity.hasImpulse = true;
         entity.hurtMarked = true;
         VampireStunHandler.hardStun(entity, frozenTicks);
         if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAggressive(false);
            mob.setNoAi(true);
         }

         forcePersonalTimeStopLock(entity);
      }
   }

   public static void tickFrozen(LivingEntity entity) {
      if (entity != null && !entity.level().isClientSide()) {
         if (entity.getPersistentData().contains("jojo.vampire_new_frozen_ticks")) {
            int ticks = getFrozenTicks(entity);
            if (ticks <= 0) {
               clear(entity, false);
            } else {
               entity.getPersistentData().putInt("jojo.vampire_new_frozen_ticks", ticks - 1);
               tickFrozenVisualDelay(entity, ticks - 1);
               forcePersonalTimeStopLock(entity);
               if (ticks - 1 <= 0) {
                  clear(entity, false);
               }
            }
         }
      }
   }

   public static boolean applyNextDamageMultiplier(LivingHurtEvent event) {
      if (event == null) {
         return false;
      } else {
         LivingEntity entity = event.getEntity();
         if (entity == null) {
            return false;
         } else if (!entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_next_damage_double")) {
            return false;
         } else if (event.getAmount() <= 0.0F) {
            return false;
         } else {
            entity.getPersistentData().remove("jojo.vampire_new_frozen_next_damage_double");
            event.setAmount(event.getAmount() * 2.0F);
            clear(entity, false);
            return true;
         }
      }
   }

   public static boolean isFrozen(LivingEntity entity) {
      return getFrozenTicks(entity) > 0;
   }

   public static int getFrozenTicks(LivingEntity entity) {
      return entity == null ? 0 : Math.max(0, entity.getPersistentData().getInt("jojo.vampire_new_frozen_ticks"));
   }

   public static boolean isVisualActive(LivingEntity entity) {
      return entity != null && isFrozen(entity) && entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_visual_active");
   }

   public static boolean underlyingNoGravity(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else {
         return entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_no_gravity")
            ? entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_saved_no_gravity")
            : entity.isNoGravity();
      }
   }

   public static boolean underlyingMobNoAi(LivingEntity entity) {
      if (entity instanceof Mob mob) {
         return entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_mob_no_ai")
            ? entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_saved_mob_no_ai")
            : mob.isNoAi();
      } else {
         return false;
      }
   }

   public static void applyFreezerVisualOutline(LivingEntity entity) {
      if (entity != null) {
         applyFrozenOutline(entity);
      }
   }

   public static void restoreFreezerVisualOutline(LivingEntity entity) {
      if (entity != null) {
         if (entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_glowing")
            || entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_team")) {
            restoreFrozenOutline(entity);
         }
      }
   }

   public static void clear(LivingEntity entity, boolean keepStun) {
      if (entity != null) {
         boolean hadFrozenTag = entity.getPersistentData().contains("jojo.vampire_new_frozen_ticks");
         boolean hadVisual = entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_visual_active");
         entity.getPersistentData().remove("jojo.vampire_new_frozen_ticks");
         entity.getPersistentData().remove("jojo.vampire_new_frozen_next_damage_double");
         entity.getPersistentData().remove("jojo.vampire_new_frozen_visual_delay_ticks");
         entity.getPersistentData().remove("jojo.vampire_new_frozen_visual_active");
         restoreGravity(entity);
         clearTimeStopLock(entity);
         restoreMobAi(entity);
         if (hadFrozenTag) {
            if (hadVisual) {
               ModNetwork.sendVampireFrozenVisualToTracking(entity, 0, true);
            }

            restoreFrozenOutline(entity);
         }

         if (!keepStun) {
            VampireStunHandler.clear(entity);
         }
      }
   }

   private static void tickFrozenVisualDelay(LivingEntity entity, int remainingFrozenTicks) {
      int delay = Math.max(0, entity.getPersistentData().getInt("jojo.vampire_new_frozen_visual_delay_ticks"));
      if (delay > 0 && !entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_visual_active")) {
         int nextDelay = delay - 1;
         if (nextDelay > 0) {
            entity.getPersistentData().putInt("jojo.vampire_new_frozen_visual_delay_ticks", nextDelay);
         } else {
            entity.getPersistentData().remove("jojo.vampire_new_frozen_visual_delay_ticks");
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_visual_active", true);
            ModNetwork.sendVampireFrozenVisualToTracking(entity, Math.max(1, remainingFrozenTicks), false);
         }
      }
   }

   private static void captureTimeStopLock(LivingEntity entity) {
      entity.getPersistentData().putDouble("jojo.vampire_new_frozen_lock_x", entity.getX());
      entity.getPersistentData().putDouble("jojo.vampire_new_frozen_lock_y", entity.getY());
      entity.getPersistentData().putDouble("jojo.vampire_new_frozen_lock_z", entity.getZ());
      entity.getPersistentData().putFloat("jojo.vampire_new_frozen_lock_yaw", entity.getYRot());
      entity.getPersistentData().putFloat("jojo.vampire_new_frozen_lock_pitch", entity.getXRot());
      entity.getPersistentData().putFloat("jojo.vampire_new_frozen_lock_head_yaw", entity.getYHeadRot());
      entity.getPersistentData().putFloat("jojo.vampire_new_frozen_lock_body_yaw", entity.yBodyRot);
      if (!entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_no_gravity")) {
         entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_has_saved_no_gravity", true);
         entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_saved_no_gravity", entity.isNoGravity());
      }
   }

   private static void captureMobAi(LivingEntity entity) {
      if (entity instanceof Mob mob) {
         if (!entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_mob_no_ai")) {
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_has_saved_mob_no_ai", true);
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_saved_mob_no_ai", mob.isNoAi());
         }
      }
   }

   private static void forcePersonalTimeStopLock(LivingEntity entity) {
      entity.stopUsingItem();
      entity.setDeltaMovement(Vec3.ZERO);
      entity.setNoGravity(true);
      entity.fallDistance = 0.0F;
      entity.invulnerableTime = Math.min(entity.invulnerableTime, 1);
      if (entity instanceof Mob mob) {
         captureMobAi(entity);
         mob.getNavigation().stop();
         mob.setTarget(null);
         mob.setAggressive(false);
         mob.setNoAi(true);
      }

      double x = entity.getPersistentData().getDouble("jojo.vampire_new_frozen_lock_x");
      double y = entity.getPersistentData().getDouble("jojo.vampire_new_frozen_lock_y");
      double z = entity.getPersistentData().getDouble("jojo.vampire_new_frozen_lock_z");
      float yaw = entity.getPersistentData().getFloat("jojo.vampire_new_frozen_lock_yaw");
      float pitch = entity.getPersistentData().getFloat("jojo.vampire_new_frozen_lock_pitch");
      float headYaw = entity.getPersistentData().getFloat("jojo.vampire_new_frozen_lock_head_yaw");
      float bodyYaw = entity.getPersistentData().getFloat("jojo.vampire_new_frozen_lock_body_yaw");
      entity.setYRot(yaw);
      entity.setXRot(pitch);
      entity.setYHeadRot(headYaw);
      entity.yHeadRotO = headYaw;
      entity.yBodyRot = bodyYaw;
      entity.yBodyRotO = bodyYaw;
      entity.setDeltaMovement(Vec3.ZERO);
      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.teleport(x, y, z, yaw, pitch);
      } else {
         entity.moveTo(x, y, z, yaw, pitch);
      }

      entity.hasImpulse = true;
      entity.hurtMarked = true;
      syncFrozenTransform(entity);
   }

   private static void restoreMobAi(LivingEntity entity) {
      if (entity instanceof Mob mob) {
         if (entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_mob_no_ai")) {
            boolean originalNoAi = entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_saved_mob_no_ai");
            mob.setNoAi(originalNoAi);
            entity.getPersistentData().remove("jojo.vampire_new_frozen_has_saved_mob_no_ai");
            entity.getPersistentData().remove("jojo.vampire_new_frozen_saved_mob_no_ai");
         }
      }
   }

   private static void restoreGravity(LivingEntity entity) {
      if (entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_no_gravity")) {
         boolean originalNoGravity = entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_saved_no_gravity");
         entity.setNoGravity(originalNoGravity);
         entity.getPersistentData().remove("jojo.vampire_new_frozen_has_saved_no_gravity");
         entity.getPersistentData().remove("jojo.vampire_new_frozen_saved_no_gravity");
      }
   }

   private static void clearTimeStopLock(LivingEntity entity) {
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_x");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_y");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_z");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_yaw");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_pitch");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_head_yaw");
      entity.getPersistentData().remove("jojo.vampire_new_frozen_lock_body_yaw");
   }

   private static void syncFrozenTransform(LivingEntity entity) {
      entity.hasImpulse = true;
      entity.hurtMarked = true;
      if (entity.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(entity, new ClientboundSetEntityMotionPacket(entity));
         serverLevel.getChunkSource().broadcastAndSend(entity, new ClientboundTeleportEntityPacket(entity));
      }

      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
         serverPlayer.connection.send(new ClientboundTeleportEntityPacket(entity));
      }
   }

   private static void applyFrozenOutline(LivingEntity entity) {
      if (!entity.level().isClientSide()) {
         if (!entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_glowing")) {
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_has_saved_glowing", true);
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_saved_glowing", entity.isCurrentlyGlowing());
         }

         if (!entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_team")) {
            Team team = entity.getTeam();
            entity.getPersistentData().putBoolean("jojo.vampire_new_frozen_has_saved_team", true);
            entity.getPersistentData().putString("jojo.vampire_new_frozen_saved_team_name", team == null ? "" : team.getName());
         }

         entity.setGlowingTag(true);
         Scoreboard scoreboard = entity.level().getScoreboard();
         PlayerTeam freezerTeam = scoreboard.getPlayerTeam("jojo_freezer");
         if (freezerTeam == null) {
            freezerTeam = scoreboard.addPlayerTeam("jojo_freezer");
            freezerTeam.setDisplayName(Component.literal("JOJO Freezer"));
            freezerTeam.setColor(ChatFormatting.AQUA);
         } else if (freezerTeam.getColor() != ChatFormatting.AQUA) {
            freezerTeam.setColor(ChatFormatting.AQUA);
         }

         String scoreboardName = entity.getScoreboardName();
         Team currentTeam = entity.getTeam();
         if (currentTeam == null || !"jojo_freezer".equals(currentTeam.getName())) {
            scoreboard.addPlayerToTeam(scoreboardName, freezerTeam);
         }
      }
   }

   private static void restoreFrozenOutline(LivingEntity entity) {
      if (!entity.level().isClientSide()) {
         boolean hasSavedGlowing = entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_glowing");
         boolean hasSavedTeam = entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_has_saved_team");
         if (hasSavedGlowing || hasSavedTeam) {
            if (hasSavedGlowing) {
               entity.setGlowingTag(entity.getPersistentData().getBoolean("jojo.vampire_new_frozen_saved_glowing"));
            } else {
               entity.setGlowingTag(false);
            }

            Scoreboard scoreboard = entity.level().getScoreboard();
            String scoreboardName = entity.getScoreboardName();
            Team currentTeam = entity.getTeam();
            if (currentTeam != null && "jojo_freezer".equals(currentTeam.getName())) {
               scoreboard.removePlayerFromTeam(scoreboardName);
            }

            if (hasSavedTeam) {
               String savedTeamName = entity.getPersistentData().getString("jojo.vampire_new_frozen_saved_team_name");
               if (!savedTeamName.isBlank() && !"jojo_freezer".equals(savedTeamName)) {
                  PlayerTeam savedTeam = scoreboard.getPlayerTeam(savedTeamName);
                  if (savedTeam != null) {
                     scoreboard.addPlayerToTeam(scoreboardName, savedTeam);
                  }
               }
            }

            entity.getPersistentData().remove("jojo.vampire_new_frozen_has_saved_glowing");
            entity.getPersistentData().remove("jojo.vampire_new_frozen_saved_glowing");
            entity.getPersistentData().remove("jojo.vampire_new_frozen_has_saved_team");
            entity.getPersistentData().remove("jojo.vampire_new_frozen_saved_team_name");
         }
      }
   }
}
