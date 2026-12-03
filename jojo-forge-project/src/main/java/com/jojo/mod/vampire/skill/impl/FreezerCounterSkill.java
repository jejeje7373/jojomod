package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.skill.VampireFrozenState;
import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillContext;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public final class FreezerCounterSkill implements VampireSkill {
   private static final int READY_WINDOW_TICKS = 45;
   private static final int TRIGGER_ANIMATION_LOCK_TICKS = 40;
   private static final int MAX_ACTIVE_TICKS = 85;
   private static final int COOLDOWN_TICKS = 200;
   private static final int FROZEN_TICKS = 320;
   private static final int FREEZER_HAND_EFFECT_TICKS = 40;
   private static final int FREEZER_FREEZE_VISUAL_DELAY_TICKS = 16;
   private static final int SUCCESS_DIRECT_FACE_HOLD_TICKS = 2;
   private static final int SUCCESS_LEFT_SNAP_TICKS = 10;
   private static final float SUCCESS_LEFT_SNAP_DEGREES = 60.0F;
   private static final double MAX_COUNTER_DISTANCE_SQR = 22.5625;
   private final Map<UUID, Long> triggeredEndTickByPlayer = new HashMap<>();
   private final Map<UUID, FreezerCounterSkill.OwnerMotionLock> ownerLocks = new HashMap<>();

   @Override
   public VampireSkillSlot slot() {
      return VampireSkillSlot.SKILL_2;
   }

   @Override
   public int cooldownTicks() {
      return 200;
   }

   @Override
   public int activeTicks() {
      return 85;
   }

   @Override
   public int inputLockTicks() {
      return 45;
   }

   @Override
   public boolean blocksInputWhileActive(VampireSkillContext context) {
      return true;
   }

   @Override
   public void start(VampireSkillContext context) {
      ServerPlayer player = context.player();
      UUID playerId = player.getUUID();
      this.triggeredEndTickByPlayer.remove(playerId);
      this.ownerLocks.put(playerId, FreezerCounterSkill.OwnerMotionLock.capturePositionOnly(player));
      zeroOwnerMotion(player);
      VampireCombatHandler.cancelPendingPunch(player);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_freezer_ready");
      ModNetwork.sendVampireCounterReadyEffectToTracking(player, 45);
      VampireFrozenState.applyFreezerVisualOutline(player);
   }

   @Override
   public boolean onOwnerAttack(VampireSkillContext context, LivingAttackEvent event) {
      ServerPlayer player = context.player();
      if (this.isAlreadyTriggered(player)) {
         cancelAttackStage(event, player);
         return true;
      } else {
         LivingEntity attacker = resolveMeleeAttacker(player, event.getSource());
         if (attacker == null) {
            return false;
         } else {
            cancelAttackStage(event, player);
            this.triggerCounter(context, attacker);
            return true;
         }
      }
   }

   @Override
   public boolean onOwnerHurt(VampireSkillContext context, LivingHurtEvent event) {
      ServerPlayer player = context.player();
      if (this.isAlreadyTriggered(player)) {
         cancelHurtStage(event, player);
         return true;
      } else {
         LivingEntity attacker = resolveMeleeAttacker(player, event.getSource());
         if (attacker == null) {
            return false;
         } else {
            cancelHurtStage(event, player);
            this.triggerCounter(context, attacker);
            return true;
         }
      }
   }

   @Override
   public void tick(VampireSkillContext context, int elapsedTicks) {
      ServerPlayer player = context.player();
      FreezerCounterSkill.OwnerMotionLock lock = this.ownerLocks.get(player.getUUID());
      if (lock != null) {
         lock.apply(player);
      }
   }

   @Override
   public boolean isFinished(VampireSkillContext context, int elapsedTicks) {
      Long triggeredEndTick = this.triggeredEndTickByPlayer.get(context.player().getUUID());
      return triggeredEndTick != null ? context.gameTime() >= triggeredEndTick : elapsedTicks >= 45;
   }

   @Override
   public void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
      ServerPlayer player = context.player();
      this.triggeredEndTickByPlayer.remove(player.getUUID());
      this.ownerLocks.remove(player.getUUID());
      zeroOwnerMotion(player);
      ModNetwork.sendVampireCounterReadyEffectToTracking(player, 0);
      ModNetwork.sendVampireFreezerPoseLockToTracking(player, 0, 0.0F, 0.0F);
      VampireFrozenState.restoreFreezerVisualOutline(player);
   }

   private boolean isAlreadyTriggered(ServerPlayer player) {
      return player != null && this.triggeredEndTickByPlayer.containsKey(player.getUUID());
   }

   private void triggerCounter(VampireSkillContext context, LivingEntity attacker) {
      ServerPlayer player = context.player();
      UUID playerId = player.getUUID();
      ModNetwork.sendVampireCounterReadyEffectToTracking(player, 0);
      VampireFrozenState.restoreFreezerVisualOutline(player);
      resetOwnerDamageReaction(player);
      FreezerCounterSkill.SweepFacing facing = computeDirectThenLeftSnap(player, attacker);
      applyServerBodyFaceOnly(player, facing.directYaw(), facing.pitch());
      this.ownerLocks.put(playerId, FreezerCounterSkill.OwnerMotionLock.capturePositionOnly(player));
      zeroOwnerMotion(player);
      VampireFrozenState.freeze(attacker, 320, true, 16);
      this.triggeredEndTickByPlayer.put(playerId, context.gameTime() + 40L);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_freezer");
      ModNetwork.sendVampireFreezerHandEffectToTracking(player, attacker, 40);
      ModNetwork.sendVampireFreezerPoseLockToTracking(player, 40, facing.directYaw(), facing.startYaw(), facing.endYaw(), facing.pitch(), 2, 10);
   }

   private static void cancelAttackStage(LivingAttackEvent event, ServerPlayer player) {
      if (event != null && event.isCancelable()) {
         event.setCanceled(true);
      }

      resetOwnerDamageReaction(player);
   }

   private static void cancelHurtStage(LivingHurtEvent event, ServerPlayer player) {
      if (event != null) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      }

      resetOwnerDamageReaction(player);
   }

   private static void resetOwnerDamageReaction(ServerPlayer player) {
      if (player != null) {
         player.hurtTime = 0;
         player.hurtDuration = 0;
         player.invulnerableTime = 0;
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         syncZeroMotion(player);
      }
   }

   private static LivingEntity resolveMeleeAttacker(ServerPlayer owner, DamageSource source) {
      if (owner != null && source != null) {
         if (source.getEntity() instanceof LivingEntity attacker) {
            if (attacker != owner
               && attacker.isAlive()
               && !attacker.isSpectator()
               && CombatTargetRules.canReceiveJojoAttack(owner, attacker)
               && !owner.isAlliedTo(attacker)) {
               if (owner.distanceToSqr(attacker) > 22.5625) {
                  return null;
               } else {
                  Entity direct = source.getDirectEntity();
                  return direct != null && direct != attacker ? null : attacker;
               }
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static FreezerCounterSkill.SweepFacing computeDirectThenLeftSnap(ServerPlayer player, LivingEntity target) {
      Vec3 delta = target.position().subtract(player.position());
      double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      if (horizontal < 1.0E-5) {
         float yaw = player.getYRot();
         return new FreezerCounterSkill.SweepFacing(yaw, yaw, wrapDegrees(yaw - 60.0F), 0.0F);
      } else {
         float directYaw = wrapDegrees((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
         float pitch = 0.0F;
         float endYaw = wrapDegrees(directYaw - 60.0F);
         return new FreezerCounterSkill.SweepFacing(directYaw, directYaw, endYaw, pitch);
      }
   }

   private static void applyServerBodyFaceOnly(ServerPlayer player, float yaw, float pitch) {
      if (player != null) {
         player.setYBodyRot(yaw);
         player.yBodyRotO = yaw;
         player.setYHeadRot(yaw);
         player.yHeadRotO = yaw;
      }
   }

   private static float wrapDegrees(float degrees) {
      float wrapped = degrees % 360.0F;
      if (wrapped >= 180.0F) {
         wrapped -= 360.0F;
      }

      if (wrapped < -180.0F) {
         wrapped += 360.0F;
      }

      return wrapped;
   }

   private static void zeroOwnerMotion(ServerPlayer player) {
      if (player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         syncZeroMotion(player);
      }
   }

   private static void syncZeroMotion(ServerPlayer player) {
      if (player != null) {
         if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.getChunkSource().broadcastAndSend(player, new ClientboundSetEntityMotionPacket(player));
         }

         player.connection.send(new ClientboundSetEntityMotionPacket(player));
      }
   }

   private static record OwnerMotionLock(double x, double y, double z) {
      private static FreezerCounterSkill.OwnerMotionLock capturePositionOnly(ServerPlayer player) {
         return new FreezerCounterSkill.OwnerMotionLock(player.getX(), player.getY(), player.getZ());
      }

      private void apply(ServerPlayer player) {
         if (player != null) {
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            player.hasImpulse = true;
            player.hurtMarked = true;
            player.setPos(this.x, this.y, this.z);
            FreezerCounterSkill.syncZeroMotion(player);
         }
      }
   }

   private static record SweepFacing(float directYaw, float startYaw, float endYaw, float pitch) {
   }
}
