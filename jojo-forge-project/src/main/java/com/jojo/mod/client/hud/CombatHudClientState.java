package com.jojo.mod.client.hud;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.vampire.VampireClientData;
import net.minecraft.util.Mth;

public final class CombatHudClientState {
   private static final int NORMAL_TRANSITION_TICKS = 10;
   private static final int HANDOFF_HALF_TICKS = 6;
   private static final int HANDOFF_TOTAL_TICKS = 12;
   private static CombatHudClientState.Panel currentPanel = CombatHudClientState.Panel.NONE;
   private static int previousVisibilityTicks;
   private static int visibilityTicks;
   private static boolean handoffActive;
   private static CombatHudClientState.Panel handoffFrom = CombatHudClientState.Panel.NONE;
   private static CombatHudClientState.Panel handoffTo = CombatHudClientState.Panel.NONE;
   private static int previousHandoffTicks;
   private static int handoffTicks;

   private CombatHudClientState() {
   }

   public static void reset() {
      currentPanel = CombatHudClientState.Panel.NONE;
      previousVisibilityTicks = 0;
      visibilityTicks = 0;
      handoffActive = false;
      handoffFrom = CombatHudClientState.Panel.NONE;
      handoffTo = CombatHudClientState.Panel.NONE;
      previousHandoffTicks = 0;
      handoffTicks = 0;
   }

   public static void clientTick() {
      CombatHudClientState.Panel desired = resolveDesiredPanel();
      if (handoffActive) {
         if (desired == handoffTo) {
            previousHandoffTicks = handoffTicks;
            handoffTicks = Math.min(12, handoffTicks + 1);
            if (handoffTicks >= 12) {
               currentPanel = handoffTo;
               handoffActive = false;
               visibilityTicks = 10;
               previousVisibilityTicks = visibilityTicks;
            }

            return;
         }

         currentPanel = handoffTicks < 6 ? handoffFrom : handoffTo;
         handoffActive = false;
         visibilityTicks = 10;
         previousVisibilityTicks = visibilityTicks;
      }

      if (currentPanel != CombatHudClientState.Panel.NONE && desired != CombatHudClientState.Panel.NONE && currentPanel != desired) {
         handoffActive = true;
         handoffFrom = currentPanel;
         handoffTo = desired;
         previousHandoffTicks = 0;
         handoffTicks = 0;
         visibilityTicks = 10;
         previousVisibilityTicks = visibilityTicks;
      } else {
         previousVisibilityTicks = visibilityTicks;
         if (desired == CombatHudClientState.Panel.NONE) {
            visibilityTicks = Math.max(0, visibilityTicks - 1);
            if (visibilityTicks == 0) {
               currentPanel = CombatHudClientState.Panel.NONE;
            }
         } else {
            if (currentPanel == CombatHudClientState.Panel.NONE) {
               currentPanel = desired;
            }

            visibilityTicks = Math.min(10, visibilityTicks + 1);
         }
      }
   }

   public static CombatHudClientState.Frame getFrame(float partialTick) {
      float clampedPartial = Mth.clamp(partialTick, 0.0F, 1.0F);
      if (handoffActive) {
         float ticks = Mth.lerp(clampedPartial, (float)previousHandoffTicks, (float)handoffTicks);
         if (ticks < 6.0F) {
            float phase = smoothstep(ticks / 6.0F);
            return new CombatHudClientState.Frame(handoffFrom, 1.0F, phase, true);
         } else {
            float phase = smoothstep((ticks - 6.0F) / 6.0F);
            return new CombatHudClientState.Frame(handoffTo, 1.0F, 1.0F - phase, true);
         }
      } else {
         float ticks = Mth.lerp(clampedPartial, (float)previousVisibilityTicks, (float)visibilityTicks);
         float progress = smoothstep(ticks / 10.0F);
         return new CombatHudClientState.Frame(currentPanel, progress, 0.0F, false);
      }
   }

   private static CombatHudClientState.Panel resolveDesiredPanel() {
      if (JCraftHudBridge.isJCraftHudActive()) {
         return CombatHudClientState.Panel.STAND;
      } else {
         boolean combatMode = VampireClientData.isCombatMode();
         if (!combatMode) {
            return CombatHudClientState.Panel.NONE;
         } else if (RoadRollerClientMovement.isLocalSequenceActive() && StandClientState.isLocalStandOwned()) {
            return CombatHudClientState.Panel.STAND;
         } else if (StandClientState.isLocalStandDeployed()) {
            return CombatHudClientState.Panel.STAND;
         } else if (SpinClientData.isSpinUser()) {
            return CombatHudClientState.Panel.SPIN;
         } else if (VampireClientData.isVampire()) {
            return CombatHudClientState.Panel.VAMPIRE;
         } else {
            return StandClientState.isLocalStandOwned() ? CombatHudClientState.Panel.NONE : CombatHudClientState.Panel.NONE;
         }
      }
   }

   private static float smoothstep(float value) {
      float clamped = Mth.clamp(value, 0.0F, 1.0F);
      return clamped * clamped * (3.0F - 2.0F * clamped);
   }

   public static record Frame(CombatHudClientState.Panel panel, float panelProgress, float horizontalOffset, boolean handoff) {
      public boolean shouldRender() {
         return this.panel != CombatHudClientState.Panel.NONE && this.panelProgress > 0.01F;
      }
   }

   public static enum Panel {
      NONE,
      VAMPIRE,
      SPIN,
      STAND;
   }
}
