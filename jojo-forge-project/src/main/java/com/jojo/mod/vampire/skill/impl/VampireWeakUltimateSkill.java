package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.VampireStunHandler;
import com.jojo.mod.vampire.config.VampireWeakUltimateTuning;
import com.jojo.mod.vampire.skill.VampireFrozenState;
import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillContext;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public final class VampireWeakUltimateSkill implements VampireSkill {
   private static final int MAX_ACTIVE_TICKS = 488;
   private static final Map<UUID, VampireWeakUltimateSkill.WeakState> ACTIVE = new ConcurrentHashMap<>();
   private static final Map<UUID, UUID> CAPTURED_TARGETS = new ConcurrentHashMap<>();
   private static final Set<UUID> INTERNAL_DAMAGE_TARGETS = ConcurrentHashMap.newKeySet();
   private static final Set<UUID> INTERNAL_NONLETHAL_DAMAGE_TARGETS = ConcurrentHashMap.newKeySet();
   private static final Set<UUID> FINAL_ICE_SHATTER_DAMAGE_TARGETS = ConcurrentHashMap.newKeySet();
   private static final int COOLDOWN_TICKS = 1200;

   @Override
   public VampireSkillSlot slot() {
      return VampireSkillSlot.SKILL_5;
   }

   @Override
   public int cooldownTicks() {
      return 1200;
   }

   @Override
   public boolean cooldownStartsWhenSkillEnds() {
      return true;
   }

   @Override
   public int activeTicks() {
      return 488;
   }

   @Override
   public int inputLockTicks() {
      return 0;
   }

   @Override
   public boolean blocksInputWhileActive(VampireSkillContext context) {
      VampireWeakUltimateSkill.WeakState state = ACTIVE.get(context.player().getUUID());
      return state == null ? false : !state.capturedOnce || !state.ownerReleased;
   }

   @Override
   public void start(VampireSkillContext context) {
      ServerPlayer player = context.player();
      UUID ownerId = player.getUUID();
      VampireWeakUltimateSkill.WeakState stale = ACTIVE.remove(ownerId);
      if (stale != null) {
         releaseTarget(stale, false);
      }

      VampireCombatHandler.cancelPendingPunch(player);
      VampireWeakUltimateSkill.WeakState state = VampireWeakUltimateSkill.WeakState.beginRush(player);
      ACTIVE.put(ownerId, state);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_weak_ready");
   }

   @Override
   public void tick(VampireSkillContext context, int elapsedTicks) {
      ServerPlayer player = context.player();
      VampireWeakUltimateSkill.WeakState state = ACTIVE.get(player.getUUID());
      if (state != null) {
         if (!state.capturedOnce) {
            Vec3 rushForward = tickRush(context, state);
            findGrabTarget(player, rushForward).ifPresent(targetx -> captureTarget(context, targetx, state, elapsedTicks));
         } else if (!state.released) {
            LivingEntity target = state.target;
            int rawSequenceAge = Math.max(0, elapsedTicks - state.sequenceStartElapsed);
            int sequenceAge = rawSequenceAge + 1;
            updateOwnerPhase(context, state, rawSequenceAge, sequenceAge);
            if (state.targetDeathResolved) {
               if (!state.ownerReleased) {
                  state.applyOwnerLock(player, sequenceAge);
               }

               if (rawSequenceAge >= 420 && !state.released) {
                  releaseTarget(state, false);
               }
            } else {
               ensureCapturedTargetSurvival(target);
               if (!isCapturedTargetStillValid(player, target, state)) {
                  state.finishedEarly = true;
                  releaseTarget(state, false);
               } else {
                  CAPTURED_TARGETS.put(target.getUUID(), player.getUUID());
                  if (!state.ownerReleased) {
                     state.applyOwnerLock(player, sequenceAge);
                  }

                  state.applyTargetConstraint(sequenceAge);
                  if (!state.initialFreezeShown && sequenceAge >= 18) {
                     state.initialFreezeShown = true;
                     ModNetwork.sendVampireFreezerHandEffectToTracking(player, target, 18);
                     playAt(target, SoundEvents.POWDER_SNOW_PLACE, 1.0F, 0.72F);
                     state.applyTargetConstraint(sequenceAge);
                  }

                  if (!state.damage2_50Applied && sequenceAge >= 50) {
                     state.damage2_50Applied = true;
                     dealSequenceDamage(player, target, 4.0F, false, state.isVerticalMotionActive());
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 0.95F, 0.9F);
                  }

                  if (!state.initialIceShattered && sequenceAge >= 53) {
                     state.initialIceShattered = true;
                     state.applyTargetConstraint(sequenceAge);
                     playAt(target, SoundEvents.GLASS_BREAK, 1.25F, 1.14F);
                  }

                  if (!state.refreezeVisualShown && sequenceAge >= 65) {
                     state.refreezeVisualShown = true;
                     ModNetwork.sendVampireFreezerHandEffectToTracking(player, target, 18);
                     playAt(target, SoundEvents.POWDER_SNOW_PLACE, 1.0F, 0.7F);
                  }

                  if (!state.damage3_75Applied && sequenceAge >= 75) {
                     state.damage3_75Applied = true;
                     dealSequenceDamage(player, target, 4.0F, false, false);
                     state.startVerticalKnockback(0.55, false, sequenceAge);
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.88F);
                  }

                  while (state.nextPunchIndex < state.punchSchedule.length && sequenceAge >= state.punchSchedule[state.nextPunchIndex]) {
                     int punchIndex = state.nextPunchIndex++;
                     dealSequenceDamage(player, target, 0.8F, false, state.isVerticalMotionActive());
                     float pitch = 0.82F + (float)(punchIndex % 5) * 0.055F;
                     playAt(target, SoundEvents.PLAYER_ATTACK_WEAK, 0.5F, pitch);
                  }

                  if (!state.damage7_50Applied && sequenceAge >= 150) {
                     state.damage7_50Applied = true;
                     dealSequenceDamage(player, target, 4.5F, false, false);
                     state.startVerticalKnockback(0.62, false, sequenceAge);
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 1.08F, 0.82F);
                  }

                  if (!state.damage12_00Applied && sequenceAge >= 240) {
                     state.damage12_00Applied = true;
                     dealSequenceDamage(player, target, 5.0F, false, state.isVerticalMotionActive());
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 1.05F, 0.78F);
                  }

                  if (!state.damage12_58Applied && sequenceAge >= 252) {
                     state.damage12_58Applied = true;
                     dealSequenceDamage(player, target, 5.0F, false, state.isVerticalMotionActive());
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 1.1F, 0.74F);
                  }

                  if (!state.damage15_50Applied && sequenceAge >= 310) {
                     state.damage15_50Applied = true;
                     dealSequenceDamage(player, target, 8.0F, false, false);
                     state.startVerticalKnockback(0.78, true, sequenceAge);
                     playAt(target, SoundEvents.PLAYER_ATTACK_STRONG, 1.35F, 0.66F);
                  }

                  if (!state.visualIceShattered && sequenceAge >= 345) {
                     state.visualIceShattered = true;
                     dealFinalIceShatterTrueDamage(player, target, state);
                     playAt(target, SoundEvents.GLASS_BREAK, 1.85F, 0.74F);
                     playAt(target, SoundEvents.GENERIC_EXPLODE, 0.52F, 1.38F);
                  }

                  if (!state.ownerReleased) {
                     state.applyOwnerLock(player, sequenceAge);
                  }

                  state.applyTargetConstraint(sequenceAge);
                  if (rawSequenceAge >= 420 && !state.released) {
                     releaseTarget(state, false);
                  }
               }
            }
         }
      }
   }

   @Override
   public boolean isFinished(VampireSkillContext context, int elapsedTicks) {
      VampireWeakUltimateSkill.WeakState state = ACTIVE.get(context.player().getUUID());
      if (state == null || state.finishedEarly) {
         return true;
      } else {
         return !state.capturedOnce ? elapsedTicks >= 60 : elapsedTicks - state.sequenceStartElapsed >= 420;
      }
   }

   @Override
   public void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
      ServerPlayer player = context.player();
      VampireWeakUltimateSkill.WeakState state = ACTIVE.remove(player.getUUID());
      boolean hadCapturedTarget = state != null && state.capturedOnce;
      boolean ownerWasStillLocked = state != null && !state.ownerReleased;
      if (state != null) {
         releaseTarget(state, false);
      }

      if (hadCapturedTarget && ownerWasStillLocked) {
         zeroMotion(player);
      }

      player.setSprinting(false);
      VampireSkillRuntime.clearInputLock(player);
      ModNetwork.sendVampireWeakUltimateToTracking(player, null, 0, 0L);
      ModNetwork.sendVampireFreezerHandEffectToTracking(player, null, 0);
      if (player.isAlive()) {
         ModNetwork.sendPlayerAnimationToTracking(player, "idle");
      }
   }

   @Override
   public boolean onOwnerAttack(VampireSkillContext context, LivingAttackEvent event) {
      VampireWeakUltimateSkill.WeakState state = ACTIVE.get(context.player().getUUID());
      if (state != null && state.capturedOnce && !state.ownerReleased) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         resetDamageReaction(context.player());
         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean onOwnerHurt(VampireSkillContext context, LivingHurtEvent event) {
      VampireWeakUltimateSkill.WeakState state = ACTIVE.get(context.player().getUUID());
      if (state != null && state.capturedOnce && !state.ownerReleased) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
         resetDamageReaction(context.player());
         return true;
      } else {
         return false;
      }
   }

   public static boolean isCinematicActor(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else if (isCapturedTarget(entity)) {
         return true;
      } else {
         VampireWeakUltimateSkill.WeakState state = ACTIVE.get(entity.getUUID());
         return state != null && state.capturedOnce && !state.ownerReleased && !state.released && !state.finishedEarly;
      }
   }

   public static boolean isCapturedTarget(LivingEntity entity) {
      VampireWeakUltimateSkill.WeakState state = findActiveStateByTarget(entity);
      if (state == null) {
         if (entity != null) {
            CAPTURED_TARGETS.remove(entity.getUUID());
         }

         return false;
      } else {
         CAPTURED_TARGETS.put(entity.getUUID(), state.ownerId);
         return true;
      }
   }

   private static VampireWeakUltimateSkill.WeakState findActiveStateByTarget(LivingEntity entity) {
      if (entity == null) {
         return null;
      } else {
         UUID ownerId = CAPTURED_TARGETS.get(entity.getUUID());
         if (ownerId != null) {
            VampireWeakUltimateSkill.WeakState indexed = ACTIVE.get(ownerId);
            if (indexed != null
               && indexed.capturedOnce
               && !indexed.released
               && !indexed.finishedEarly
               && !indexed.targetDeathResolved
               && indexed.target == entity) {
               return indexed;
            }
         }

         for (VampireWeakUltimateSkill.WeakState candidate : ACTIVE.values()) {
            if (candidate != null
               && candidate.capturedOnce
               && !candidate.released
               && !candidate.finishedEarly
               && !candidate.targetDeathResolved
               && candidate.target == entity) {
               return candidate;
            }
         }

         return null;
      }
   }

   public static boolean shouldBlockIncomingDamage(LivingEntity entity) {
      if (entity == null || INTERNAL_DAMAGE_TARGETS.contains(entity.getUUID())) {
         return false;
      } else if (isCapturedTarget(entity)) {
         return true;
      } else {
         VampireWeakUltimateSkill.WeakState state = ACTIVE.get(entity.getUUID());
         return state != null && state.capturedOnce && !state.ownerReleased && !state.finishedEarly;
      }
   }

   public static boolean isInternalDamageTarget(LivingEntity entity) {
      return entity != null && INTERNAL_DAMAGE_TARGETS.contains(entity.getUUID());
   }

   public static boolean isInternalNonLethalDamageTarget(LivingEntity entity) {
      return entity != null && INTERNAL_NONLETHAL_DAMAGE_TARGETS.contains(entity.getUUID());
   }

   public static boolean shouldPreventCapturedTargetDeath(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else {
         VampireWeakUltimateSkill.WeakState state = findActiveStateByTarget(entity);
         return state != null && !state.finalIceShatterResolved && !state.targetDeathResolved && !FINAL_ICE_SHATTER_DAMAGE_TARGETS.contains(entity.getUUID());
      }
   }

   public static void ensureCapturedTargetSurvival(LivingEntity entity) {
      if (shouldPreventCapturedTargetDeath(entity)) {
         if (entity.getHealth() <= 0.0F || entity.deathTime > 0) {
            restoreNonLethalHealthAfterPreventedDeath(entity);
         }
      }
   }

   public static void restoreNonLethalHealthAfterPreventedDeath(LivingEntity entity) {
      if (entity != null) {
         entity.setHealth(1.0F);
         entity.deathTime = 0;
         entity.invulnerableTime = 0;
         entity.hurtTime = 0;
         entity.hurtDuration = 0;
         entity.fallDistance = 0.0F;
         entity.hasImpulse = true;
         entity.hurtMarked = true;
      }
   }

   public static boolean hasCapturedSequence(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         VampireWeakUltimateSkill.WeakState state = ACTIVE.get(player.getUUID());
         return state != null && state.capturedOnce && !state.released && !state.finishedEarly;
      }
   }

   private static void updateOwnerPhase(VampireSkillContext context, VampireWeakUltimateSkill.WeakState state, int rawSequenceAge, int sequenceAge) {
      ServerPlayer player = context.player();
      if (rawSequenceAge < 400) {
         if (!state.ownerReleased) {
            state.applyOwnerLock(player, sequenceAge);
         }
      } else if (!state.ownerReleased) {
         state.ownerReleased = true;
         VampireSkillRuntime.clearInputLock(player);
         VampireSkillRuntime.startDeferredCooldownNow(player, VampireSkillSlot.SKILL_5, 1200);
         if (player.isAlive()) {
            ModNetwork.sendPlayerAnimationToTracking(player, "idle");
         }
      }
   }

   private static Vec3 tickRush(VampireSkillContext context, VampireWeakUltimateSkill.WeakState state) {
      ServerPlayer player = context.player();
      Vec3 forward = ChargeSkill.applyChargeMovement(context);
      state.lockedYaw = yawFromDirection(forward, player.getYRot());
      AABB hitbox = player.getBoundingBox().expandTowards(forward.scale(2.15)).inflate(0.92, 1.05, 0.92);
      ModNetwork.sendVampireAttackHitboxDebugToTracking(player, hitbox, false);
      return forward;
   }

   private static Optional<LivingEntity> findGrabTarget(ServerPlayer player, Vec3 forward) {
      Vec3 origin = player.getEyePosition(1.0F).add(0.0, -0.48, 0.0);
      Vec3 end = origin.add(forward.scale(2.15));
      AABB hitbox = new AABB(origin, end).inflate(0.92, 1.05, 0.92);
      List<LivingEntity> candidates = new ArrayList<>(
         player.level().getEntitiesOfClass(LivingEntity.class, hitbox, target -> isValidGrabTarget(player, target) && target.getBoundingBox().intersects(hitbox))
      );
      candidates.removeIf(target -> {
         Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
         double forwardDistance = toTarget.dot(forward);
         Vec3 lateral = toTarget.subtract(forward.scale(forwardDistance));
         return forwardDistance < -0.15 || forwardDistance > 2.6 || lateral.lengthSqr() > 2.116;
      });
      return candidates.stream().min(Comparator.comparingDouble(target -> {
         Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
         double forwardDistance = Math.max(0.0, toTarget.dot(forward));
         Vec3 lateral = toTarget.subtract(forward.scale(forwardDistance));
         return lateral.lengthSqr() * 3.0 + forwardDistance * 0.18;
      }));
   }

   private static boolean isValidGrabTarget(ServerPlayer player, LivingEntity target) {
      if (target != null
         && target != player
         && target.isAlive()
         && !target.isRemoved()
         && !target.isSpectator()
         && CombatTargetRules.canReceiveJojoAttack(player, target)
         && !player.isAlliedTo(target)
         && !isCapturedTarget(target)
         && !BloodsuckingSkill.isGrabbed(target)
         && !BloodsuckingSkill.shouldBlockIncomingDamage(target)
         && !VampireFrozenState.isFrozen(target)
         && !VampireStunHandler.isStunned(target)
         && !LaserSkill.isSuperArmorActive(target)
         && !TheWorldCombatRuntime.isTimeStopSuperArmor(target)
         && (!(target instanceof Player busyPlayer) || !VampireSkillRuntime.isBusy(busyPlayer))
         && player.hasLineOfSight(target)) {
         if (target instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
         }

         return true;
      } else {
         return false;
      }
   }

   private static void captureTarget(VampireSkillContext context, LivingEntity target, VampireWeakUltimateSkill.WeakState state, int elapsedTicks) {
      ServerPlayer player = context.player();
      state.capturedOnce = true;
      state.sequenceStartElapsed = elapsedTicks;
      state.target = target;
      state.originalTargetNoGravity = target.isNoGravity();
      if (!VampireFrozenState.isFrozen(target)) {
         VampireFrozenState.restoreFreezerVisualOutline(target);
      }

      arrangeActorsForSequence(player, target, state);
      player.setSprinting(false);
      zeroMotion(player);
      CAPTURED_TARGETS.put(target.getUUID(), player.getUUID());
      state.randomSeed = createSequenceSeed(context, target);
      state.punchSchedule = VampireWeakUltimateTuning.buildPunchSchedule(state.randomSeed);
      VampireStunHandler.hardStun(target, 425);
      VampireSkillRuntime.extendInputLock(player, 402);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_weak");
      ModNetwork.sendVampireWeakUltimateToTracking(player, target, 421, state.randomSeed);
   }

   private static void arrangeActorsForSequence(ServerPlayer player, LivingEntity target, VampireWeakUltimateSkill.WeakState state) {
      player.stopRiding();
      target.stopRiding();
      player.setDeltaMovement(Vec3.ZERO);
      target.setDeltaMovement(Vec3.ZERO);
      Vec3 targetPosition = target.position();
      Vec3 targetToOwner = player.position().subtract(targetPosition).multiply(1.0, 0.0, 1.0);
      if (targetToOwner.lengthSqr() < 1.0E-6) {
         targetToOwner = state.forward().scale(-1.0);
      }

      if (targetToOwner.lengthSqr() < 1.0E-6) {
         targetToOwner = new Vec3(0.0, 0.0, -1.0);
      } else {
         targetToOwner = targetToOwner.normalize();
      }

      Vec3 desiredOwner = targetPosition.add(targetToOwner.scale(1.5));
      desiredOwner = new Vec3(desiredOwner.x, target.getY(), desiredOwner.z);
      Vec3 ownerDelta = desiredOwner.subtract(player.position());
      if (!player.level().noCollision(player, player.getBoundingBox().move(ownerDelta))) {
         desiredOwner = player.position();
      }

      float ownerYaw = yawToward(desiredOwner, targetPosition, state.lockedYaw);
      float targetYaw = yawToward(targetPosition, desiredOwner, target.getYRot());
      state.lockedYaw = ownerYaw;
      moveEntityPreservingView(player, desiredOwner);
      applyServerBodyFacing(player, ownerYaw);
      state.captureOwnerLock(player);
      moveEntityPreservingView(target, targetPosition);
      target.setYBodyRot(targetYaw);
      target.yBodyRotO = targetYaw;
      target.setYHeadRot(targetYaw);
      target.yHeadRotO = targetYaw;
      target.fallDistance = 0.0F;
      target.hasImpulse = true;
      target.hurtMarked = true;
      syncMotion(target);
      state.lockedTargetX = targetPosition.x;
      state.lockedTargetY = targetPosition.y;
      state.baseTargetY = targetPosition.y;
      state.lockedTargetZ = targetPosition.z;
      state.lockedTargetYaw = targetYaw;
   }

   private static boolean isCapturedTargetStillValid(ServerPlayer player, LivingEntity target, VampireWeakUltimateSkill.WeakState state) {
      return target != null
         && target == state.target
         && target.isAlive()
         && !target.isRemoved()
         && target.level() == player.level()
         && player.isAlive()
         && !player.isRemoved();
   }

   private static void dealFinalIceShatterTrueDamage(ServerPlayer owner, LivingEntity target, VampireWeakUltimateSkill.WeakState state) {
      if (owner != null && target != null && state != null && target.isAlive()) {
         UUID targetId = target.getUUID();
         state.finalIceShatterResolved = true;
         INTERNAL_DAMAGE_TARGETS.add(targetId);
         FINAL_ICE_SHATTER_DAMAGE_TARGETS.add(targetId);

         try {
            target.invulnerableTime = 0;
            target.hurtTime = 0;
            target.hurtDuration = 0;
            float healthAfter = Math.max(0.0F, target.getHealth() - 1.0F);
            target.setHealth(healthAfter);
            if (healthAfter <= 0.0F) {
               target.die(owner.damageSources().playerAttack(owner));
               state.targetDeathResolved = target.getHealth() <= 0.0F || !target.isAlive() || target.deathTime > 0;
               if (state.targetDeathResolved) {
                  detachTargetAfterFinalDeath(state);
               }
            } else {
               target.level().broadcastEntityEvent(target, (byte)2);
            }
         } finally {
            FINAL_ICE_SHATTER_DAMAGE_TARGETS.remove(targetId);
            INTERNAL_DAMAGE_TARGETS.remove(targetId);
            INTERNAL_NONLETHAL_DAMAGE_TARGETS.remove(targetId);
         }
      }
   }

   public static float capInternalNonLethalDamage(LivingEntity target, float requestedAmount) {
      if (target != null && !(requestedAmount <= 0.0F)) {
         float health = target.getHealth();
         return health > 1.0F ? Math.min(requestedAmount, Math.max(0.0F, health - 1.0F)) : Math.min(0.001F, Math.max(0.0F, health - 0.001F));
      } else {
         return 0.0F;
      }
   }

   private static float dealSequenceDamage(ServerPlayer owner, LivingEntity target, float amount, boolean lethal, boolean preserveVerticalMotion) {
      if (owner != null && target != null && !(amount <= 0.0F) && target.isAlive()) {
         float healthBefore = target.getHealth();
         boolean chipPhase = !lethal && healthBefore <= 1.0F;
         float appliedAmount = lethal ? amount : capInternalNonLethalDamage(target, amount);
         if (appliedAmount <= 0.0F) {
            return 0.0F;
         } else {
            Vec3 movementBefore = target.getDeltaMovement();
            UUID targetId = target.getUUID();
            INTERNAL_DAMAGE_TARGETS.add(targetId);
            if (!lethal) {
               INTERNAL_NONLETHAL_DAMAGE_TARGETS.add(targetId);
            }

            boolean hurt;
            try {
               target.invulnerableTime = 0;
               target.hurtTime = 0;
               target.hurtDuration = 0;
               hurt = target.hurt(owner.damageSources().playerAttack(owner), appliedAmount);
            } finally {
               INTERNAL_DAMAGE_TARGETS.remove(targetId);
               INTERNAL_NONLETHAL_DAMAGE_TARGETS.remove(targetId);
            }

            if (!lethal) {
               if (chipPhase) {
                  float forcedHealth = Math.max(0.001F, healthBefore - 0.001F);
                  if (target.getHealth() > forcedHealth) {
                     target.setHealth(forcedHealth);
                  }

                  hurt = true;
               } else if (target.getHealth() < 1.0F) {
                  target.setHealth(1.0F);
               }

               float minimumHealth = chipPhase ? 0.001F : 1.0F;
               if (target.getHealth() < minimumHealth) {
                  target.setHealth(minimumHealth);
               }
            }

            if (!hurt) {
               return 0.0F;
            } else {
               target.invulnerableTime = 0;
               target.hurtTime = 0;
               target.hurtDuration = 0;
               if (preserveVerticalMotion) {
                  target.setDeltaMovement(0.0, movementBefore.y, 0.0);
               } else {
                  target.setDeltaMovement(Vec3.ZERO);
               }

               target.fallDistance = 0.0F;
               target.hasImpulse = true;
               target.hurtMarked = true;
               syncMotion(target);
               return Math.max(0.0F, healthBefore - target.getHealth());
            }
         }
      } else {
         return 0.0F;
      }
   }

   private static void detachTargetAfterFinalDeath(VampireWeakUltimateSkill.WeakState state) {
      if (state != null && state.target != null) {
         LivingEntity target = state.target;
         CAPTURED_TARGETS.remove(target.getUUID(), state.ownerId);
         INTERNAL_DAMAGE_TARGETS.remove(target.getUUID());
         INTERNAL_NONLETHAL_DAMAGE_TARGETS.remove(target.getUUID());
         if (VampireFrozenState.isFrozen(target)) {
            VampireFrozenState.clear(target, true);
         }

         VampireStunHandler.clear(target);
         target.setNoGravity(state.originalTargetNoGravity);
      }
   }

   private static void releaseTarget(VampireWeakUltimateSkill.WeakState state, boolean ignoredLaunch) {
      if (state != null && !state.released) {
         state.released = true;
         LivingEntity target = state.target;
         if (target != null) {
            CAPTURED_TARGETS.remove(target.getUUID(), state.ownerId);
            INTERNAL_DAMAGE_TARGETS.remove(target.getUUID());
            INTERNAL_NONLETHAL_DAMAGE_TARGETS.remove(target.getUUID());
            FINAL_ICE_SHATTER_DAMAGE_TARGETS.remove(target.getUUID());
            if (!state.targetDeathResolved) {
               if (VampireFrozenState.isFrozen(target)) {
                  VampireFrozenState.clear(target, true);
               }

               VampireStunHandler.clear(target);
               target.setNoGravity(state.originalTargetNoGravity);
               target.setDeltaMovement(Vec3.ZERO);
               target.fallDistance = 0.0F;
               target.hasImpulse = true;
               target.hurtMarked = true;
               syncMotion(target);
            }
         }
      }
   }

   private static long createSequenceSeed(VampireSkillContext context, LivingEntity target) {
      UUID ownerId = context.player().getUUID();
      UUID targetId = target.getUUID();
      return context.gameTime() * -7046029254386353131L
         ^ ownerId.getMostSignificantBits()
         ^ Long.rotateLeft(ownerId.getLeastSignificantBits(), 13)
         ^ Long.rotateLeft(targetId.getMostSignificantBits(), 29)
         ^ targetId.getLeastSignificantBits();
   }

   private static float yawFromDirection(Vec3 direction, float fallback) {
      return direction != null && !(direction.x * direction.x + direction.z * direction.z < 1.0E-6)
         ? Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90.0))
         : fallback;
   }

   private static float yawToward(Vec3 from, Vec3 to, float fallback) {
      Vec3 delta = to.subtract(from);
      return delta.x * delta.x + delta.z * delta.z < 1.0E-6
         ? fallback
         : Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
   }

   private static void applyServerBodyFacing(ServerPlayer player, float yaw) {
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static void moveEntityPreservingView(LivingEntity entity, Vec3 position) {
      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.teleport(position.x, position.y, position.z, serverPlayer.getYRot(), serverPlayer.getXRot());
      } else {
         entity.moveTo(position.x, position.y, position.z, entity.getYRot(), entity.getXRot());
      }
   }

   private static void resetDamageReaction(ServerPlayer player) {
      player.hurtTime = 0;
      player.hurtDuration = 0;
      player.invulnerableTime = 0;
      zeroMotion(player);
   }

   private static void zeroMotion(ServerPlayer player) {
      if (player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         syncMotion(player);
      }
   }

   private static void syncMotion(LivingEntity entity) {
      if (entity != null) {
         entity.hasImpulse = true;
         entity.hurtMarked = true;
         ClientboundSetEntityMotionPacket packet = new ClientboundSetEntityMotionPacket(entity);
         if (entity.level() instanceof ServerLevel serverLevel) {
            serverLevel.getChunkSource().broadcastAndSend(entity, packet);
         } else if (entity instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(packet);
         }
      }
   }

   private static void playAt(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
      if (entity != null && entity.level() instanceof ServerLevel level) {
         level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
      }
   }

   private static final class WeakState {
      private final UUID ownerId;
      private float lockedYaw;
      private double lockedOwnerX;
      private double lockedOwnerY;
      private double lockedOwnerZ;
      private double lockedTargetX;
      private double lockedTargetY;
      private double lockedTargetZ;
      private double baseTargetY;
      private float lockedTargetYaw;
      private boolean capturedOnce;
      private boolean initialFreezeShown;
      private boolean damage2_50Applied;
      private boolean initialIceShattered;
      private boolean refreezeVisualShown;
      private boolean damage3_75Applied;
      private boolean damage7_50Applied;
      private boolean damage12_00Applied;
      private boolean damage12_58Applied;
      private boolean damage15_50Applied;
      private boolean visualIceShattered;
      private boolean finalIceShatterResolved;
      private boolean targetDeathResolved;
      private boolean ownerReleased;
      private boolean released;
      private boolean finishedEarly;
      private boolean originalTargetNoGravity;
      private boolean verticalMotionActive;
      private boolean lockAtVerticalApex;
      private boolean apexLocked;
      private int verticalLaunchTick = -1;
      private double scriptedVerticalVelocity;
      private int sequenceStartElapsed = -1;
      private int nextPunchIndex;
      private long randomSeed;
      private int[] punchSchedule = new int[0];
      private LivingEntity target;

      private WeakState(ServerPlayer player) {
         this.ownerId = player.getUUID();
         this.lockedYaw = player.getYRot();
      }

      private static VampireWeakUltimateSkill.WeakState beginRush(ServerPlayer player) {
         return new VampireWeakUltimateSkill.WeakState(player);
      }

      private void captureOwnerLock(ServerPlayer player) {
         this.lockedOwnerX = player.getX();
         this.lockedOwnerY = player.getY();
         this.lockedOwnerZ = player.getZ();
      }

      private Vec3 forward() {
         Vec3 direction = Vec3.directionFromRotation(0.0F, this.lockedYaw).multiply(1.0, 0.0, 1.0);
         return direction.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
      }

      private float ownerYawAt(int sequenceAge) {
         if (sequenceAge <= 320) {
            return this.lockedYaw;
         } else if (sequenceAge >= 333) {
            return Mth.wrapDegrees(this.lockedYaw + 180.0F);
         } else {
            float progress = (float)(sequenceAge - 320) / (float)Math.max(1, 13);
            progress = progress * progress * (3.0F - 2.0F * progress);
            return Mth.wrapDegrees(this.lockedYaw + 180.0F * progress);
         }
      }

      private void applyOwnerLock(ServerPlayer player, int sequenceAge) {
         boolean hadMotion = player.getDeltaMovement().lengthSqr() > 1.0E-8;
         if (hadMotion) {
            player.setDeltaMovement(Vec3.ZERO);
         }

         player.fallDistance = 0.0F;
         player.setSprinting(false);
         Vec3 locked = new Vec3(this.lockedOwnerX, this.lockedOwnerY, this.lockedOwnerZ);
         boolean positionCorrection = player.position().distanceToSqr(locked) > 1.0E-6;
         if (positionCorrection) {
            player.setPos(this.lockedOwnerX, this.lockedOwnerY, this.lockedOwnerZ);
            player.hasImpulse = true;
            player.hurtMarked = true;
         }

         VampireWeakUltimateSkill.applyServerBodyFacing(player, this.ownerYawAt(sequenceAge));
         if (hadMotion || positionCorrection) {
            VampireWeakUltimateSkill.syncMotion(player);
         }
      }

      private boolean isVerticalMotionActive() {
         return this.verticalMotionActive;
      }

      private void startVerticalKnockback(double ySpeed, boolean lockAtApex, int sequenceAge) {
         if (this.target != null && !this.released && this.target.isAlive()) {
            this.verticalMotionActive = true;
            this.lockAtVerticalApex = lockAtApex;
            this.apexLocked = false;
            this.verticalLaunchTick = sequenceAge;
            this.scriptedVerticalVelocity = ySpeed;
            this.lockedTargetY = this.target.getY();
            this.target.setNoGravity(true);
            this.target.setDeltaMovement(Vec3.ZERO);
            this.target.fallDistance = 0.0F;
            this.target.hasImpulse = true;
            this.target.hurtMarked = true;
            int remaining = Math.max(1, 420 - sequenceAge + 3);
            VampireStunHandler.hardStun(this.target, remaining);
            VampireWeakUltimateSkill.syncMotion(this.target);
         }
      }

      private void applyTargetConstraint(int sequenceAge) {
         if (this.target != null && !this.released && this.target.isAlive()) {
            if (this.target instanceof Mob mob) {
               mob.getNavigation().stop();
            }

            this.target.stopUsingItem();
            this.target.setYBodyRot(this.lockedTargetYaw);
            this.target.yBodyRotO = this.lockedTargetYaw;
            this.target.setYHeadRot(this.lockedTargetYaw);
            this.target.yHeadRotO = this.lockedTargetYaw;
            this.target.fallDistance = 0.0F;
            if (VampireFrozenState.isFrozen(this.target)) {
               this.target.hasImpulse = true;
               this.target.hurtMarked = true;
            } else if (this.verticalMotionActive) {
               double currentY = this.target.getY();
               double nextY = currentY + this.scriptedVerticalVelocity;
               boolean movingDown = this.scriptedVerticalVelocity <= 0.0;
               Vec3 desired = new Vec3(this.lockedTargetX, nextY, this.lockedTargetZ);
               Vec3 delta = desired.subtract(this.target.position());
               if (!this.target.level().noCollision(this.target, this.target.getBoundingBox().move(delta))) {
                  nextY = currentY;
                  this.scriptedVerticalVelocity = Math.min(0.0, this.scriptedVerticalVelocity);
                  movingDown = true;
               }

               if (this.lockAtVerticalApex && movingDown && sequenceAge >= this.verticalLaunchTick + 2) {
                  this.lockedTargetY = currentY;
                  this.verticalMotionActive = false;
                  this.apexLocked = true;
                  this.scriptedVerticalVelocity = 0.0;
               } else if (!this.lockAtVerticalApex && movingDown && nextY <= this.baseTargetY) {
                  this.lockedTargetY = this.baseTargetY;
                  this.verticalMotionActive = false;
                  this.apexLocked = false;
                  this.scriptedVerticalVelocity = 0.0;
               } else {
                  this.lockedTargetY = nextY;
                  VampireWeakUltimateSkill.moveEntityPreservingView(this.target, desired);
                  this.scriptedVerticalVelocity = (this.scriptedVerticalVelocity - 0.08) * 0.98;
               }

               this.target.setNoGravity(true);
               this.target.setDeltaMovement(Vec3.ZERO);
               VampireWeakUltimateSkill.moveEntityPreservingView(this.target, new Vec3(this.lockedTargetX, this.lockedTargetY, this.lockedTargetZ));
               this.target.hasImpulse = true;
               this.target.hurtMarked = true;
               VampireWeakUltimateSkill.syncMotion(this.target);
               if (!this.verticalMotionActive) {
                  this.resetForcedKnockback(sequenceAge);
               }
            } else {
               this.target.setNoGravity(this.apexLocked || this.originalTargetNoGravity);
               this.target.setDeltaMovement(Vec3.ZERO);
               Vec3 locked = new Vec3(this.lockedTargetX, this.lockedTargetY, this.lockedTargetZ);
               if (this.target.position().distanceToSqr(locked) > 1.0E-7) {
                  VampireWeakUltimateSkill.moveEntityPreservingView(this.target, locked);
               }

               this.target.hasImpulse = true;
               this.target.hurtMarked = true;
               VampireWeakUltimateSkill.syncMotion(this.target);
            }
         }
      }

      private void resetForcedKnockback(int sequenceAge) {
         if (this.target != null) {
            int remaining = Math.max(1, 420 - sequenceAge + 3);
            VampireStunHandler.hardStun(this.target, remaining);
         }
      }
   }
}
