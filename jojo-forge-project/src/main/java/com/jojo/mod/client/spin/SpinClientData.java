package com.jojo.mod.client.spin;

import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.jojo.mod.network.S2CSyncSpinDataPacket;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinBalance;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class SpinClientData {
   private static boolean spinUser;
   private static boolean bookStarted;
   private static int completedLessons;
   private static boolean corpseLeftArmBound;
   private static boolean sunflowerObserved;
   private static boolean nautilusObserved;
   private static boolean companionHorseAssigned;
   private static UUID companionHorseUuid;
   private static boolean lessonFiveRead;
   private static int horseStamina;
   private static int horseSpin;
   private static int spinVisualGauge;
   private static int spinGaugeSubunits;
   private static int spinDecayDelayTicks = -1;
   private static boolean completeGoldenRotationActive;
   private static boolean charging;
   private static int chargeTicks;
   private static int throwAnimationTicks;
   private static int throwSpawnGraceTicks;
   private static boolean steelBallAway;
   private static boolean sawActiveSteelBall;
   private static boolean precisionMode;
   private static boolean goldenRectangleCharging;
   private static boolean spinChargeMounted;
   private static boolean goldenRectangleReady;
   private static int goldenReadyVisualTicks;
   private static final int[] pressTicks = new int[6];
   private static final int[] previousPressTicks = new int[6];
   private static final int PRESS_ANIMATION_TICKS = 8;
   private static int goldenChargeTicks;

   private SpinClientData() {
   }

   public static void set(S2CSyncSpinDataPacket packet) {
      spinUser = packet.spinUser();
      bookStarted = packet.bookStarted();
      completedLessons = packet.completedLessons();
      corpseLeftArmBound = packet.corpseLeftArmBound();
      sunflowerObserved = packet.sunflowerObserved();
      nautilusObserved = packet.nautilusObserved();
      companionHorseAssigned = packet.companionHorseAssigned();
      companionHorseUuid = packet.companionHorseUuid();
      lessonFiveRead = packet.lessonFiveRead();
      horseStamina = packet.horseStamina();
      int authoritativeGauge = Mth.clamp(packet.horseSpin(), 0, 1000);
      int authoritativeVisualGauge = Mth.clamp(packet.spinVisualGauge(), 0, 1000);
      boolean packetVCharging = packet.spinCharging();
      boolean packetBuilding = packetVCharging || packet.spinChargeMounted();
      boolean keepPredictedGauge = packetBuilding && horseSpin >= authoritativeGauge && horseSpin - authoritativeGauge <= 60;
      if (!keepPredictedGauge) {
         horseSpin = authoritativeGauge;
         spinGaugeSubunits = 0;
      }

      boolean keepPredictedVisual = packetBuilding && spinVisualGauge >= authoritativeVisualGauge && spinVisualGauge - authoritativeVisualGauge <= 60;
      if (!keepPredictedVisual) {
         spinVisualGauge = authoritativeVisualGauge;
      }

      goldenRectangleCharging = packetVCharging;
      spinChargeMounted = packet.spinChargeMounted();
      goldenRectangleReady = packet.goldenRectangleReady() || horseSpin >= 900;
      spinDecayDelayTicks = packet.spinDecayDelayTicks();
      completeGoldenRotationActive = packet.completeGoldenRotationActive();
      if (!goldenRectangleReady) {
         goldenReadyVisualTicks = 0;
      }

      if (!spinUser || companionHorseUuid == null) {
         SpinHorseClientController.clear();
      }
   }

   public static void reset() {
      goldenChargeTicks = 0;
      spinUser = false;
      bookStarted = false;
      completedLessons = 0;
      corpseLeftArmBound = false;
      sunflowerObserved = false;
      nautilusObserved = false;
      companionHorseAssigned = false;
      companionHorseUuid = null;
      lessonFiveRead = false;
      horseStamina = 0;
      horseSpin = 0;
      spinVisualGauge = 0;
      spinGaugeSubunits = 0;
      spinDecayDelayTicks = -1;
      completeGoldenRotationActive = false;
      charging = false;
      chargeTicks = 0;
      throwAnimationTicks = 0;
      throwSpawnGraceTicks = 0;
      steelBallAway = false;
      sawActiveSteelBall = false;
      precisionMode = false;
      goldenRectangleCharging = false;
      spinChargeMounted = false;
      goldenRectangleReady = false;
      goldenReadyVisualTicks = 0;
      Arrays.fill(pressTicks, 0);
      Arrays.fill(previousPressTicks, 0);
      SpinHorseClientController.clear();
   }

   public static void clientTick() {
      if (goldenRectangleCharging) {
         goldenChargeTicks = Math.min(200, goldenChargeTicks + 1);
      }

      if (charging) {
         chargeTicks = Math.min(200, chargeTicks + 1);
      }

      if (throwAnimationTicks > 0) {
         throwAnimationTicks--;
      }

      updateSteelBallAway();
      boolean naturalSprint = isNaturalMountedSpinCharging();
      boolean buildingSpin = goldenRectangleCharging || naturalSprint;
      if (!completeGoldenRotationActive && buildingSpin) {
         spinDecayDelayTicks = -1;
         int subunitsPerTick;
         if (goldenRectangleCharging && naturalSprint) {
            subunitsPerTick = 100;
         } else if (naturalSprint) {
            subunitsPerTick = 75;
         } else {
            subunitsPerTick = 30;
         }

         int cap = clientSpinChargeCap(naturalSprint);
         if (horseSpin < cap) {
            spinGaugeSubunits += subunitsPerTick;
            int wholePoints = spinGaugeSubunits / 6;
            spinGaugeSubunits %= 6;
            horseSpin = Math.min(cap, horseSpin + wholePoints);
            if (horseSpin >= cap) {
               spinGaugeSubunits = 0;
            }
         } else {
            spinGaugeSubunits = 0;
         }

         spinChargeMounted = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() instanceof Horse;
         if (horseSpin >= 900) {
            goldenRectangleReady = true;
         }

         spinVisualGauge = Math.max(spinVisualGauge, horseSpin);
      } else if (!completeGoldenRotationActive) {
         spinChargeMounted = false;
         spinGaugeSubunits = 0;
         tickLocalSpinDecay();
      } else {
         spinDecayDelayTicks = -1;
      }

      if (goldenRectangleReady) {
         goldenReadyVisualTicks = Math.min(20, goldenReadyVisualTicks + 1);
      } else {
         goldenReadyVisualTicks = 0;
      }

      for (int slot = 1; slot <= 5; slot++) {
         previousPressTicks[slot] = pressTicks[slot];
         if (pressTicks[slot] > 0) {
            pressTicks[slot]--;
         }
      }
   }

   public static void beginCharge() {
      charging = true;
      chargeTicks = 0;
      throwAnimationTicks = 0;
      triggerPress(1);
      triggerChargeAnimation();
   }

   public static void releaseCharge() {
      charging = false;
      chargeTicks = 0;
   }

   public static void beginThrow() {
      releaseCharge();
      triggerPress(2);
      beginThrowAnimation();
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.player.getMainHandItem().is((Item)ModItems.STEEL_BALL.get())) {
         String animation = minecraft.player.getVehicle() instanceof Horse ? "spin_steel_ball_throw_right_mounted" : "spin_steel_ball_throw_right";
         if (TuskClientData.isOwned() && !(minecraft.player.getVehicle() instanceof Horse)) {
            ClientPlayerAnimationHandler.playArmRotationOnlyAnimation(minecraft.player, animation, false);
         } else {
            ClientPlayerAnimationHandler.playAnimationIfChanged(minecraft.player, animation);
         }
      }
   }

   public static void stopPlayerAnimation() {
      releaseCharge();
      throwAnimationTicks = 0;
   }

   public static boolean isCharging() {
      return charging;
   }

   public static boolean isThrowAnimationActive() {
      return throwAnimationTicks > 0;
   }

   public static boolean isPlayerAnimationActive() {
      return charging || goldenRectangleCharging || isThrowAnimationActive();
   }

   public static boolean isSteelBallAway() {
      return steelBallAway;
   }

   public static int getChargeTicks() {
      return chargeTicks;
   }

   public static SpinBalance.ChargeBand getChargeBand() {
      return SpinBalance.chargeBand(chargeTicks);
   }

   public static boolean isPrecisionMode() {
      return precisionMode;
   }

   public static void beginGoldenRectangle() {
      goldenChargeTicks = 0;
      goldenRectangleCharging = true;
      spinDecayDelayTicks = -1;
      Minecraft minecraft = Minecraft.getInstance();
      spinChargeMounted = minecraft.player != null && minecraft.player.getVehicle() instanceof Horse;
      spinVisualGauge = Math.max(spinVisualGauge, horseSpin);
      triggerPress(4);
      triggerChargeAnimation();
   }

   public static void releaseGoldenRectangle() {
      goldenChargeTicks = 0;
      goldenRectangleCharging = false;
      spinChargeMounted = false;
      if (horseSpin >= 900) {
         goldenRectangleReady = true;
      }

      if (horseSpin > 0 && !completeGoldenRotationActive) {
         spinDecayDelayTicks = localSpinDecayHoldTicks(horseSpin);
      }
   }

   public static void consumeGoldenRectangle() {
      goldenChargeTicks = 0;
      goldenRectangleCharging = false;
      spinChargeMounted = false;
      goldenRectangleReady = false;
      completeGoldenRotationActive = false;
      horseSpin = 0;
      spinVisualGauge = 0;
      spinGaugeSubunits = 0;
      spinDecayDelayTicks = -1;
      goldenReadyVisualTicks = 0;
   }

   public static boolean isGoldenRectangleCharging() {
      return goldenRectangleCharging;
   }

   public static int getGoldenRectangleChargeTicks() {
      return horseSpin;
   }

   public static boolean isSpinChargeMounted() {
      return spinChargeMounted;
   }

   public static boolean isGoldenRectangleReady() {
      return goldenRectangleReady;
   }

   public static int getGoldenReadyVisualTicks() {
      return goldenReadyVisualTicks;
   }

   public static boolean isNaturalMountedSpinCharging() {
      Minecraft minecraft = Minecraft.getInstance();
      boolean mountedSpinUnlocked = lessonFiveRead && completedLessons >= 4
         || completedLessons >= 2 && sunflowerObserved && nautilusObserved;
      return mountedSpinUnlocked
            && minecraft.player != null
            && minecraft.screen == null
            && minecraft.player.getVehicle() instanceof Horse horse
            && horse.getControllingPassenger() == minecraft.player
         ? minecraft.options.keySprint.isDown() && minecraft.player.input.forwardImpulse > 0.0F && horseStamina > 0
         : false;
   }

   public static boolean isUnstableSpinStage() {
      return horseSpin > 0 && horseSpin < 250;
   }

   private static void tickLocalSpinDecay() {
      if (horseSpin <= 0) {
         horseSpin = 0;
         spinVisualGauge = 0;
         goldenRectangleReady = false;
         spinDecayDelayTicks = -1;
      } else if (spinDecayDelayTicks < 0) {
         spinDecayDelayTicks = localSpinDecayHoldTicks(horseSpin);
      } else if (spinDecayDelayTicks > 0) {
         spinDecayDelayTicks--;
      } else {
         horseSpin = Math.max(0, horseSpin - 10);
         goldenRectangleReady = horseSpin >= 900;
         if (horseSpin <= 500) {
            spinVisualGauge = horseSpin;
         }

         if (horseSpin == 0) {
            spinDecayDelayTicks = -1;
            spinVisualGauge = 0;
            goldenRectangleReady = false;
         }
      }
   }

   private static int localSpinDecayHoldTicks(int gauge) {
      return gauge >= 900 ? 100 : 40;
   }

   public static void triggerPress(int slot) {
      if (slot >= 1 && slot <= 5) {
         pressTicks[slot] = 8;
         previousPressTicks[slot] = 8;
      }
   }

   public static float getPressPhase(int slot, float partialTick) {
      if (slot >= 1 && slot <= 5) {
         float ticks = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousPressTicks[slot], (float)pressTicks[slot]);
         return ticks <= 0.0F ? -1.0F : 1.0F - Mth.clamp(ticks / 8.0F, 0.0F, 1.0F);
      } else {
         return -1.0F;
      }
   }

   public static float getCooldownRemainingTicks(int slot, float partialTick) {
      return 0.0F;
   }

   public static float getCooldownProgress(int slot, float partialTick) {
      return 1.0F;
   }

   public static boolean isSpinUser() {
      return spinUser;
   }

   public static boolean hasStartedBook() {
      return bookStarted;
   }

   public static int getCompletedLessons() {
      return completedLessons;
   }

   public static boolean canUseSkillSlot(int slot) {
      return switch (slot) {
         case 1 -> bookStarted || completedLessons >= 1;
         case 2 -> completedLessons >= 1;
         case 3 -> completedLessons >= 2 || completedLessons == 1 && companionHorseAssigned;
         case 4 -> completedLessons >= 2;
         case 5 -> completedLessons >= 5;
         default -> false;
      };
   }

   public static boolean isLessonTrainingActive() {
      return spinUser
         && (bookStarted && completedLessons == 0 || completedLessons == 1 && companionHorseAssigned || completedLessons >= 2 && completedLessons < 5);
   }

   public static boolean isCorpseLeftArmBound() {
      return corpseLeftArmBound;
   }

   public static boolean hasObservedSunflower() {
      return sunflowerObserved;
   }

   public static boolean hasObservedNautilus() {
      return nautilusObserved;
   }

   public static boolean hasCompanionHorseAssigned() {
      return companionHorseAssigned;
   }

   public static UUID getCompanionHorseUuid() {
      return companionHorseUuid;
   }

   public static boolean hasReadLessonFive() {
      return lessonFiveRead;
   }

   public static int getHorseStamina() {
      return horseStamina;
   }

   public static int getHorseSpin() {
      return horseSpin;
   }

   public static int getSpinGauge() {
      return horseSpin;
   }

   public static int getSpinVisualGauge() {
      return spinVisualGauge;
   }

   public static boolean isCompleteGoldenRotationActive() {
      return completeGoldenRotationActive;
   }

   public static int getSpinDecayDelayTicks() {
      return spinDecayDelayTicks;
   }

   private static int clientSpinChargeCap(boolean naturalSprint) {
      int observations = (sunflowerObserved ? 1 : 0) + (nautilusObserved ? 1 : 0);
      if (observations == 0) {
         return 249;
      } else if (observations == 1) {
         return 499;
      } else {
         return naturalSprint && lessonFiveRead && completedLessons >= 4 ? 1000 : 900;
      }
   }

   public static boolean shouldHideHeldSteelBall(LivingEntity holder, ItemStack stack) {
      if (holder != null && stack != null && stack.is((Item)ModItems.STEEL_BALL.get())) {
         Minecraft minecraft = Minecraft.getInstance();
         return minecraft.player != null && holder == minecraft.player && steelBallAway ? true : hasOwnedSteelBallProjectile(holder);
      } else {
         return false;
      }
   }

   private static void updateSteelBallAway() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || minecraft.level == null) {
         steelBallAway = false;
         sawActiveSteelBall = false;
         throwSpawnGraceTicks = 0;
      } else if (hasOwnedSteelBallProjectile(minecraft.player)) {
         steelBallAway = true;
         sawActiveSteelBall = true;
         throwSpawnGraceTicks = 0;
      } else if (sawActiveSteelBall) {
         steelBallAway = false;
         sawActiveSteelBall = false;
         throwSpawnGraceTicks = 0;
      } else {
         if (throwSpawnGraceTicks > 0) {
            throwSpawnGraceTicks--;
            steelBallAway = true;
         } else {
            steelBallAway = false;
         }
      }
   }

   private static boolean hasOwnedSteelBallProjectile(LivingEntity holder) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && holder != null) {
         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof SteelBallProjectile ball && ball.isAlive() && !ball.isRemoved() && ball.getOwner() == holder) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void triggerChargeAnimation() {
      Minecraft var0 = Minecraft.getInstance();
      if (var0.player != null && var0.player.getMainHandItem().is((Item)ModItems.STEEL_BALL.get())) {
         if (TuskClientData.isOwned() && !(var0.player.getVehicle() instanceof Horse)) {
            ClientPlayerAnimationHandler.playArmRotationOnlyAnimation(var0.player, "spin_steel_ball_charge_right", false);
         } else {
            ClientPlayerAnimationHandler.playAnimationIfChanged(var0.player, "spin_steel_ball_charge_right");
         }
      }
   }

   public static boolean isAnySpinCharging() {
      return charging || goldenRectangleCharging;
   }

   public static int getEffectiveChargeTicks() {
      if (charging) {
         return chargeTicks;
      } else {
         return goldenRectangleCharging ? goldenChargeTicks : 0;
      }
   }

   public static SpinBalance.ChargeBand getEffectiveChargeBand() {
      return SpinBalance.chargeBand(getEffectiveChargeTicks());
   }

   public static void setPrecisionMode(boolean var0) {
      if (var0) {
         precisionMode = !precisionMode;
         triggerPress(3);
      }
   }

   public static void beginThrowAnimation() {
      precisionMode = false;
      throwAnimationTicks = Math.max(throwAnimationTicks, 14);
      steelBallAway = true;
      throwSpawnGraceTicks = Math.max(throwSpawnGraceTicks, 20);
   }
}
