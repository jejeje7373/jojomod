package com.jojo.mod.stand.theworld;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.combat.ServerPlayerMovementLock;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.mining.StandBarrageMiningSystem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class TheWorldCombatRuntime {
   private static final Map<UUID, TheWorldCombatRuntime.State> STATES = new HashMap<>();

   private TheWorldCombatRuntime() {
   }

   public static void handleSkillInput(ServerPlayer player, int slot, byte action, Vec3 aimStart, Vec3 aimDirection, int aimedEntityId) {
      if (player != null && slot >= 1 && slot <= 5) {
         TheWorldCombatRuntime.State state = state(player);
         if (!TheWorldTimeStopManager.isFrozen(player)) {
            boolean releasingTimeStop = state.timeStopCharging && slot == 5 && action == 2;
            if (!isActionLocked(player) || releasingTimeStop) {
               if (!canUseStandSkills(player)) {
                  stopAllHeld(player, state, false);
               } else {
                  boolean stoppedMode = TheWorldTimeStopManager.isOwner(player);
                  if (stoppedMode) {
                     handleStoppedTimeInput(player, state, slot, action, aimStart, aimDirection);
                  } else {
                     handleNormalInput(player, state, slot, action, aimStart, aimDirection, aimedEntityId);
                  }
               }
            }
         }
      }
   }

   private static void handleNormalInput(
      ServerPlayer player, TheWorldCombatRuntime.State state, int slot, byte action, Vec3 aimStart, Vec3 aimDirection, int aimedEntityId
   ) {
      switch (slot) {
         case 1:
            if (action == 0 && state.normalCooldowns[1] <= 0 && !state.isBusy()) {
               state.normalCooldowns[1] = 70;
               boolean damagedTarget = TheWorldCombatHandler.teleport(player, aimStart, aimDirection, aimedEntityId);
               StandActionState teleportState = damagedTarget ? StandActionState.TELEPORT_ATTACK : StandActionState.TELEPORT;
               state.transientActionTicks = teleportState.durationTicks();
               StandManager.setOwnedStandState(player, teleportState);
               TheWorldSoundManager.playTeleport(player);
            }
            break;
         case 2:
            if (action == 0 && state.normalCooldowns[2] <= 0 && !state.isBusy()) {
               state.normalCooldowns[2] = 140;
               state.counterReadyTicks = 40;
               StandManager.setOwnedStandState(player, StandActionState.COUNTER_READY);
               TheWorldSoundManager.playCheckmateReady(player);
            }
            break;
         case 3:
            handleRushInput(player, state, 1, action);
            break;
         case 4:
            handleRushInput(player, state, 2, action);
            break;
         case 5:
            handleTimeStopChargeInput(player, state, action);
      }
   }

   private static void handleStoppedTimeInput(ServerPlayer player, TheWorldCombatRuntime.State state, int slot, byte action, Vec3 aimStart, Vec3 aimDirection) {
      switch (slot) {
         case 1:
            if (action == 0 && state.stoppedCooldowns[1] <= 0 && !state.isBusy()) {
               state.stoppedCooldowns[1] = 28;
               state.strongAttackAge = 1;
               state.transientActionTicks = 26;
               StandManager.setOwnedStandState(player, StandActionState.STRONG_ATTACK);
               TheWorldSoundManager.playStrongAttack(player);
            }
            break;
         case 2:
            if (action == 1 && state.stoppedCooldowns[2] <= 0 && !state.isBusy()) {
               state.knifeCharging = true;
               state.knifeChargeTicks = 0;
            } else if (action == 2 && state.knifeCharging) {
               releaseKnife(player, state, aimStart, aimDirection);
            }
            break;
         case 3:
            handleRushInput(player, state, 1, action);
            break;
         case 4:
            handleRushInput(player, state, 2, action);
            break;
         case 5:
            if (action == 0 && state.stoppedCooldowns[5] <= 0 && !state.isBusy() && TheWorldRoadRollerSequence.start(player)) {
               state.stoppedCooldowns[5] = 900;
               TheWorldSoundManager.playRoadRoller(player);
            }
      }
   }

   private static void handleRushInput(ServerPlayer player, TheWorldCombatRuntime.State state, int requestedType, byte action) {
      int slot = requestedType == 1 ? 3 : 4;
      if (action != 1) {
         if (action == 2 && state.rushType == requestedType) {
            stopRush(player, state, true);
         }
      } else {
         boolean counterTimeStop = TheWorldTimeStopManager.isOwner(player)
            && TheWorldTimeStopManager.getReason(player.serverLevel()) == TheWorldTimeStopManager.Reason.COUNTER;
         boolean blockedByOtherAction = state.timeStopCharging || state.knifeCharging || state.transientActionTicks > 0 && !counterTimeStop;
         if (state.normalCooldowns[slot] > 0 || blockedByOtherAction || state.rushType != 0) {
            return;
         }

         if (counterTimeStop) {
            state.transientActionTicks = 0;
         }

         state.rushType = requestedType;
         state.rushTicks = 0;
         StandManager.setOwnedStandState(player, requestedType == 1 ? StandActionState.PUNCH_RUSH : StandActionState.KICK_RUSH);
         TheWorldSoundManager.startRush(player, requestedType);
      }
   }

   private static void handleTimeStopChargeInput(ServerPlayer player, TheWorldCombatRuntime.State state, byte action) {
      if (action == 1) {
         if (state.normalCooldowns[5] > 0 || state.isBusy() || TheWorldTimeStopManager.isActive(player.serverLevel())) {
            return;
         }

         state.timeStopCharging = true;
         state.timeStopHoldTicks = 0;
         state.timeStopChargeTicks = 0;
         state.timeStopCastAge = 0;
         StandManager.setOwnedStandState(player, StandActionState.TIME_STOP_CAST);
         TheWorldSoundManager.playTimeStopPress(player);
         TheWorldSoundManager.startTimeStopHold(player);
      } else if (action == 2 && state.timeStopCharging) {
         int duration = Math.min(240, state.timeStopChargeTicks);
         activateChargedTimeStop(player, state, duration, false);
      }
   }

   public static void tickPlayer(ServerPlayer player) {
      if (player != null) {
         TheWorldCombatRuntime.State state = state(player);
         StandBarrageMiningSystem.tickSavedCracks(player);
         if (!TheWorldTimeStopManager.isFrozen(player)) {
            tickCooldowns(state.normalCooldowns);
            tickCooldowns(state.stoppedCooldowns);
            if (StandManager.ownsTheWorld(player) && !TheWorldRoadRollerSequence.isActive(player)) {
               TheWorldRoadRollerSequence.repairStalePlayerPhysics(player);
            }

            if (!canUseStandSkills(player)) {
               releaseOwnerMovementLock(player, state);
               stopAllHeld(player, state, true);
            } else if (TheWorldRoadRollerSequence.isActive(player)) {
               TheWorldRoadRollerSequence.tick(player);
            } else {
               updateOwnerMovementLock(player, state);
               if (state.counterReadyTicks > 0) {
                  state.counterReadyTicks--;
                  if (state.counterReadyTicks <= 0) {
                     StandManager.setOwnedStandState(player, StandActionState.IDLE);
                  }
               }

               if (state.timeStopCharging) {
                  state.timeStopCastAge = Math.min(95, state.timeStopCastAge + 1);
                  state.timeStopHoldTicks = Math.min(65, state.timeStopHoldTicks + 1);
                  state.timeStopChargeTicks = TheWorldBalance.timeStopDurationForHoldTicks(state.timeStopHoldTicks);
                  if (state.timeStopHoldTicks >= 65) {
                     activateChargedTimeStop(player, state, 240, true);
                  }
               } else if (state.timeStopCastAge > 0) {
                  state.timeStopCastAge++;
                  if (state.timeStopCastAge > 95) {
                     state.timeStopCastAge = 0;
                  }
               }

               if (state.knifeCharging) {
                  state.knifeChargeTicks = Math.min(30, state.knifeChargeTicks + 1);
               }

               if (state.strongAttackAge > 0) {
                  if (state.strongAttackAge == 4) {
                     TheWorldCombatHandler.executeStrongAttack(player);
                  }

                  state.strongAttackAge++;
                  if (state.strongAttackAge > 26) {
                     state.strongAttackAge = 0;
                  }
               }

               if (state.knifeThrowAge > 0) {
                  if (state.knifeThrowAge == 1) {
                     TheWorldCombatHandler.throwKnife(player, state.pendingKnifeChargeTicks, state.pendingKnifeAimStart, state.pendingKnifeAimDirection);
                  }

                  state.knifeThrowAge++;
                  if (state.knifeThrowAge > StandActionState.KNIFE_THROW.durationTicks()) {
                     state.knifeThrowAge = 0;
                     state.pendingKnifeChargeTicks = 0;
                     state.pendingKnifeAimStart = Vec3.ZERO;
                     state.pendingKnifeAimDirection = Vec3.ZERO;
                  }
               }

               if (state.transientActionTicks > 0) {
                  state.transientActionTicks--;
               }

               if (state.rushType != 0) {
                  state.rushTicks++;
                  TheWorldCombatHandler.blockIncomingProjectiles(player);
                  if (state.rushTicks % 1 == 0) {
                     TheWorldCombatHandler.executeRushHit(player, state.rushType == 2);
                  }

                  StandBarrageMiningSystem.tick(
                     player, state.rushType == 2 ? StandBarrageMiningSystem.BarrageShape.KICK : StandBarrageMiningSystem.BarrageShape.PUNCH
                  );
                  if (state.rushTicks >= 100) {
                     stopRush(player, state, true);
                  }
               }
            }
         }
      }
   }

   public static boolean tryTriggerCounter(ServerPlayer player, DamageSource source) {
      if (player != null && source != null && canUseStandSkills(player)) {
         TheWorldCombatRuntime.State state = STATES.get(player.getUUID());
         if (state != null && state.counterReadyTicks > 0) {
            LivingEntity attacker = resolveAttacker(source);
            if (attacker != null && attacker != player && attacker.isAlive()) {
               state.counterReadyTicks = 0;
               stopAllHeld(player, state, false);
               state.transientActionTicks = StandActionState.COUNTER_ATTACK.durationTicks();
               StandManager.setOwnedStandState(player, StandActionState.COUNTER_ATTACK);
               if (!TheWorldTimeStopManager.start(player, 24, TheWorldTimeStopManager.Reason.COUNTER)) {
                  state.transientActionTicks = 0;
                  StandManager.setOwnedStandState(player, StandActionState.IDLE);
                  return false;
               } else {
                  TheWorldSoundManager.playCheckmateTimeStop(player);
                  TheWorldCombatHandler.surroundWithCounterKnives(player, attacker);
                  TheWorldSoundManager.playCheckmateKnives(player);
                  return true;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void onTimeStopEnded(ServerPlayer owner) {
      if (owner != null) {
         TheWorldCombatRuntime.State state = STATES.get(owner.getUUID());
         if (state != null) {
            state.knifeCharging = false;
            state.knifeChargeTicks = 0;
            if (state.pendingTimeStopCooldownTicks > 0) {
               int appliedCooldown = Math.max(state.normalCooldowns[5], state.pendingTimeStopCooldownTicks);
               state.normalCooldowns[5] = appliedCooldown;
               state.timeStopCooldownTotalTicks = Math.max(1, appliedCooldown);
               state.pendingTimeStopCooldownTicks = 0;
            }

            AbstractStandEntity stand = StandManager.findOwnedStand(owner);
            StandActionState current = stand == null ? StandActionState.IDLE : stand.getActionState();
            if (current != StandActionState.TIME_STOP_SHORT && current != StandActionState.TIME_STOP_CAST) {
               StandManager.setOwnedStandState(owner, switch (state.rushType) {
                  case 1 -> StandActionState.PUNCH_RUSH;
                  case 2 -> StandActionState.KICK_RUSH;
                  default -> StandActionState.IDLE;
               });
            }
         }
      }
   }

   public static void sendSync(ServerPlayer player) {
      if (player != null) {
         TheWorldCombatRuntime.State state = state(player);
         boolean stoppedMode = TheWorldTimeStopManager.isOwner(player);
         int[] selectedCooldowns = new int[6];
         int[] totals = new int[6];
         if (stoppedMode) {
            selectedCooldowns[1] = state.stoppedCooldowns[1];
            selectedCooldowns[2] = state.stoppedCooldowns[2];
            selectedCooldowns[3] = state.normalCooldowns[3];
            selectedCooldowns[4] = state.normalCooldowns[4];
            selectedCooldowns[5] = state.stoppedCooldowns[5];
            totals[1] = 28;
            totals[2] = 10;
            totals[3] = 90;
            totals[4] = 90;
            totals[5] = 900;
         } else {
            System.arraycopy(state.normalCooldowns, 0, selectedCooldowns, 0, selectedCooldowns.length);

            for (int slot = 1; slot <= 5; slot++) {
               totals[slot] = TheWorldBalance.skillCooldown(slot);
            }

            totals[5] = state.timeStopCooldownTotalTicks;
         }

         ServerLevel level = player.serverLevel();
         boolean globalActive = TheWorldTimeStopManager.isActive(level);
         UUID owner = TheWorldTimeStopManager.getOwner(level);
         ModNetwork.sendTheWorldSync(
            player,
            selectedCooldowns,
            totals,
            StandManager.ownsAnyStand(player),
            state.timeStopCharging,
            state.timeStopChargeTicks,
            state.knifeCharging,
            state.knifeChargeTicks,
            state.counterReadyTicks,
            state.rushType,
            globalActive,
            globalActive && TheWorldTimeStopManager.getReason(level) == TheWorldTimeStopManager.Reason.COUNTER,
            owner,
            TheWorldTimeStopManager.getRemainingTicks(level),
            TheWorldTimeStopManager.getTotalTicks(level)
         );
      }
   }

   public static boolean isActionLocked(ServerPlayer player) {
      TheWorldCombatRuntime.State state = player == null ? null : STATES.get(player.getUUID());
      return state != null && state.timeStopCharging || TheWorldRoadRollerSequence.isActive(player);
   }

   public static boolean isRushActive(ServerPlayer player) {
      TheWorldCombatRuntime.State state = player == null ? null : STATES.get(player.getUUID());
      return state != null && state.rushType != 0;
   }

   public static boolean isTimeStopSuperArmor(LivingEntity entity) {
      if (!(entity instanceof ServerPlayer player)) {
         return false;
      } else {
         TheWorldCombatRuntime.State state = STATES.get(player.getUUID());
         return state != null && state.timeStopCastAge >= 60 && state.timeStopCastAge <= 95;
      }
   }

   public static void cancelCombatActions(ServerPlayer player) {
      cancelCombatActions(player, true);
   }

   public static void cancelCombatActionsPreservingTimeStop(ServerPlayer player) {
      cancelCombatActions(player, false);
   }

   private static void cancelCombatActions(ServerPlayer player, boolean finishOwnedTimeStop) {
      if (player != null) {
         TheWorldCombatRuntime.State state = STATES.get(player.getUUID());
         if (state != null) {
            stopAllHeld(player, state, true);
         }

         TheWorldRoadRollerSequence.cancel(player);
         if (finishOwnedTimeStop && TheWorldTimeStopManager.isOwner(player)) {
            TheWorldTimeStopManager.finish(player);
         }
      }
   }

   public static void clear(ServerPlayer player) {
      if (player != null) {
         cancelCombatActions(player);
         StandBarrageMiningSystem.clear(player);
         STATES.remove(player.getUUID());
      }
   }

   private static void activateChargedTimeStop(ServerPlayer player, TheWorldCombatRuntime.State state, int durationTicks, boolean fullCharge) {
      int duration = Math.max(0, Math.min(240, durationTicks));
      state.timeStopCharging = false;
      state.timeStopHoldTicks = 0;
      state.timeStopChargeTicks = 0;
      TheWorldSoundManager.stopTimeStopHold(player);
      if (duration <= 0) {
         state.timeStopCastAge = 0;
         StandManager.setOwnedStandState(player, StandActionState.IDLE);
      } else {
         if (!fullCharge) {
            state.timeStopCastAge = 0;
            StandManager.setOwnedStandState(player, StandActionState.TIME_STOP_SHORT);
         }

         if (TheWorldTimeStopManager.start(player, duration, TheWorldTimeStopManager.Reason.NORMAL, fullCharge ? 30 : 0)) {
            state.pendingTimeStopCooldownTicks = TheWorldBalance.timeStopCooldownForDurationTicks(duration);
            TheWorldSoundManager.playTimeStop(player);
            ModNetwork.sendTheWorldTimeStopVfx(player, fullCharge, duration);
            releaseOwnerMovementLock(player, state);
         } else {
            state.timeStopCastAge = 0;
            StandManager.setOwnedStandState(player, StandActionState.IDLE);
         }
      }
   }

   private static void releaseKnife(ServerPlayer player, TheWorldCombatRuntime.State state, Vec3 aimStart, Vec3 aimDirection) {
      state.knifeCharging = false;
      state.stoppedCooldowns[2] = 10;
      state.pendingKnifeChargeTicks = state.knifeChargeTicks;
      state.pendingKnifeAimStart = aimStart == null ? Vec3.ZERO : aimStart;
      state.pendingKnifeAimDirection = aimDirection == null ? Vec3.ZERO : aimDirection;
      state.knifeChargeTicks = 0;
      state.knifeThrowAge = 1;
      StandActionState knifeThrowState = StandActionState.KNIFE_THROW;
      if (TheWorldTimeStopManager.getReason(player.serverLevel()) == TheWorldTimeStopManager.Reason.NORMAL) {
         knifeThrowState = state.nextNormalKnifeAnimationSecond ? StandActionState.NORMAL_KNIFE_THROW_2 : StandActionState.NORMAL_KNIFE_THROW_1;
         state.nextNormalKnifeAnimationSecond = !state.nextNormalKnifeAnimationSecond;
      }

      state.transientActionTicks = knifeThrowState.durationTicks();
      StandManager.setOwnedStandState(player, knifeThrowState);
      TheWorldSoundManager.playTimeStopKnives(player);
   }

   private static void stopRush(ServerPlayer player, TheWorldCombatRuntime.State state, boolean startCooldown) {
      int endedType = state.rushType;
      TheWorldSoundManager.stopRush(player, endedType);
      state.rushType = 0;
      state.rushTicks = 0;
      StandBarrageMiningSystem.pause(player);
      if (startCooldown && endedType != 0) {
         int slot = endedType == 1 ? 3 : 4;
         state.normalCooldowns[slot] = Math.max(state.normalCooldowns[slot], 90);
      }

      StandManager.setOwnedStandState(player, StandActionState.IDLE);
   }

   private static void stopAllHeld(ServerPlayer player, TheWorldCombatRuntime.State state, boolean resetStand) {
      TheWorldRoadRollerSequence.cancel(player);
      TheWorldSoundManager.stopTimeStopHold(player);
      TheWorldSoundManager.stopRush(player, state.rushType);
      state.timeStopCharging = false;
      state.timeStopHoldTicks = 0;
      state.timeStopChargeTicks = 0;
      state.timeStopCastAge = 0;
      state.knifeCharging = false;
      state.knifeChargeTicks = 0;
      state.pendingKnifeChargeTicks = 0;
      state.pendingKnifeAimStart = Vec3.ZERO;
      state.pendingKnifeAimDirection = Vec3.ZERO;
      state.knifeThrowAge = 0;
      state.strongAttackAge = 0;
      state.transientActionTicks = 0;
      state.counterReadyTicks = 0;
      if (state.rushType != 0) {
         state.rushType = 0;
         state.rushTicks = 0;
      }

      StandBarrageMiningSystem.pause(player);
      releaseOwnerMovementLock(player, state);
      if (resetStand) {
         StandManager.cancelCombatActions(player);
      }
   }

   private static boolean canUseStandSkills(ServerPlayer player) {
      if (player != null && player.isAlive() && !player.isSpectator() && CombatModeData.isCombatMode(player)) {
         AbstractStandEntity stand = StandManager.findOwnedStand(player);
         return stand != null && stand.getActionState() != StandActionState.DESUMMONING;
      } else {
         return false;
      }
   }

   private static LivingEntity resolveAttacker(DamageSource source) {
      Entity sourceEntity = source.getEntity();
      if (sourceEntity instanceof LivingEntity) {
         return (LivingEntity)sourceEntity;
      } else {
         Entity direct = source.getDirectEntity();
         return direct instanceof LivingEntity ? (LivingEntity)direct : null;
      }
   }

   private static void tickCooldowns(int[] cooldowns) {
      for (int slot = 1; slot <= 5; slot++) {
         if (cooldowns[slot] > 0) {
            cooldowns[slot]--;
         }
      }
   }

   private static void updateOwnerMovementLock(ServerPlayer player, TheWorldCombatRuntime.State state) {
      AbstractStandEntity stand = StandManager.findOwnedStand(player);
      StandActionState action = stand == null ? StandActionState.IDLE : stand.getActionState();
      int actionTick = stand == null ? 0 : stand.getActionTick();
      boolean timeStopRecovery = TheWorldTimeStopManager.isOwner(player)
         && (action == StandActionState.TIME_STOP_CAST || action == StandActionState.TIME_STOP_SHORT);
      boolean shouldLock = state.knifeCharging || action.locksOwnerMovement() && !timeStopRecovery;
      if (!shouldLock) {
         releaseOwnerMovementLock(player, state);
      } else {
         boolean newLockSession = !state.movementLockActive
            || action != state.movementLockAction
            || state.knifeCharging != state.movementLockKnifeCharging
            || actionTick < state.movementLockLastActionTick;
         if (newLockSession) {
            state.movementLockActive = true;
            state.movementLockX = player.getX();
            state.movementLockY = player.getY();
            state.movementLockZ = player.getZ();
         }

         state.movementLockAction = action;
         state.movementLockKnifeCharging = state.knifeCharging;
         state.movementLockLastActionTick = actionTick;
         ServerPlayerMovementLock.apply(player, state.movementLockX, state.movementLockY, state.movementLockZ);
      }
   }

   public static void onStandActionStateChanged(ServerPlayer player) {
      if (player != null) {
         updateOwnerMovementLock(player, state(player));
         AbstractStandEntity stand = StandManager.findOwnedStand(player);
         if (stand instanceof TheWorldStandEntity && stand.getActionState().isComboAttack()) {
            TheWorldSoundManager.playBasicAttack(player, stand.getActionState());
         }
      }
   }

   private static void releaseOwnerMovementLock(ServerPlayer player, TheWorldCombatRuntime.State state) {
      if (state != null) {
         if (state.movementLockActive) {
            ServerPlayerMovementLock.release(player);
         }

         state.movementLockActive = false;
         state.movementLockX = 0.0;
         state.movementLockY = 0.0;
         state.movementLockZ = 0.0;
         state.movementLockAction = StandActionState.IDLE;
         state.movementLockKnifeCharging = false;
         state.movementLockLastActionTick = 0;
      }
   }

   private static TheWorldCombatRuntime.State state(ServerPlayer player) {
      return STATES.computeIfAbsent(player.getUUID(), ignored -> new TheWorldCombatRuntime.State());
   }

   private static final class State {
      private final int[] normalCooldowns = new int[6];
      private final int[] stoppedCooldowns = new int[6];
      private boolean timeStopCharging;
      private int timeStopHoldTicks;
      private int timeStopChargeTicks;
      private int timeStopCastAge;
      private int pendingTimeStopCooldownTicks;
      private int timeStopCooldownTotalTicks = 600;
      private boolean knifeCharging;
      private int knifeChargeTicks;
      private int pendingKnifeChargeTicks;
      private Vec3 pendingKnifeAimStart = Vec3.ZERO;
      private Vec3 pendingKnifeAimDirection = Vec3.ZERO;
      private int knifeThrowAge;
      private boolean nextNormalKnifeAnimationSecond;
      private int strongAttackAge;
      private int transientActionTicks;
      private int counterReadyTicks;
      private int rushType;
      private int rushTicks;
      private boolean movementLockActive;
      private double movementLockX;
      private double movementLockY;
      private double movementLockZ;
      private StandActionState movementLockAction = StandActionState.IDLE;
      private boolean movementLockKnifeCharging;
      private int movementLockLastActionTick;

      private boolean isBusy() {
         return this.rushType != 0 || this.timeStopCharging || this.knifeCharging || this.transientActionTicks > 0;
      }
   }
}
