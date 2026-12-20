package com.jojo.mod.spin;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.VampireManager;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class SpinManager {
   private SpinManager() {
   }

   public static void onBookPageViewed(ServerPlayer player, int page) {
      if (player != null && isHoldingLessonBook(player)) {
         int clampedPage = Math.max(1, Math.min(7, page));
         int unlockedTuskAct = StandManager.getStandType(player).orElse(null) == StandType.TUSK ? TuskData.getUnlockedAct(player) : 0;
         int highestUnlockedPage = highestUnlockedBookPage(SpinData.getCompletedLessons(player), unlockedTuskAct);
         if (clampedPage <= highestUnlockedPage) {
            if (clampedPage == 2 && !SpinData.hasStartedBook(player)) {
               beginSpinTraining(player);
            } else if (clampedPage == 3 && SpinData.hasCompletedLesson(player, 1)) {
               ensureCompanionHorse(player);
            } else if (clampedPage == 7 && SpinData.hasCompletedLesson(player, 4)) {
               SpinData.setLessonFiveRead(player, true);
            }

            ModNetwork.sendSpinSync(player);
         }
      }
   }

   private static boolean isHoldingLessonBook(ServerPlayer player) {
      return player.getMainHandItem().is((Item)ModItems.SPIN_LESSON_NOTE.get()) || player.getOffhandItem().is((Item)ModItems.SPIN_LESSON_NOTE.get());
   }

   private static void beginSpinTraining(ServerPlayer player) {
      if (VampireData.isVampire(player)) {
         VampireManager.resetVampire(player);
      }

      CombatModeData.setCombatMode(player, false);
      SpinData.setSpinUser(player, true);
      SpinData.setBookStarted(player, true);
      ensureSteelBall(player);
      Horse var1 = ensureCompanionHorse(player);
      if (var1 != null) {
         var1.equipSaddle(SoundSource.NEUTRAL);
      }

      player.displayClientMessage(Component.translatable("message.jojo.spin.training_started"), false);
   }

   public static void configureFullyUnlockedForCommand(ServerPlayer player) {
      if (player != null) {
         SpinRuntime.clear(player);
         SpinHorseController.clear(player);
         SpinData.setSpinUser(player, true);
         SpinData.setBookStarted(player, true);
         SpinData.setCompletedLessons(player, 5);
         SpinData.setCorpseLeftArmBound(player, true);
         SpinData.setCorpseRightArmAbsorbed(player, true);
         SpinData.setObservedSunflower(player, true);
         SpinData.setObservedNautilus(player, true);
         SpinData.setLessonFiveRead(player, true);
         SpinData.setHorseStamina(player, 1000);
         SpinData.setSpinGauge(player, 0);
         ensureSteelBall(player);
         ensureCompanionHorse(player);
         ModNetwork.sendSpinSync(player);
      }
   }

   public static void ensureSteelBall(ServerPlayer player) {
      if (player != null && !player.getInventory().contains(new ItemStack((ItemLike)ModItems.STEEL_BALL.get()))) {
         ItemStack ball = new ItemStack((ItemLike)ModItems.STEEL_BALL.get());
         if (!player.getInventory().add(ball)) {
            player.drop(ball, false);
         }
      }
   }

   public static boolean completeLesson(ServerPlayer player, int lesson) {
      if (player != null && SpinData.isSpinUser(player)) {
         int completed = SpinData.getCompletedLessons(player);
         boolean sequential = lesson == completed + 1;
         boolean skippedLessonThree = completed == 2 && lesson == 4;
         if ((sequential || skippedLessonThree) && lesson >= 1 && lesson <= 5) {
            SpinData.setCompletedLessons(player, lesson);
            if (skippedLessonThree) {
               player.displayClientMessage(Component.translatable("message.jojo.spin.lesson_three_skipped"), false);
            }

            player.displayClientMessage(Component.translatable("message.jojo.spin.lesson_complete", new Object[]{lesson}), false);
            ModNetwork.sendSpinSync(player);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static int highestUnlockedBookPage(int completedLessons) {
      return highestUnlockedBookPage(completedLessons, 0);
   }

   public static int highestUnlockedBookPage(int completedLessons, int unlockedTuskAct) {
      int completed = Math.max(0, Math.min(5, completedLessons));
      if (completed < 2) {
         return 2 + completed;
      } else if (completed < 4) {
         return 5;
      } else if (unlockedTuskAct > 0) {
         if (unlockedTuskAct < 2) {
            return 5;
         } else {
            return unlockedTuskAct < 3 ? 6 : 7;
         }
      } else {
         return 7;
      }
   }

   public static Horse ensureCompanionHorse(ServerPlayer player) {
      if (player == null) {
         return null;
      } else {
         Horse existing = findCompanionHorse(player);
         if (existing != null && existing.isAlive()) {
            grantCompanionSaddleOnce(player);
            return existing;
         } else if (SpinData.getCompanionHorseUuid(player).isPresent()) {
            grantCompanionSaddleOnce(player);
            return null;
         } else {
            ServerLevel level = player.serverLevel();
            Horse horse = (Horse)EntityType.HORSE.create(level);
            if (horse == null) {
               return null;
            } else {
               BlockPos candidate = player.blockPosition().relative(player.getDirection().getOpposite(), 2);
               int groundY = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, candidate.getX(), candidate.getZ());
               horse.moveTo((double)candidate.getX() + 0.5, (double)groundY, (double)candidate.getZ() + 0.5, player.getYRot(), 0.0F);
               horse.tameWithName(player);
               horse.setPersistenceRequired();
               horse.setCustomName(null);
               horse.setCustomNameVisible(false);
               if (!level.addFreshEntity(horse)) {
                  return null;
               } else {
                  SpinData.setCompanionHorseUuid(player, horse.getUUID());
                  grantCompanionSaddleOnce(player);
                  ModNetwork.sendSpinSync(player);
                  return horse;
               }
            }
         }
      }
   }

   private static void grantCompanionSaddleOnce(ServerPlayer player) {
      if (!SpinData.wasCompanionSaddleGranted(player)) {
         ItemStack saddle = new ItemStack(Items.SADDLE);
         if (!player.getInventory().add(saddle)) {
            player.drop(saddle, false);
         }

         SpinData.setCompanionSaddleGranted(player, true);
      }
   }

   public static Horse findCompanionHorse(ServerPlayer player) {
      Optional<UUID> horseUuid = SpinData.getCompanionHorseUuid(player);
      if (horseUuid.isEmpty()) {
         return null;
      } else {
         for (ServerLevel level : player.getServer().getAllLevels()) {
            if (level.getEntity(horseUuid.get()) instanceof Horse horse) {
               clearLegacyCompanionName(horse);
               return horse;
            }
         }

         return null;
      }
   }

   private static void clearLegacyCompanionName(Horse horse) {
      if (horse != null) {
         Component customName = horse.getCustomName();
         if (customName != null && customName.equals(Component.translatable("entity.jojo.spin_companion_horse"))) {
            horse.setCustomName(null);
         }

         horse.setCustomNameVisible(false);
      }
   }

   public static boolean isCompanionHorse(ServerPlayer owner, Entity entity) {
      return owner != null && entity != null ? SpinData.getCompanionHorseUuid(owner).map(entity.getUUID()::equals).orElse(false) : false;
   }

   public static boolean isOwnedHorse(ServerPlayer owner, Entity entity) {
      return owner != null && entity instanceof Horse horse ? isCompanionHorse(owner, horse) || owner.getUUID().equals(horse.getOwnerUUID()) : false;
   }

   public static boolean beginGoldenRectangle(ServerPlayer player) {
      if (player != null && SpinData.getCompletedLessons(player) >= 2) {
         SpinRuntime.State state = SpinRuntime.state(player);
         state.setGoldenRectangleCharging(true);
         state.setSpinChargeMounted(isMountedSpinCharge(player));
         state.cancelSpinDecay();
         state.rememberSpinVisualGauge(SpinData.getSpinGauge(player));
         ModNetwork.sendSpinSync(player);
         return true;
      } else {
         return false;
      }
   }

   public static boolean releaseGoldenRectangle(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         SpinRuntime.State state = SpinRuntime.state(player);
         state.setGoldenRectangleCharging(false);
         state.setSpinChargeMounted(false);
         int gauge = SpinData.getSpinGauge(player);
         if (gauge >= 900) {
            state.setGoldenRectangleReady(true);
         }

         if (gauge > 0 && !state.isCompleteGoldenRotationActive()) {
            state.scheduleSpinDecay(spinDecayHoldTicks(gauge));
         }

         ModNetwork.sendSpinSync(player);
         return state.isGoldenRectangleReady();
      }
   }

   public static boolean canFormGoldenRectangle(ServerPlayer player) {
      return player != null
         && SpinData.getCompletedLessons(player) >= 2
         && SpinData.hasObservedSunflower(player)
         && SpinData.hasObservedNautilus(player)
         && (SpinRuntime.state(player).isGoldenRectangleReady() || SpinData.getSpinGauge(player) >= 900);
   }

   public static void tickSpinCharge(ServerPlayer player) {
      if (player != null) {
         SpinRuntime.State state = SpinRuntime.state(player);
         state.rememberSpinVisualGauge(SpinData.getSpinGauge(player));
         if (state.isCompleteGoldenRotationActive()) {
            state.cancelSpinDecay();
            if (state.tickCompleteGoldenRotation()) {
               expireCompleteGoldenRotation(player, state);
            }
         } else {
            boolean vHeld = state.isGoldenRectangleCharging();
            boolean naturalSprint = (canTrainLessonFive(player) || canChargeMountedGoldenRectangle(player))
               && SpinHorseController.isNaturalSpinSprintActive(player);
            boolean buildingSpin = vHeld || naturalSprint;
            if (!player.isAlive() || SpinData.getCompletedLessons(player) < 2) {
               state.setGoldenRectangleCharging(false);
               state.setSpinChargeMounted(false);
               state.setGoldenRectangleReady(false);
               state.clearSpinVisualGauge();
               state.clearSpinGaugeSubunits();
               state.clearSpinDecay();
               SpinData.setSpinGauge(player, 0);
               ModNetwork.sendSpinSync(player);
            } else if (!buildingSpin) {
               if (state.isSpinChargeMounted()) {
                  state.setSpinChargeMounted(false);
               }

               tickSpinDecay(player, state);
            } else {
               state.cancelSpinDecay();
               int previous = SpinData.getSpinGauge(player);
               int cap = spinChargeCap(player, naturalSprint);
               boolean mounted = isMountedSpinCharge(player);
               state.setSpinChargeMounted(mounted);
               int subunitsPerTick;
               if (naturalSprint && vHeld) {
                  subunitsPerTick = 100;
               } else if (naturalSprint) {
                  subunitsPerTick = 75;
               } else {
                  subunitsPerTick = 30;
               }

               int next = previous;
               if (previous < cap) {
                  int gained = state.addSpinGaugeSubunits(subunitsPerTick);
                  next = Math.min(cap, previous + gained);
                  if (next >= cap) {
                     state.clearSpinGaugeSubunits();
                  }

                  if (next != previous) {
                     SpinData.setSpinGauge(player, next);
                  }
               } else {
                  state.clearSpinGaugeSubunits();
               }

               state.setGoldenRectangleReady(next >= 900);
               state.rememberSpinVisualGauge(next);
               boolean crossedStage = preparedStage(previous) != preparedStage(next);
               boolean crossedRectangle = previous < 900 && next >= 900;
               if (next != previous && (player.tickCount % 3 == 0 || crossedStage || crossedRectangle || next == cap)) {
                  ModNetwork.sendSpinSync(player);
               }
            }
         }
      }
   }

   private static void tickSpinDecay(ServerPlayer player, SpinRuntime.State state) {
      int previous = SpinData.getSpinGauge(player);
      if (previous <= 0) {
         state.clearSpinGaugeSubunits();
         state.clearSpinDecay();
         state.clearSpinVisualGauge();
         state.setGoldenRectangleReady(false);
      } else if (!state.hasSpinDecayScheduled()) {
         if (previous >= 900) {
            state.setGoldenRectangleReady(true);
         }

         state.scheduleSpinDecay(spinDecayHoldTicks(previous));
         ModNetwork.sendSpinSync(player);
      } else if (state.tickSpinDecayDelay()) {
         if (state.getSpinDecayDelayTicks() == 0 || player.tickCount % 10 == 0) {
            ModNetwork.sendSpinSync(player);
         }
      } else {
         int next = Math.max(0, previous - 10);
         if (next != previous) {
            SpinData.setSpinGauge(player, next);
         }

         state.setGoldenRectangleReady(next >= 900);
         if (next <= 500) {
            state.clearSpinVisualGauge();
         }

         if (next == 0) {
            state.clearSpinGaugeSubunits();
            state.clearSpinDecay();
            state.clearSpinVisualGauge();
            state.setGoldenRectangleReady(false);
         }

         boolean crossedRectangle = previous >= 900 && next < 900;
         boolean crossedStage = preparedStage(previous) != preparedStage(next);
         if (next == 0 || crossedRectangle || crossedStage || player.tickCount % 3 == 0) {
            ModNetwork.sendSpinSync(player);
         }
      }
   }

   private static int spinDecayHoldTicks(int gauge) {
      return gauge >= 900 ? 100 : 40;
   }

   public static int spinChargeCap(ServerPlayer player) {
      boolean naturalSprint = player != null
         && (canTrainLessonFive(player) || canChargeMountedGoldenRectangle(player))
         && SpinHorseController.isNaturalSpinSprintActive(player);
      return spinChargeCap(player, naturalSprint);
   }

   private static int spinChargeCap(ServerPlayer player, boolean naturalSprint) {
      if (player == null) {
         return 0;
      } else {
         int observations = (SpinData.hasObservedSunflower(player) ? 1 : 0) + (SpinData.hasObservedNautilus(player) ? 1 : 0);
         if (observations == 0) {
            return 249;
         } else if (observations == 1) {
            return 499;
         } else {
            return naturalSprint && canTrainLessonFive(player) ? 1000 : 900;
         }
      }
   }

   public static boolean isUnstableSpin(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         int gauge = SpinData.getSpinGauge(player);
         return gauge > 0 && gauge < 250;
      }
   }

   public static SpinManager.PreparedSpin preparedSpin(ServerPlayer player) {
      if (player == null) {
         return SpinManager.PreparedSpin.EMPTY;
      } else {
         int gauge = SpinData.getSpinGauge(player);
         SpinRuntime.State state = SpinRuntime.state(player);
         boolean complete = state.isCompleteGoldenRotationActive();
         SpinBalance.SpinStage stage = gauge >= 1000 ? SpinBalance.SpinStage.COMPLETE_GOLDEN_ROTATION : preparedStage(gauge);
         return new SpinManager.PreparedSpin(gauge, complete ? SpinBalance.SpinStage.COMPLETE_GOLDEN_ROTATION : stage, state.isGoldenRectangleReady(), complete);
      }
   }

   public static void consumePreparedSpin(ServerPlayer player) {
      if (player != null) {
         SpinRuntime.State state = SpinRuntime.state(player);
         state.setGoldenRectangleCharging(false);
         state.setSpinChargeMounted(false);
         state.setGoldenRectangleReady(false);
         state.clearSpinVisualGauge();
         state.clearSpinGaugeSubunits();
         state.clearSpinDecay();
         state.endCompleteGoldenRotation();
         SpinData.setSpinGauge(player, 0);
         ModNetwork.sendSpinSync(player);
      }
   }

   private static boolean canTrainLessonFive(ServerPlayer player) {
      return player != null && isMountedSpinCharge(player) && SpinData.hasReadLessonFive(player) && SpinData.getCompletedLessons(player) >= 4;
   }

   private static boolean canChargeMountedGoldenRectangle(ServerPlayer player) {
      return player != null
         && isMountedSpinCharge(player)
         && SpinData.getCompletedLessons(player) >= 2
         && SpinData.hasObservedSunflower(player)
         && SpinData.hasObservedNautilus(player);
   }

   private static void expireCompleteGoldenRotation(ServerPlayer player, SpinRuntime.State state) {
      state.setGoldenRectangleCharging(false);
      state.setSpinChargeMounted(false);
      state.setGoldenRectangleReady(true);
      state.clearSpinGaugeSubunits();
      state.scheduleSpinDecay(0);
      SpinData.setSpinGauge(player, 1000);
      ModNetwork.sendSpinSync(player);
   }

   private static SpinBalance.SpinStage preparedStage(int gauge) {
      return SpinBalance.spinStage(Math.min(gauge, 999));
   }

   private static boolean isMountedSpinCharge(ServerPlayer player) {
      if (player.getVehicle() instanceof Horse horse && horse.getControllingPassenger() == player) {
         return true;
      }

      return false;
   }

   public static record PreparedSpin(int gauge, SpinBalance.SpinStage stage, boolean goldenRectangleComplete, boolean completeGoldenRotation) {
      private static final SpinManager.PreparedSpin EMPTY = new SpinManager.PreparedSpin(0, SpinBalance.SpinStage.EMPTY, false, false);

      public boolean hasInfiniteImpactSpin() {
         return this.goldenRectangleComplete || this.gauge >= 900;
      }

      public int impactSpinDurationTicks() {
         return this.stage == SpinBalance.SpinStage.FORMING ? 60 : 0;
      }
   }
}
