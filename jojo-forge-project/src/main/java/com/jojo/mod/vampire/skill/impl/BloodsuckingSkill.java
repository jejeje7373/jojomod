package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.config.VampireBloodsuckingTuning;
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
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public final class BloodsuckingSkill implements VampireSkill {
   public static final int READY_GRAB_TICK = VampireBloodsuckingTuning.commandTick(8);
   public static final int READY_END_TICK = Math.max(16, READY_GRAB_TICK + 1);
   public static final int SLAM_TICK = VampireBloodsuckingTuning.commandTick(35);
   public static final int TARGET_LIFT_START_TICK = Math.max(SLAM_TICK, VampireBloodsuckingTuning.commandTick(35));
   public static final int TARGET_LIFT_END_TICK = Math.max(TARGET_LIFT_START_TICK + 1, VampireBloodsuckingTuning.commandTick(50));
   public static final int ABSORB_START_TICK = 50;
   public static final int ABSORB_DAMAGE_START_TICK = VampireBloodsuckingTuning.commandTick(70);
   public static final int ABSORB_DAMAGE_INTERVAL_TICKS = Math.max(1, 20);
   public static final int ABSORB_DAMAGE_PULSES = Math.max(0, 5);
   public static final int THROW_TICK = 170;
   public static final int THROW_COMMAND_TICK = VampireBloodsuckingTuning.commandTick(170);
   public static final int SEQUENCE_TOTAL_TICKS = Math.max(170, THROW_COMMAND_TICK);
   private static final int MAX_ACTIVE_TICKS = READY_GRAB_TICK + SEQUENCE_TOTAL_TICKS + 8;
   private static final int COOLDOWN_TICKS = 400;
   private static final long ORPHAN_LOCK_GRACE_TICKS = 20L;
   private static final double GRAB_REACH = 2.45;
   private static final double GRAB_HALF_WIDTH = 0.82;
   private static final double GRAB_HALF_HEIGHT = 0.95;
   private static final float SLAM_DAMAGE = 3.0F;
   private static final float ABSORB_DAMAGE_PER_PULSE = 4.0F;
   private static final float HEAL_PER_ACTUAL_DAMAGE = 1.0F;
   private static final double THROW_HORIZONTAL_SPEED = 1.55;
   private static final double THROW_UP_SPEED = 0.52;
   private static final Map<UUID, BloodsuckingSkill.BloodsuckingState> ACTIVE = new ConcurrentHashMap<>();
   private static final Map<UUID, UUID> GRABBED_TARGETS = new ConcurrentHashMap<>();
   private static final Set<UUID> INTERNAL_DAMAGE_TARGETS = ConcurrentHashMap.newKeySet();
   private static final Map<UUID, BloodsuckingSkill.TargetLockSnapshot> TARGET_LOCK_SNAPSHOTS = new ConcurrentHashMap<>();

   @Override
   public VampireSkillSlot slot() {
      return VampireSkillSlot.SKILL_4;
   }

   @Override
   public int cooldownTicks() {
      return 400;
   }

   @Override
   public boolean cooldownStartsWhenSkillEnds() {
      return true;
   }

   @Override
   public int activeTicks() {
      return MAX_ACTIVE_TICKS;
   }

   @Override
   public int inputLockTicks() {
      return READY_END_TICK;
   }

   @Override
   public void start(VampireSkillContext context) {
      ServerPlayer player = context.player();
      UUID ownerId = player.getUUID();
      BloodsuckingSkill.BloodsuckingState stale = ACTIVE.remove(ownerId);
      if (stale != null) {
         releaseTarget(stale, false);
      }

      releaseOrphanedTargetsOwnedBy(ownerId);
      VampireCombatHandler.cancelPendingPunch(player);
      BloodsuckingSkill.BloodsuckingState state = BloodsuckingSkill.BloodsuckingState.capture(player);
      ACTIVE.put(ownerId, state);
      state.applyOwnerLock(player);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_bloodsucking_ready");
      ModNetwork.sendVampireBloodsuckingEffectToTracking(player, null, READY_END_TICK + 1);
      ModNetwork.sendVampireFreezerPoseLockToTracking(player, READY_END_TICK + 1, state.lockedYaw, state.lockedPitch);
   }

   @Override
   public void tick(VampireSkillContext context, int elapsedTicks) {
      ServerPlayer player = context.player();
      BloodsuckingSkill.BloodsuckingState state = ACTIVE.get(player.getUUID());
      if (state != null) {
         state.applyOwnerLock(player);
         if (!state.grabAttempted && elapsedTicks >= READY_GRAB_TICK) {
            state.grabAttempted = true;
            findGrabTarget(player, state).ifPresent(targetx -> captureTarget(player, targetx, state, elapsedTicks));
         }

         if (state.capturedOnce && !state.finishedEarly && !state.released) {
            LivingEntity target = state.target;
            if (!isCapturedTargetStillValid(player, target, state)) {
               state.finishedEarly = true;
               releaseTarget(state, false);
            } else {
               int sequenceAge = Math.max(0, elapsedTicks - state.sequenceStartElapsed);
               state.lastSequenceAge = sequenceAge;
               anchorTarget(state, sequenceAge);
               if (!state.slamDamageDone && sequenceAge >= SLAM_TICK) {
                  state.slamDamageDone = true;
                  dealSequenceDamage(player, target, 3.0F, false);
                  anchorTarget(state, sequenceAge);
               }

               while (state.nextAbsorbPulse < ABSORB_DAMAGE_PULSES) {
                  int pulseTick = ABSORB_DAMAGE_START_TICK + state.nextAbsorbPulse * ABSORB_DAMAGE_INTERVAL_TICKS;
                  if (sequenceAge < pulseTick) {
                     break;
                  }

                  state.nextAbsorbPulse++;
                  dealSequenceDamage(player, target, 4.0F, true);
                  anchorTarget(state, sequenceAge);
                  if (!target.isAlive()) {
                     state.finishedEarly = true;
                     releaseTarget(state, false);
                     return;
                  }
               }

               if (sequenceAge >= THROW_COMMAND_TICK && !state.released) {
                  releaseTarget(state, true);
               }
            }
         }
      }
   }

   @Override
   public boolean isFinished(VampireSkillContext context, int elapsedTicks) {
      BloodsuckingSkill.BloodsuckingState state = ACTIVE.get(context.player().getUUID());
      if (state == null || state.finishedEarly) {
         return true;
      } else {
         return state.capturedOnce ? elapsedTicks - state.sequenceStartElapsed >= SEQUENCE_TOTAL_TICKS : state.grabAttempted && elapsedTicks >= READY_END_TICK;
      }
   }

   @Override
   public void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
      ServerPlayer player = context.player();
      BloodsuckingSkill.BloodsuckingState state = ACTIVE.remove(player.getUUID());
      if (state != null) {
         releaseTarget(state, false);
      }

      releaseOrphanedTargetsOwnedBy(player.getUUID());
      zeroMotion(player);
      VampireSkillRuntime.clearInputLock(player);
      ModNetwork.sendVampireBloodsuckingEffectToTracking(player, null, 0);
      ModNetwork.sendVampireFreezerPoseLockToTracking(player, 0, 0.0F, 0.0F);
      if (player.isAlive()) {
         ModNetwork.sendPlayerAnimationToTracking(player, "idle");
      }
   }

   @Override
   public boolean onOwnerAttack(VampireSkillContext context, LivingAttackEvent event) {
      BloodsuckingSkill.BloodsuckingState state = ACTIVE.get(context.player().getUUID());
      if (state != null && state.capturedOnce && !state.released) {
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
      BloodsuckingSkill.BloodsuckingState state = ACTIVE.get(context.player().getUUID());
      if (state != null && state.capturedOnce && !state.released) {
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

   public static void reassertCapturedTargetAfterEntityTick(Entity entity) {
      if (entity instanceof LivingEntity target && !target.level().isClientSide()) {
         UUID ownerId = GRABBED_TARGETS.get(target.getUUID());
         if (ownerId == null) {
            return;
         }

         BloodsuckingSkill.BloodsuckingState state = ACTIVE.get(ownerId);
         if (state != null && !state.released && !state.finishedEarly && state.capturedOnce && state.target == target) {
            anchorTarget(state, Math.max(0, state.lastSequenceAge));
            return;
         }

         return;
      }
   }

   public static boolean isGrabbed(LivingEntity entity) {
      return validateGrabbedTarget(entity);
   }

   public static boolean shouldBlockIncomingDamage(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else {
         UUID id = entity.getUUID();
         if (validateGrabbedTarget(entity)) {
            return !INTERNAL_DAMAGE_TARGETS.contains(id);
         } else {
            BloodsuckingSkill.BloodsuckingState ownerState = ACTIVE.get(id);
            return ownerState != null && ownerState.capturedOnce && !ownerState.released;
         }
      }
   }

   private static boolean validateGrabbedTarget(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else {
         UUID targetId = entity.getUUID();
         UUID ownerId = GRABBED_TARGETS.get(targetId);
         BloodsuckingSkill.TargetLockSnapshot snapshot = TARGET_LOCK_SNAPSHOTS.get(targetId);
         if (ownerId == null) {
            if (snapshot == null) {
               return false;
            } else {
               BloodsuckingSkill.BloodsuckingState snapshotOwnerState = ACTIVE.get(snapshot.ownerId);
               boolean activeSnapshotLock = snapshotOwnerState != null
                  && snapshotOwnerState.capturedOnce
                  && !snapshotOwnerState.released
                  && !snapshotOwnerState.finishedEarly
                  && snapshotOwnerState.target != null
                  && targetId.equals(snapshotOwnerState.target.getUUID());
               if (activeSnapshotLock) {
                  GRABBED_TARGETS.putIfAbsent(targetId, snapshot.ownerId);
                  return true;
               } else if (!snapshot.isPastGrace(entity)) {
                  return true;
               } else {
                  if (TARGET_LOCK_SNAPSHOTS.remove(targetId, snapshot)) {
                     restoreTargetLockState(entity, snapshot);
                  }

                  return false;
               }
            }
         } else {
            BloodsuckingSkill.BloodsuckingState ownerState = ACTIVE.get(ownerId);
            boolean sameTarget = ownerState != null && ownerState.target != null && targetId.equals(ownerState.target.getUUID());
            boolean valid = ownerState != null
               && ownerId.equals(ownerState.ownerId)
               && ownerState.capturedOnce
               && sameTarget
               && !ownerState.released
               && !ownerState.finishedEarly;
            if (valid) {
               return true;
            } else if (snapshot != null && !snapshot.isPastGrace(entity)) {
               return true;
            } else if (!GRABBED_TARGETS.remove(targetId, ownerId)) {
               return GRABBED_TARGETS.containsKey(targetId);
            } else {
               INTERNAL_DAMAGE_TARGETS.remove(targetId);
               BloodsuckingSkill.TargetLockSnapshot removedSnapshot = TARGET_LOCK_SNAPSHOTS.remove(targetId);
               restoreTargetLockState(entity, removedSnapshot);
               return false;
            }
         }
      }
   }

   public static boolean isInternalDamageTarget(LivingEntity entity) {
      return entity != null && INTERNAL_DAMAGE_TARGETS.contains(entity.getUUID());
   }

   private static Optional<LivingEntity> findGrabTarget(ServerPlayer player, BloodsuckingSkill.BloodsuckingState state) {
      Vec3 forward = state.forward();
      Vec3 origin = player.getEyePosition(1.0F).add(0.0, -0.48, 0.0);
      Vec3 end = origin.add(forward.scale(2.45));
      AABB hitbox = new AABB(origin, end).inflate(0.82, 0.95, 0.82);
      ModNetwork.sendVampireAttackHitboxDebugToTracking(player, hitbox, false);
      List<LivingEntity> candidates = new ArrayList<>(
         player.level().getEntitiesOfClass(LivingEntity.class, hitbox, target -> isValidGrabTarget(player, target) && target.getBoundingBox().intersects(hitbox))
      );
      candidates.removeIf(target -> {
         Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
         double forwardDistance = toTarget.dot(forward);
         Vec3 lateral = toTarget.subtract(forward.scale(forwardDistance));
         return forwardDistance < -0.1 || forwardDistance > 2.9000000000000004 || lateral.lengthSqr() > 1.5128999999999997;
      });
      return candidates.stream().min(Comparator.comparingDouble(target -> {
         Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
         double forwardDistance = Math.max(0.0, toTarget.dot(forward));
         Vec3 lateral = toTarget.subtract(forward.scale(forwardDistance));
         return lateral.lengthSqr() * 3.0 + forwardDistance * 0.2;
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
         && !isGrabbed(target)
         && !TheWorldCombatRuntime.isTimeStopSuperArmor(target)
         && !VampireWeakUltimateSkill.isCinematicActor(target)
         && player.hasLineOfSight(target)) {
         if (target instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
         }

         return true;
      } else {
         return false;
      }
   }

   private static void captureTarget(ServerPlayer player, LivingEntity target, BloodsuckingSkill.BloodsuckingState state, int elapsedTicks) {
      state.capturedOnce = true;
      state.target = target;
      state.sequenceStartElapsed = elapsedTicks;
      state.targetOriginalNoGravity = VampireFrozenState.underlyingNoGravity(target);
      state.targetWasMob = target instanceof Mob;
      state.targetOriginalNoAi = VampireFrozenState.underlyingMobNoAi(target);
      UUID targetId = target.getUUID();
      TARGET_LOCK_SNAPSHOTS.put(targetId, BloodsuckingSkill.TargetLockSnapshot.capture(player.getUUID(), target));
      GRABBED_TARGETS.put(targetId, player.getUUID());
      float directYaw = yawToward(player.position(), target.position(), state.lockedYaw);
      state.lockedYaw = directYaw;
      state.lockedPitch = 0.0F;
      applyServerBodyFacing(player, directYaw);
      target.stopRiding();
      target.setNoGravity(true);
      if (target instanceof Mob mob) {
         mob.getNavigation().stop();
         mob.setNoAi(true);
      }

      VampireSkillRuntime.extendInputLock(player, SEQUENCE_TOTAL_TICKS + 2);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_bloodsucking");
      ModNetwork.sendVampireBloodsuckingEffectToTracking(player, target, SEQUENCE_TOTAL_TICKS + 1);
      ModNetwork.sendVampireFreezerPoseLockToTracking(player, SEQUENCE_TOTAL_TICKS + 1, directYaw, 0.0F);
      anchorTarget(state, 0);
   }

   private static boolean isCapturedTargetStillValid(ServerPlayer player, LivingEntity target, BloodsuckingSkill.BloodsuckingState state) {
      return target != null
         && target == state.target
         && target.isAlive()
         && !target.isRemoved()
         && target.level() == player.level()
         && player.isAlive()
         && validateGrabbedTarget(target)
         && player.getUUID().equals(GRABBED_TARGETS.get(target.getUUID()));
   }

   private static void anchorTarget(BloodsuckingSkill.BloodsuckingState state, int sequenceAge) {
      LivingEntity target = state.target;
      if (target != null && !state.released) {
         target.setNoGravity(true);
         if (target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setNoAi(true);
         }

         Vec3 forward = state.forward();
         Vec3 right = rightFromForward(forward);
         Vec3 ownerFeet = new Vec3(state.lockedX, state.lockedY, state.lockedZ);
         Vec3 held = ownerFeet.add(forward.scale(0.7)).add(right.scale(0.5)).add(0.0, 0.62, 0.0);
         Vec3 ground = ownerFeet.add(forward.scale(0.92)).add(right.scale(0.26)).add(0.0, 0.03, 0.0);
         Vec3 raised = ownerFeet.add(forward.scale(0.62)).add(right.scale(0.48)).add(0.0, 0.72, 0.0);
         Vec3 anchor;
         if (sequenceAge < SLAM_TICK) {
            anchor = held;
         } else if (sequenceAge < TARGET_LIFT_START_TICK) {
            anchor = ground;
         } else if (sequenceAge < TARGET_LIFT_END_TICK) {
            float raw = (float)(sequenceAge - TARGET_LIFT_START_TICK) / (float)Math.max(1, TARGET_LIFT_END_TICK - TARGET_LIFT_START_TICK);
            float progress = smoothStep(raw);
            anchor = ground.lerp(raised, (double)progress);
         } else {
            anchor = raised;
         }

         float targetYaw = Mth.wrapDegrees(state.lockedYaw + 180.0F);
         boolean hadMotion = target.getDeltaMovement().lengthSqr() > 1.0E-8;
         if (hadMotion) {
            target.setDeltaMovement(Vec3.ZERO);
         }

         target.fallDistance = 0.0F;
         target.setYRot(targetYaw);
         target.yRotO = targetYaw;
         target.setYBodyRot(targetYaw);
         target.yBodyRotO = targetYaw;
         target.setYHeadRot(targetYaw);
         target.yHeadRotO = targetYaw;
         boolean visualLiftOnly = sequenceAge > TARGET_LIFT_START_TICK && sequenceAge < TARGET_LIFT_END_TICK;
         boolean hardTeleport = sequenceAge <= 1 || sequenceAge == SLAM_TICK || sequenceAge == TARGET_LIFT_END_TICK;
         double epsilon = 4.0E-4;
         boolean positionCorrection = !visualLiftOnly && target.position().distanceToSqr(anchor) > epsilon * epsilon;
         if (hardTeleport || positionCorrection) {
            if (target instanceof ServerPlayer targetPlayer) {
               targetPlayer.connection.teleport(anchor.x, anchor.y, anchor.z, targetYaw, targetPlayer.getXRot());
            } else {
               target.moveTo(anchor.x, anchor.y, anchor.z, targetYaw, target.getXRot());
            }

            target.hasImpulse = true;
            target.hurtMarked = true;
         }

         if (hardTeleport || positionCorrection || hadMotion) {
            syncMotion(target);
         }
      }
   }

   private static float dealSequenceDamage(ServerPlayer owner, LivingEntity target, float amount, boolean healOwner) {
      if (owner != null && target != null && !(amount <= 0.0F) && target.isAlive()) {
         UUID targetId = target.getUUID();
         float healthBefore = target.getHealth();
         INTERNAL_DAMAGE_TARGETS.add(targetId);

         boolean hurt;
         try {
            target.invulnerableTime = 0;
            target.hurtTime = 0;
            hurt = target.hurt(healOwner ? owner.damageSources().magic() : owner.damageSources().playerAttack(owner), amount);
         } finally {
            INTERNAL_DAMAGE_TARGETS.remove(targetId);
         }

         if (!hurt) {
            return 0.0F;
         } else {
            float actualDamage = Math.max(0.0F, healthBefore - target.getHealth());
            if (healOwner && actualDamage > 0.0F && owner.isAlive()) {
               owner.heal(actualDamage * 1.0F);
            }

            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0.0F;
            target.hasImpulse = true;
            target.hurtMarked = true;
            syncMotion(target);
            return actualDamage;
         }
      } else {
         return 0.0F;
      }
   }

   private static void releaseTarget(BloodsuckingSkill.BloodsuckingState state, boolean launch) {
      if (state != null && !state.released) {
         state.released = true;
         LivingEntity target = state.target;
         if (target != null) {
            UUID targetId = target.getUUID();
            GRABBED_TARGETS.remove(targetId);
            INTERNAL_DAMAGE_TARGETS.remove(targetId);
            boolean frozenNow = VampireFrozenState.isFrozen(target);
            BloodsuckingSkill.TargetLockSnapshot snapshot = TARGET_LOCK_SNAPSHOTS.remove(targetId);
            if (snapshot != null) {
               restoreTargetLockState(target, snapshot);
            } else if (frozenNow) {
               target.setNoGravity(true);
               if (target instanceof Mob mob) {
                  mob.getNavigation().stop();
                  mob.setNoAi(true);
               }
            } else {
               target.setNoGravity(state.targetOriginalNoGravity);
               if (state.targetWasMob && target instanceof Mob mob) {
                  mob.setNoAi(state.targetOriginalNoAi);
                  if (!state.targetOriginalNoAi && target.isAlive()) {
                     mob.getNavigation().stop();
                  }
               }
            }

            if (launch && !frozenNow && target.isAlive() && !target.isRemoved()) {
               Vec3 forward = state.forward();
               target.setDeltaMovement(forward.x * 1.55, 0.52, forward.z * 1.55);
               target.fallDistance = 0.0F;
               target.hasImpulse = true;
               target.hurtMarked = true;
               syncMotion(target);
            } else {
               target.setDeltaMovement(Vec3.ZERO);
               target.fallDistance = 0.0F;
               target.hasImpulse = true;
               target.hurtMarked = true;
               syncMotion(target);
            }
         }
      }
   }

   private static void releaseOrphanedTargetsOwnedBy(UUID ownerId) {
      if (ownerId != null) {
         for (Entry<UUID, UUID> entry : GRABBED_TARGETS.entrySet()) {
            if (ownerId.equals(entry.getValue())) {
               UUID targetId = entry.getKey();
               if (GRABBED_TARGETS.remove(targetId, ownerId)) {
                  INTERNAL_DAMAGE_TARGETS.remove(targetId);
                  BloodsuckingSkill.TargetLockSnapshot snapshot = TARGET_LOCK_SNAPSHOTS.remove(targetId);
                  if (snapshot != null) {
                     restoreTargetLockState(snapshot.target, snapshot);
                  }
               }
            }
         }
      }
   }

   private static void restoreTargetLockState(LivingEntity target, BloodsuckingSkill.TargetLockSnapshot snapshot) {
      if (target != null && snapshot != null) {
         if (VampireFrozenState.isFrozen(target)) {
            target.setNoGravity(true);
            target.setDeltaMovement(Vec3.ZERO);
            if (target instanceof Mob mob) {
               mob.getNavigation().stop();
               mob.setNoAi(true);
            }
         } else {
            target.setNoGravity(snapshot.originalNoGravity);
            if (snapshot.wasMob && target instanceof Mob mob) {
               mob.setNoAi(snapshot.originalNoAi);
               if (!snapshot.originalNoAi && target.isAlive()) {
                  mob.getNavigation().stop();
               }
            }
         }

         target.fallDistance = 0.0F;
         target.hasImpulse = true;
         target.hurtMarked = true;
         syncMotion(target);
      }
   }

   private static Vec3 rightFromForward(Vec3 forward) {
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      return right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
   }

   private static float yawToward(Vec3 from, Vec3 to, float fallback) {
      Vec3 delta = to.subtract(from);
      return delta.x * delta.x + delta.z * delta.z < 1.0E-6
         ? fallback
         : Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void applyServerBodyFacing(ServerPlayer player, float yaw) {
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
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

   private static final class BloodsuckingState {
      private final UUID ownerId;
      private final double lockedX;
      private final double lockedY;
      private final double lockedZ;
      private float lockedYaw;
      private float lockedPitch;
      private boolean grabAttempted;
      private boolean capturedOnce;
      private boolean slamDamageDone;
      private boolean released;
      private boolean finishedEarly;
      private int sequenceStartElapsed = -1;
      private int nextAbsorbPulse;
      private int lastSequenceAge;
      private LivingEntity target;
      private boolean targetOriginalNoGravity;
      private boolean targetWasMob;
      private boolean targetOriginalNoAi;

      private BloodsuckingState(ServerPlayer player) {
         this.ownerId = player.getUUID();
         this.lockedX = player.getX();
         this.lockedY = player.getY();
         this.lockedZ = player.getZ();
         this.lockedYaw = player.getYRot();
         this.lockedPitch = player.getXRot();
      }

      private static BloodsuckingSkill.BloodsuckingState capture(ServerPlayer player) {
         return new BloodsuckingSkill.BloodsuckingState(player);
      }

      private Vec3 forward() {
         Vec3 forward = Vec3.directionFromRotation(0.0F, this.lockedYaw).multiply(1.0, 0.0, 1.0);
         return forward.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : forward.normalize();
      }

      private void applyOwnerLock(ServerPlayer player) {
         boolean hadMotion = player.getDeltaMovement().lengthSqr() > 1.0E-8;
         if (hadMotion) {
            player.setDeltaMovement(Vec3.ZERO);
         }

         player.fallDistance = 0.0F;
         player.setSprinting(false);
         Vec3 lockedPosition = new Vec3(this.lockedX, this.lockedY, this.lockedZ);
         double epsilon = 4.0E-4;
         boolean positionCorrection = player.position().distanceToSqr(lockedPosition) > epsilon * epsilon;
         if (positionCorrection) {
            player.setPos(this.lockedX, this.lockedY, this.lockedZ);
            player.hasImpulse = true;
            player.hurtMarked = true;
         }

         BloodsuckingSkill.applyServerBodyFacing(player, this.lockedYaw);
         if (hadMotion || positionCorrection) {
            BloodsuckingSkill.syncMotion(player);
         }
      }
   }

   private static final class TargetLockSnapshot {
      private final UUID ownerId;
      private final LivingEntity target;
      private final boolean originalNoGravity;
      private final boolean wasMob;
      private final boolean originalNoAi;
      private final long capturedGameTime;

      private TargetLockSnapshot(UUID ownerId, LivingEntity target, boolean originalNoGravity, boolean wasMob, boolean originalNoAi, long capturedGameTime) {
         this.ownerId = ownerId;
         this.target = target;
         this.originalNoGravity = originalNoGravity;
         this.wasMob = wasMob;
         this.originalNoAi = originalNoAi;
         this.capturedGameTime = capturedGameTime;
      }

      private static BloodsuckingSkill.TargetLockSnapshot capture(UUID ownerId, LivingEntity target) {
         boolean wasMob = target instanceof Mob;
         return new BloodsuckingSkill.TargetLockSnapshot(
            ownerId, target, VampireFrozenState.underlyingNoGravity(target), wasMob, VampireFrozenState.underlyingMobNoAi(target), target.level().getGameTime()
         );
      }

      private boolean isPastGrace(LivingEntity currentTarget) {
         if (currentTarget == null) {
            return true;
         } else {
            long age = currentTarget.level().getGameTime() - this.capturedGameTime;
            return age > 20L;
         }
      }
   }
}
