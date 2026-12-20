package com.jojo.mod.client.stand;

import com.jojo.mod.network.S2CSyncTuskDataPacket;
import java.util.Arrays;
import net.minecraft.util.Mth;

public final class TuskClientData {
   private static boolean owned;
   private static int unlockedAct;
   private static int currentAct;
   private static int rightNails;
   private static int leftNails;
   private static int rightRegenTicks;
   private static int prevRightRegenTicks;
   private static int leftRegenTicks;
   private static int prevLeftRegenTicks;
   private static boolean activeRightArm;
   private static byte skillLockState;
   private static final int[] cooldownTicks = new int[6];
   private static final int[] previousCooldownTicks = new int[6];
   private static final int[] cooldownTotalTicks = new int[6];
   private static final int[] pressTicks = new int[6];
   private static final int[] previousPressTicks = new int[6];
   private static final int PRESS_TICKS = 8;

   private TuskClientData() {
   }

   public static void set(S2CSyncTuskDataPacket packet) {
      int prevRight = rightNails;
      int prevLeft = leftNails;
      owned = packet.owned();
      unlockedAct = packet.unlockedAct();
      currentAct = packet.currentAct();
      rightNails = packet.rightNails();
      leftNails = packet.leftNails();
      if (rightNails >= 5 || rightNails > prevRight || (prevRight >= 5 && rightNails < 5)) {
         rightRegenTicks = 0;
         prevRightRegenTicks = 0;
      }
      if (leftNails >= 5 || leftNails > prevLeft || (prevLeft >= 5 && leftNails < 5)) {
         leftRegenTicks = 0;
         prevLeftRegenTicks = 0;
      }
      activeRightArm = packet.activeRightArm();
      skillLockState = packet.skillLockState();
      int primaryTotal = currentAct != 2 && currentAct != 3 ? 6 : 20;
      int volleyTotal = currentAct == 2 ? 100 : 40;
      setCooldown(1, packet.primaryCooldown(), primaryTotal);
      setCooldown(2, currentAct == 4 ? packet.act4RemoteRushCooldown() : packet.volleyCooldown(), currentAct == 4 ? 90 : volleyTotal);
      setCooldown(3, currentAct == 4 ? packet.act4BarrageCooldown() : packet.glideCooldown(), currentAct == 4 ? 90 : 100);
      StandClientState.setLocalStandOwned(packet.owned());
   }

   public static void clientTick() {
      for (int i = 1; i <= 5; i++) {
         previousCooldownTicks[i] = cooldownTicks[i];
         if (cooldownTicks[i] > 0) {
            cooldownTicks[i]--;
         }

         previousPressTicks[i] = pressTicks[i];
         if (pressTicks[i] > 0) {
            pressTicks[i]--;
         }
      }

      int threshold = currentAct <= 1 ? 30 : 100;
      if (owned && rightNails < 5) {
         prevRightRegenTicks = rightRegenTicks;
         rightRegenTicks = Math.min(threshold - 1, rightRegenTicks + 1);
      } else {
         prevRightRegenTicks = 0;
         rightRegenTicks = 0;
      }
      if (owned && leftNails < 5) {
         prevLeftRegenTicks = leftRegenTicks;
         leftRegenTicks = Math.min(threshold - 1, leftRegenTicks + 1);
      } else {
         prevLeftRegenTicks = 0;
         leftRegenTicks = 0;
      }
   }

   public static void reset() {
      owned = false;
      unlockedAct = 0;
      currentAct = 0;
      rightNails = 0;
      leftNails = 0;
      rightRegenTicks = 0;
      prevRightRegenTicks = 0;
      leftRegenTicks = 0;
      prevLeftRegenTicks = 0;
      activeRightArm = true;
      skillLockState = 0;
      Arrays.fill(cooldownTicks, 0);
      Arrays.fill(previousCooldownTicks, 0);
      Arrays.fill(cooldownTotalTicks, 0);
      Arrays.fill(pressTicks, 0);
      Arrays.fill(previousPressTicks, 0);
   }

   public static void triggerPress(int slot) {
      if (slot >= 1 && slot <= 5) {
         pressTicks[slot] = 8;
         previousPressTicks[slot] = 8;
      }
   }

   public static float getPressPhase(int slot, float partialTick) {
      if (slot >= 1 && slot <= 5) {
         float ticks = Mth.lerp(partialTick, (float)previousPressTicks[slot], (float)pressTicks[slot]);
         return ticks <= 0.0F ? -1.0F : 1.0F - Mth.clamp(ticks / 8.0F, 0.0F, 1.0F);
      } else {
         return -1.0F;
      }
   }

   public static float getCooldownRemainingTicks(int slot, float partialTick) {
      return !usesCooldown(slot) ? 0.0F : Math.max(0.0F, Mth.lerp(partialTick, (float)previousCooldownTicks[slot], (float)cooldownTicks[slot]));
   }

   public static float getCooldownProgress(int slot, float partialTick) {
      return usesCooldown(slot) && cooldownTotalTicks[slot] > 0
         ? 1.0F - Mth.clamp(getCooldownRemainingTicks(slot, partialTick) / (float)cooldownTotalTicks[slot], 0.0F, 1.0F)
         : 1.0F;
   }

   public static int getCooldownTicks(int slot) {
      return usesCooldown(slot) ? Math.max(0, cooldownTicks[slot]) : 0;
   }

   private static void setCooldown(int slot, int remaining, int total) {
      if (slot >= 1 && slot <= 5) {
         cooldownTicks[slot] = Math.max(0, remaining);
         previousCooldownTicks[slot] = cooldownTicks[slot];
         cooldownTotalTicks[slot] = Math.max(cooldownTicks[slot], Math.max(0, total));
      }
   }

   private static boolean usesCooldown(int slot) {
      return slot >= 1 && slot <= 5
         ? (currentAct == 1 || currentAct == 2) && slot <= 3 || currentAct == 3 && slot == 1 || currentAct == 4 && (slot == 2 || slot == 3)
         : false;
   }

   public static boolean isOwned() {
      return owned;
   }

   public static int getUnlockedAct() {
      return unlockedAct;
   }

   public static int getCurrentAct() {
      return currentAct;
   }

   public static int getRightNails() {
      return rightNails;
   }

   public static int getLeftNails() {
      return leftNails;
   }

   public static int getTotalNails() {
      return rightNails + leftNails;
   }

   public static float getRightRegenProgress(float partialTick) {
      if (rightNails >= 5) {
         return 1.0F;
      }
      float threshold = currentAct <= 1 ? 30.0F : 100.0F;
      float ticks = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)prevRightRegenTicks, (float)rightRegenTicks);
      return Mth.clamp(ticks / threshold, 0.0F, 1.0F);
   }

   public static float getLeftRegenProgress(float partialTick) {
      if (leftNails >= 5) {
         return 1.0F;
      }
      float threshold = currentAct <= 1 ? 30.0F : 100.0F;
      float ticks = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)prevLeftRegenTicks, (float)leftRegenTicks);
      return Mth.clamp(ticks / threshold, 0.0F, 1.0F);
   }

   public static boolean isActiveRightArm() {
      return activeRightArm;
   }

   public static byte getSkillLockState() {
      return skillLockState;
   }

   public static boolean isSkillInputLocked() {
      return skillLockState != 0;
   }

   public static boolean isSummonSkillLocked() {
      return skillLockState == 1;
   }

   public static boolean isAct4XSkillLocked() {
      return skillLockState == 2;
   }

   public static boolean isAct4VSkillLocked() {
      return skillLockState == 3;
   }

   public static boolean isHerbalTeaSkillLocked() {
      return skillLockState == 4;
   }
}
