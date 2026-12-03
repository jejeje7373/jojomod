package com.jojo.mod.client.vampire;

import com.jojo.mod.client.camera.VampireBloodsuckingCutsceneCamera;
import com.jojo.mod.client.camera.VampireWeakUltimateCutsceneCamera;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.client.stand.TuskClientData;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public final class VampireClientData {
   public static final int HUD_TRANSITION_MAX_TICKS = 10;
   public static final int CUTSCENE_HUD_TRANSITION_MAX_TICKS = 8;
   public static final int SKILL_PRESS_ANIMATION_TICKS = 8;
   private static boolean vampire = false;
   private static boolean combatMode = false;
   private static int comboIndex = 0;
   private static int attackCooldown = 0;
   private static int attackMoveLockTicks = 0;
   private static int stateAnimationLockTicks = 0;
   private static int localStunTicks = 0;
   private static int previousHudTransitionTicks = 0;
   private static int hudTransitionTicks = 0;
   private static int previousCutsceneHudTransitionTicks = 8;
   private static int cutsceneHudTransitionTicks = 8;
   private static boolean act4VHudSuppressionLatched = false;
   private static int act4VHudSuppressionPendingTicks = 0;
   private static int act4VHudSuppressionReleaseGraceTicks = 0;
   private static final int ACT4_V_HUD_START_CONFIRM_TICKS = 20;
   private static final int ACT4_V_HUD_RELEASE_GRACE_TICKS = 10;
   private static final int[] skillCooldownTicks = new int[6];
   private static final int[] previousSkillCooldownTicks = new int[6];
   private static final int[] skillCooldownTotalTicks = new int[6];
   private static final int[] skillPressTicks = new int[6];
   private static final int[] previousSkillPressTicks = new int[6];

   private VampireClientData() {
   }

   public static void reset() {
      vampire = false;
      combatMode = false;
      comboIndex = 0;
      attackCooldown = 0;
      attackMoveLockTicks = 0;
      stateAnimationLockTicks = 0;
      localStunTicks = 0;
      previousHudTransitionTicks = 0;
      hudTransitionTicks = 0;
      previousCutsceneHudTransitionTicks = 8;
      cutsceneHudTransitionTicks = 8;
      act4VHudSuppressionLatched = false;
      act4VHudSuppressionPendingTicks = 0;
      act4VHudSuppressionReleaseGraceTicks = 0;

      for (int slot = 0; slot < skillCooldownTicks.length; slot++) {
         skillCooldownTicks[slot] = 0;
         previousSkillCooldownTicks[slot] = 0;
         skillCooldownTotalTicks[slot] = 0;
         skillPressTicks[slot] = 0;
         previousSkillPressTicks[slot] = 0;
      }
   }

   public static boolean isVampire() {
      return vampire;
   }

   public static boolean isCombatMode() {
      return combatMode;
   }

   public static int getComboIndex() {
      return comboIndex;
   }

   public static int getAttackCooldown() {
      return attackCooldown;
   }

   public static int getAttackMoveLockTicks() {
      return attackMoveLockTicks;
   }

   public static boolean isStateAnimationLocked() {
      return stateAnimationLockTicks > 0;
   }

   public static boolean isLocallyStunned() {
      return localStunTicks > 0;
   }

   public static void setLocalStunTicks(int ticks) {
      if (ticks <= 0) {
         localStunTicks = 0;
      } else {
         localStunTicks = Math.max(localStunTicks, ticks);
      }
   }

   public static boolean shouldRenderCombatHud() {
      return vampire && hudTransitionTicks > 0;
   }

   public static boolean shouldTransformVanillaCombatHud() {
      return vampire && hudTransitionTicks > 0;
   }

   public static float getCombatHudProgress(float partialTick) {
      float interpolated = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousHudTransitionTicks, (float)hudTransitionTicks);
      return Mth.clamp(interpolated / 10.0F, 0.0F, 1.0F);
   }

   public static float getCutsceneSkillHudProgress(float partialTick) {
      float interpolated = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousCutsceneHudTransitionTicks, (float)cutsceneHudTransitionTicks);
      float raw = Mth.clamp(interpolated / 8.0F, 0.0F, 1.0F);
      return raw * raw * (3.0F - 2.0F * raw);
   }

   public static void set(
      boolean vampire, boolean combatMode, int comboIndex, int attackCooldown, int attackMoveLockTicks, int[] cooldownTicks, int[] cooldownTotalTicks
   ) {
      boolean wasCombatMode = VampireClientData.combatMode;
      VampireClientData.vampire = vampire;
      VampireClientData.combatMode = combatMode;
      VampireClientData.comboIndex = Math.max(0, comboIndex);
      VampireClientData.attackCooldown = Math.max(0, attackCooldown);
      VampireClientData.attackMoveLockTicks = vampire && combatMode ? Math.max(0, attackMoveLockTicks) : 0;
      setSkillCooldowns(cooldownTicks, cooldownTotalTicks);
      if (!vampire || !combatMode) {
         stateAnimationLockTicks = 0;
      } else if (!wasCombatMode) {
         stateAnimationLockTicks = Math.max(stateAnimationLockTicks, 2);
      }
   }

   private static void setSkillCooldowns(int[] cooldownTicks, int[] cooldownTotalTicks) {
      for (int slot = 1; slot <= 5; slot++) {
         int remaining = readArrayValue(cooldownTicks, slot);
         int total = readArrayValue(cooldownTotalTicks, slot);
         skillCooldownTicks[slot] = Math.max(0, remaining);
         previousSkillCooldownTicks[slot] = skillCooldownTicks[slot];
         skillCooldownTotalTicks[slot] = Math.max(skillCooldownTicks[slot], Math.max(0, total));
      }
   }

   private static int readArrayValue(int[] values, int index) {
      return values != null && index >= 0 && index < values.length ? values[index] : 0;
   }

   public static void clientTick() {
      previousHudTransitionTicks = hudTransitionTicks;
      if (vampire && combatMode) {
         hudTransitionTicks = Math.min(10, hudTransitionTicks + 1);
      } else {
         hudTransitionTicks = Math.max(0, hudTransitionTicks - 1);
      }

      previousCutsceneHudTransitionTicks = cutsceneHudTransitionTicks;
      boolean vampireCutsceneActive = vampire && combatMode && (VampireWeakUltimateCutsceneCamera.isActive() || VampireBloodsuckingCutsceneCamera.isActive());
      boolean cutsceneActive = vampireCutsceneActive
         || StandArrowUseSequence.isActive()
         || RoadRollerClientMovement.isLocalSequenceActive()
         || shouldSuppressSkillHudForAct4V();
      if (cutsceneActive) {
         cutsceneHudTransitionTicks = Math.max(0, cutsceneHudTransitionTicks - 1);
      } else {
         cutsceneHudTransitionTicks = Math.min(8, cutsceneHudTransitionTicks + 1);
      }

      for (int slot = 1; slot <= 5; slot++) {
         previousSkillCooldownTicks[slot] = skillCooldownTicks[slot];
         if (skillCooldownTicks[slot] > 0) {
            skillCooldownTicks[slot]--;
         }

         previousSkillPressTicks[slot] = skillPressTicks[slot];
         if (skillPressTicks[slot] > 0) {
            skillPressTicks[slot]--;
         }
      }

      if (attackCooldown > 0) {
         attackCooldown--;
      }

      if (attackMoveLockTicks > 0) {
         attackMoveLockTicks--;
      }

      if (stateAnimationLockTicks > 0) {
         stateAnimationLockTicks--;
      }

      if (localStunTicks > 0) {
         localStunTicks--;
      }
   }

   public static void beginAct4VSkillHudSuppression() {
      act4VHudSuppressionLatched = true;
      act4VHudSuppressionPendingTicks = 20;
      act4VHudSuppressionReleaseGraceTicks = 10;
   }

   private static boolean shouldSuppressSkillHudForAct4V() {
      Minecraft minecraft = Minecraft.getInstance();
      boolean liveAct4V = TuskClientData.isAct4VSkillLocked()
         || TuskAct4VTimeStopClientData.isLocalOwner()
         || TuskAct4VHitClientState.isActiveForAttacker(minecraft.player);
      if (liveAct4V) {
         act4VHudSuppressionLatched = true;
         act4VHudSuppressionPendingTicks = 0;
         act4VHudSuppressionReleaseGraceTicks = 10;
         return true;
      } else if (act4VHudSuppressionPendingTicks > 0) {
         act4VHudSuppressionPendingTicks--;
         return true;
      } else if (!act4VHudSuppressionLatched) {
         return false;
      } else if (TuskClientData.isSummonSkillLocked()) {
         act4VHudSuppressionReleaseGraceTicks = 10;
         return true;
      } else if (act4VHudSuppressionReleaseGraceTicks > 0) {
         act4VHudSuppressionReleaseGraceTicks--;
         return true;
      } else {
         act4VHudSuppressionLatched = false;
         return false;
      }
   }

   public static void triggerSkillPress(int slotIndex) {
      if (isValidSkillSlot(slotIndex)) {
         skillPressTicks[slotIndex] = 8;
         previousSkillPressTicks[slotIndex] = 8;
      }
   }

   public static float getSkillPressPhase(int slotIndex, float partialTick) {
      if (!isValidSkillSlot(slotIndex)) {
         return -1.0F;
      } else {
         int previous = previousSkillPressTicks[slotIndex];
         int current = skillPressTicks[slotIndex];
         if (previous <= 0 && current <= 0) {
            return -1.0F;
         } else {
            float remaining = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previous, (float)current);
            return Mth.clamp(1.0F - remaining / 8.0F, 0.0F, 1.0F);
         }
      }
   }

   public static int getSkillCooldownTicks(int slotIndex) {
      return !isValidSkillSlot(slotIndex) ? 0 : Math.max(0, skillCooldownTicks[slotIndex]);
   }

   public static float getSkillCooldownRemainingTicks(int slotIndex, float partialTick) {
      return !isValidSkillSlot(slotIndex)
         ? 0.0F
         : Math.max(
            0.0F, Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousSkillCooldownTicks[slotIndex], (float)skillCooldownTicks[slotIndex])
         );
   }

   public static float getSkillCooldownProgress(int slotIndex, float partialTick) {
      if (!isValidSkillSlot(slotIndex)) {
         return 1.0F;
      } else {
         int total = skillCooldownTotalTicks[slotIndex];
         if (total <= 0) {
            return 1.0F;
         } else {
            float remaining = getSkillCooldownRemainingTicks(slotIndex, partialTick);
            return Mth.clamp(1.0F - remaining / (float)total, 0.0F, 1.0F);
         }
      }
   }

   private static boolean isValidSkillSlot(int slotIndex) {
      return slotIndex >= 1 && slotIndex <= 5;
   }

   public static void lockStateAnimation(int ticks) {
      stateAnimationLockTicks = Math.max(stateAnimationLockTicks, Math.max(0, ticks));
   }

   public static void clearStateAnimationLock() {
      stateAnimationLockTicks = 0;
   }

   public static boolean isLocalAttackMovementLocked() {
      return !isLocallyStunned() && vampire && combatMode && attackMoveLockTicks > 0;
   }

   public static boolean shouldInterceptAttack() {
      return !isLocallyStunned() && vampire && combatMode;
   }
}
