package com.jojo.mod.client.stand;

import com.jojo.mod.client.effect.TheWorldTimeStopVfx;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.event.TuskTimeStopResistanceClientHandler;
import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.network.S2CTheWorldCombatPacket;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.theworld.TheWorldTimeStopOwnerRelation;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class TheWorldClientData {
   private static final int[] cooldownTicks = new int[6];
   private static final int[] previousCooldownTicks = new int[6];
   private static final int[] cooldownTotals = new int[6];
   private static final int[] pressTicks = new int[6];
   private static final int[] previousPressTicks = new int[6];
   private static final boolean[] heldSlots = new boolean[6];
   private static boolean timeStopCharging;
   private static int timeStopChargeTicks;
   private static boolean knifeCharging;
   private static int knifeChargeTicks;
   private static int counterReadyTicks;
   private static int rushType;
   private static boolean timeStopActive;
   private static boolean counterTimeStop;
   private static UUID timeStopOwner;
   private static boolean localPlayerIsTimeStopOwner;
   private static int timeStopOwnerEntityId = -1;
   private static int timeStopOwnerStandEntityId = -1;
   private static int timeStopRemainingTicks;
   private static int previousTimeStopRemainingTicks;
   private static int timeStopTotalTicks;

   private TheWorldClientData() {
   }

   public static void reset() {
      TheWorldTimeStopVfx.reset();
      StandClientState.resetOwnership();

      for (int i = 0; i < 6; i++) {
         cooldownTicks[i] = 0;
         previousCooldownTicks[i] = 0;
         cooldownTotals[i] = 0;
         pressTicks[i] = 0;
         previousPressTicks[i] = 0;
         heldSlots[i] = false;
      }

      timeStopCharging = false;
      timeStopChargeTicks = 0;
      knifeCharging = false;
      knifeChargeTicks = 0;
      counterReadyTicks = 0;
      rushType = 0;
      timeStopActive = false;
      counterTimeStop = false;
      timeStopOwner = null;
      localPlayerIsTimeStopOwner = false;
      timeStopOwnerEntityId = -1;
      timeStopOwnerStandEntityId = -1;
      timeStopRemainingTicks = 0;
      previousTimeStopRemainingTicks = 0;
      timeStopTotalTicks = 0;
   }

   public static void apply(S2CTheWorldCombatPacket packet) {
      StandClientState.setLocalStandOwned(packet.standOwned());
      int[] incoming = packet.cooldownTicks();
      int[] totals = packet.cooldownTotalTicks();

      for (int slot = 1; slot <= 5; slot++) {
         cooldownTicks[slot] = incoming[slot];
         previousCooldownTicks[slot] = incoming[slot];
         cooldownTotals[slot] = Math.max(incoming[slot], totals[slot]);
      }

      boolean wasTimeStopCharging = timeStopCharging;
      timeStopCharging = packet.timeStopCharging();
      timeStopChargeTicks = packet.timeStopChargeTicks();
      if (wasTimeStopCharging && !timeStopCharging) {
         heldSlots[5] = false;
         pressTicks[5] = 0;
         previousPressTicks[5] = 0;
      }

      boolean wasKnifeCharging = knifeCharging;
      knifeCharging = packet.knifeCharging();
      knifeChargeTicks = packet.knifeChargeTicks();
      if (wasKnifeCharging && !knifeCharging) {
         clearSkillPressState(2);
      }

      counterReadyTicks = packet.counterReadyTicks();
      rushType = packet.rushType();
      counterTimeStop = packet.timeStopActive() && packet.counterTimeStop();
      if (packet.timeStopActive() && packet.localPlayerIsTimeStopOwner()) {
         localPlayerIsTimeStopOwner = true;
         Minecraft minecraft = Minecraft.getInstance();
         if (timeStopOwner == null) {
            timeStopOwner = packet.timeStopOwner();
         }

         if (timeStopOwnerEntityId < 0 && minecraft.player != null) {
            timeStopOwnerEntityId = minecraft.player.getId();
         }

         if (packet.timeStopOwnerStandEntityId() >= 0) {
            timeStopOwnerStandEntityId = packet.timeStopOwnerStandEntityId();
         }
      }

      previousTimeStopRemainingTicks = packet.timeStopRemainingTicks();
      timeStopRemainingTicks = packet.timeStopRemainingTicks();
      timeStopTotalTicks = packet.timeStopTotalTicks();
      if (counterTimeStop) {
         TheWorldTimeStopVfx.startCounterScreenEffect(packet.timeStopOwner(), timeStopOwnerEntityId, packet.timeStopOwnerStandEntityId(), timeStopTotalTicks);
      }

      TheWorldTimeStopVfx.syncRemainingTicks(timeStopRemainingTicks);
   }

   public static void clientTick() {
      for (int slot = 1; slot <= 5; slot++) {
         previousCooldownTicks[slot] = cooldownTicks[slot];
         if (cooldownTicks[slot] > 0) {
            cooldownTicks[slot]--;
         }

         previousPressTicks[slot] = pressTicks[slot];
         if (pressTicks[slot] > 0) {
            pressTicks[slot]--;
         }
      }

      previousTimeStopRemainingTicks = timeStopRemainingTicks;
      if (timeStopRemainingTicks > 0) {
         timeStopRemainingTicks--;
      }

      if (counterReadyTicks > 0) {
         counterReadyTicks--;
      }
   }

   public static void triggerSkillPress(int slot) {
      if (slot >= 1 && slot <= 5) {
         pressTicks[slot] = 6;
         previousPressTicks[slot] = 6;
      }
   }

   public static void startSkillHold(int slot) {
      if (slot >= 1 && slot <= 5) {
         heldSlots[slot] = true;
         triggerSkillPress(slot);
      }
   }

   public static void stopSkillHold(int slot) {
      if (slot >= 1 && slot <= 5) {
         heldSlots[slot] = false;
      }
   }

   private static void clearSkillPressState(int slot) {
      if (slot >= 1 && slot <= 5) {
         heldSlots[slot] = false;
         pressTicks[slot] = 0;
         previousPressTicks[slot] = 0;
      }
   }

   public static boolean isSkillHeld(int slot) {
      return slot >= 1 && slot <= 5 && heldSlots[slot];
   }

   public static float getPressPhase(int slot, float partialTick) {
      if (slot < 1 || slot > 5) {
         return -1.0F;
      } else if (pressTicks[slot] <= 0 && previousPressTicks[slot] <= 0) {
         return -1.0F;
      } else {
         float remaining = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousPressTicks[slot], (float)pressTicks[slot]);
         return Mth.clamp(1.0F - remaining / 6.0F, 0.0F, 1.0F);
      }
   }

   public static float getCooldownRemainingTicks(int slot, float partialTick) {
      return slot >= 1 && slot <= 5
         ? Math.max(0.0F, Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousCooldownTicks[slot], (float)cooldownTicks[slot]))
         : 0.0F;
   }

   public static float getCooldownProgress(int slot, float partialTick) {
      return slot >= 1 && slot <= 5 && cooldownTotals[slot] > 0
         ? Mth.clamp(1.0F - getCooldownRemainingTicks(slot, partialTick) / (float)cooldownTotals[slot], 0.0F, 1.0F)
         : 1.0F;
   }

   public static boolean isTimeStopCharging() {
      return timeStopCharging;
   }

   public static int getTimeStopChargeTicks() {
      return timeStopChargeTicks;
   }

   public static boolean isKnifeCharging() {
      return knifeCharging;
   }

   public static int getKnifeChargeTicks() {
      return knifeChargeTicks;
   }

   public static boolean isCounterReady() {
      return counterReadyTicks > 0;
   }

   public static int getRushType() {
      return rushType;
   }

   public static boolean isTimeStopActive() {
      return timeStopActive;
   }

   public static boolean isCounterTimeStop() {
      return counterTimeStop;
   }

   public static boolean isLocalTimeStopOwner() {
      if (!timeStopActive) {
         return false;
      } else {
         return matchesLocalPlayer(timeStopOwner, timeStopOwnerEntityId) ? true : localPlayerIsTimeStopOwner;
      }
   }

   public static void applyTimeStopAuthority(boolean active, UUID ownerUuid, int ownerEntityId, int ownerStandEntityId) {
      if (timeStopActive && !active) {
         TheWorldTimeStopVfx.finishTimeStop();
         clearSkillPressState(2);
      }

      timeStopActive = active;
      if (!active) {
         timeStopOwner = null;
         counterTimeStop = false;
         localPlayerIsTimeStopOwner = false;
         timeStopOwnerEntityId = -1;
         timeStopOwnerStandEntityId = -1;
      } else {
         timeStopOwner = ownerUuid;
         timeStopOwnerEntityId = ownerEntityId;
         timeStopOwnerStandEntityId = ownerStandEntityId;
         localPlayerIsTimeStopOwner = matchesLocalPlayer(ownerUuid, ownerEntityId);
      }
   }

   private static boolean matchesLocalPlayer(UUID ownerUuid, int ownerEntityId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         return ownerEntityId >= 0 && minecraft.player.getId() == ownerEntityId
            ? true
            : ownerUuid != null && ownerUuid.equals(minecraft.player.getUUID());
      }
   }

   public static boolean isFrozenByTimeStop() {
      return timeStopActive && !isLocalTimeStopOwner() && !TuskTimeStopResistanceClientHandler.canLocalPlayerMoveInStoppedTime();
   }

   public static boolean isTimeStopOwnerEntity(Entity entity) {
      if (timeStopActive && entity != null) {
         if (isDirectTimeStopOwnerActor(entity)) {
            return true;
         } else {
            for (Entity passenger : entity.getIndirectPassengers()) {
               if (isDirectTimeStopOwnerActor(passenger)) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean isDirectTimeStopOwnerActor(Entity entity) {
      if (entity == null) {
         return false;
      } else if (timeStopOwnerEntityId >= 0 && entity.getId() == timeStopOwnerEntityId) {
         return true;
      } else if (timeStopOwnerStandEntityId >= 0 && entity.getId() == timeStopOwnerStandEntityId) {
         return true;
      } else {
         if (entity instanceof ThrownKnifeEntity knife) {
            Entity knifeOwner = knife.getOwner();
            if (knifeOwner != null) {
               if (timeStopOwnerEntityId >= 0 && knifeOwner.getId() == timeStopOwnerEntityId) {
                  return true;
               }

               if (timeStopOwner != null && timeStopOwner.equals(knifeOwner.getUUID())) {
                  return true;
               }
            }
         }

         if (TheWorldTimeStopOwnerRelation.isDirectOwnerActor(timeStopOwner, entity)) {
            return true;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (isLocalTimeStopOwner() && minecraft.player != null) {
               if (entity == minecraft.player || entity.getUUID().equals(minecraft.player.getUUID())) {
                  return true;
               }

               AbstractStandEntity localStand = StandClientState.getLocalStand();
               if (localStand != null && entity.getId() == localStand.getId()) {
                  return true;
               }

               if (entity instanceof AbstractStandEntity stand && stand.getOwnerUuid().map(minecraft.player.getUUID()::equals).orElse(false)) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public static boolean shouldFreezeEntity(Entity entity) {
      if (timeStopActive && entity != null && !isTimeStopOwnerEntity(entity)) {
         if (TuskTimeStopResistanceClientHandler.canLocalPlayerMoveInStoppedTime()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
               if (entity == minecraft.player || entity.getUUID().equals(minecraft.player.getUUID())) {
                  return false;
               }

               AbstractStandEntity localStand = StandClientState.getLocalStand();
               if (localStand != null && entity.getId() == localStand.getId()) {
                  return false;
               }

               for (Entity passenger : entity.getIndirectPassengers()) {
                  if (passenger == minecraft.player || passenger.getUUID().equals(minecraft.player.getUUID())) {
                     return false;
                  }
               }
            }
         }

         return !TuskTimeStopHitClientSupport.shouldExemptClientEntity(entity);
      } else {
         return false;
      }
   }

   public static boolean isInputLocked() {
      return isFrozenByTimeStop() || RoadRollerClientMovement.isLocalSequenceActive();
   }

   public static float getTimeStopRemainingTicks(float partialTick) {
      return Math.max(0.0F, Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousTimeStopRemainingTicks, (float)timeStopRemainingTicks));
   }

   public static int getTimeStopTotalTicks() {
      return timeStopTotalTicks;
   }
}
