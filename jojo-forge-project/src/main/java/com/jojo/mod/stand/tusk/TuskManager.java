package com.jojo.mod.stand.tusk;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TuskManager {
   private static final int ACT1_NAIL_REGEN_TICKS = 30;
   private static final int EVOLVED_NAIL_REGEN_TICKS = 100;

   private TuskManager() {
   }

   public static boolean tryAwakenAct1(ServerPlayer player) {
      int completedLessons = player == null ? 0 : SpinData.getCompletedLessons(player);
      boolean rightArmAbsorbed = player != null && SpinData.isCorpseRightArmAbsorbed(player);
      boolean hasRightArmItem = player != null
         && player.getInventory().contains(new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item)com.jojo.mod.registry.ModItems.SAINTS_CORPSE_RIGHT_ARM.get()));
      if (player == null
         || !SpinData.isSpinUser(player)
         || !rightArmAbsorbed && !hasRightArmItem
         || StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         return false;
      } else {
         com.jojo.mod.spin.SaintsCorpseEvents.clearNonTuskStandsForRightArm(player);
         if (!StandManager.grantStand(player, StandType.TUSK)) {
            return false;
         } else {
            if (!rightArmAbsorbed && hasRightArmItem) {
               consumeOneRightArm(player);
               SpinData.setCorpseRightArmAbsorbed(player, true);
               SpinData.setCorpseLeftArmBound(player, true);
               ModNetwork.sendSpinCorpseBinding(player);
               ModNetwork.sendSpinSync(player);
            }

            TuskData.setUnlockedAct(player, 1);
            TuskData.setCurrentAct(player, 1);
            TuskData.restoreAllNails(player);
            if (completedLessons == 2) {
               SpinManager.completeLesson(player, 3);
            }

            if (StandManager.summonOwnedStand(player) instanceof TuskStandEntity tusk) {
               tusk.setAct(1);
            }

            player.displayClientMessage(Component.translatable("message.jojo.tusk.act1_awakened"), false);
            sendSync(player);
            if (!RaceCinematicManager.isInCinematic(player)
               && !RaceCinematicManager.isSceneCompleted(player.serverLevel(), player, RaceCinematicManager.SceneType.TUSK_ACT1_EVOLUTION)) {
               RaceCinematicManager.startTuskAct1AwakeningCinematic(player);
            }
            return true;
         }
      }
   }

   public static void tickPlayer(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         if (!player.isPassenger()) {
            player.setSprinting(false);
         }

         TuskRuntime.State runtime = TuskRuntime.state(player);
         TuskHerbalTeaSequence.tick(player);
         TuskCombatHandler.tickPlayer(player);
         int threshold = TuskData.getCurrentAct(player) <= 1 ? 30 : 100;
         boolean pauseNailRegen = runtime.herbalTeaActive || TuskCombatHandler.isWormholeAmmoReservationActive(runtime);
         if (!pauseNailRegen && TuskData.getRightNails(player) < 5) {
            runtime.rightRegenTicks++;
            if (runtime.rightRegenTicks >= threshold) {
               runtime.rightRegenTicks = 0;
               TuskData.setRightNails(player, TuskData.getRightNails(player) + 1);
            }
         } else {
            runtime.rightRegenTicks = 0;
         }

         if (!pauseNailRegen && TuskData.getLeftNails(player) < 5) {
            runtime.leftRegenTicks++;
            if (runtime.leftRegenTicks >= threshold) {
               runtime.leftRegenTicks = 0;
               TuskData.setLeftNails(player, TuskData.getLeftNails(player) + 1);
            }
         } else {
            runtime.leftRegenTicks = 0;
         }

         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setAct(TuskData.getCurrentAct(player));
         }

         runtime.syncTicker++;
         if (runtime.syncTicker >= 5) {
            runtime.syncTicker = 0;
            sendSync(player);
         }
      }
   }

   public static void cycleAct(ServerPlayer player) {
      int unlocked = TuskData.getUnlockedAct(player);
      if (unlocked > 1) {
         AbstractStandEntity ownedStand = StandManager.findOwnedStand(player);
         if (ownedStand instanceof TuskStandEntity tusk && tusk.isSummonPresentationActive()) {
            return;
         }

         int next = TuskData.getCurrentAct(player) + 1;
         if (next > unlocked) {
            next = 1;
         }

         TuskData.setCurrentAct(player, next);
         if (ownedStand instanceof TuskStandEntity tusk) {
            tusk.setAct(next);
         }

         sendSync(player);
      }
   }

   public static boolean evolveTo(ServerPlayer player, int act) {
      if (player != null && act == TuskData.getUnlockedAct(player) + 1 && act >= 2 && act <= 4) {
         TuskData.setUnlockedAct(player, act);
         TuskData.setCurrentAct(player, act);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setActForEvolution(act);
         }

         player.displayClientMessage(Component.translatable("message.jojo.tusk.act_awakened", new Object[]{act}), false);
         sendSync(player);
         return true;
      } else {
         return false;
      }
   }

   public static boolean unlockAndSelectAct2(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         boolean newlyUnlocked = TuskData.getUnlockedAct(player) < 2;
         if (newlyUnlocked) {
            TuskData.setUnlockedAct(player, 2);
         }

         TuskData.setCurrentAct(player, 2);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setActForEvolution(2);
         }

         if (newlyUnlocked) {
            player.displayClientMessage(Component.translatable("message.jojo.tusk.act_awakened", new Object[]{2}), false);
         }

         sendSync(player);
         return true;
      } else {
         return false;
      }
   }

   public static boolean unlockAndSelectAct3(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK && TuskData.getUnlockedAct(player) >= 2) {
         boolean newlyUnlocked = TuskData.getUnlockedAct(player) < 3;
         if (newlyUnlocked) {
            TuskData.setUnlockedAct(player, 3);
         }

         TuskData.setCurrentAct(player, 3);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setActForEvolution(3);
         }

         if (newlyUnlocked) {
            player.displayClientMessage(Component.translatable("message.jojo.tusk.act_awakened", new Object[]{3}), false);
         }

         sendSync(player);
         return true;
      } else {
         return false;
      }
   }

   public static boolean unlockAndSelectAct4(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK && TuskData.getUnlockedAct(player) >= 3) {
         boolean newlyUnlocked = TuskData.getUnlockedAct(player) < 4;
         if (newlyUnlocked) {
            TuskData.setUnlockedAct(player, 4);
         }

         TuskData.setCurrentAct(player, 4);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setActForEvolution(4);
         }

         if (newlyUnlocked) {
            player.displayClientMessage(Component.translatable("message.jojo.tusk.act_awakened", new Object[]{4}), false);
         }

         sendSync(player);
         return true;
      } else {
         return false;
      }
   }

   public static void restoreNailsWithHerbalTea(ServerPlayer player) {
      TuskHerbalTeaSequence.tryStart(player);
   }

   public static void configureFullyUnlockedForCommand(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         TuskCombatHandler.resetForPowerChange(player);
         TuskRuntime.clear(player);
         TuskData.clearAll(player);
         TuskData.setUnlockedAct(player, 4);
         TuskData.setCurrentAct(player, 1);
         TuskData.restoreAllNails(player);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setActImmediately(1);
            tusk.setVisuallyHidden(false);
            tusk.cancelCombatActions();
         }

         sendSync(player);
         ModNetwork.sendSpinSync(player);
      }
   }

   public static void clearForPowerChange(ServerPlayer player) {
      if (player != null) {
         TuskCombatHandler.resetForPowerChange(player);
         TuskLeftClickCooldowns.clear(player.getUUID());
         TuskRuntime.clear(player);
         TuskData.clearAll(player);
      }
   }

   public static void sendSync(ServerPlayer player) {
      ModNetwork.sendTuskSync(player);
   }

   private static void consumeOneRightArm(ServerPlayer player) {
      if (player != null && !player.getAbilities().instabuild) {
         net.minecraft.world.item.Item target = (net.minecraft.world.item.Item)com.jojo.mod.registry.ModItems.SAINTS_CORPSE_RIGHT_ARM.get();
         for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            net.minecraft.world.item.ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && stack.is(target)) {
               stack.shrink(1);
               return;
            }
         }
      }
   }
}
