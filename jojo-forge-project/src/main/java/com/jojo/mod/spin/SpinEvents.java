package com.jojo.mod.spin;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskManager;
import com.jojo.mod.stand.tusk.TuskRuntime;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.Clone;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.StartTracking;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class SpinEvents {
   private SpinEvents() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onOwnedHorseAttacked(LivingAttackEvent event) {
      if (event.getEntity() instanceof Horse horse && event.getSource().getEntity() instanceof ServerPlayer attacker && SpinManager.isOwnedHorse(attacker, horse)
         )
       {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onTuskWormholeOwnerAttacked(LivingAttackEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && TuskCombatHandler.isWormholeProtected(player)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onTuskWormholeOwnerHurt(LivingHurtEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && TuskCombatHandler.isWormholeProtected(player)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onAct4VReleaseFall(LivingFallEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && TuskCombatHandler.consumeAct4VFallDamageImmunity(player)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onSpinUserDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         SpinSteelBallProtection.captureBeforeDeath(player);
      } else if (event.getEntity() instanceof Horse horse && horse.level() instanceof ServerLevel level) {
         SpinOwnedHorseRecall.forgetDeadHorse(level, horse);
      }
   }

   @SubscribeEvent
   public static void onHorseJoinedLevel(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Horse horse && event.getLevel() instanceof ServerLevel level) {
         SpinOwnedHorseRecall.observeLevelTransition(level, horse);
      }
   }

   @SubscribeEvent
   public static void onHorseLeftLevel(EntityLeaveLevelEvent event) {
      if (event.getEntity() instanceof Horse horse && event.getLevel() instanceof ServerLevel level) {
         SpinOwnedHorseRecall.observeLevelTransition(level, horse);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onSpinUserDeathDrops(LivingDropsEvent event) {
      SpinSteelBallProtection.removeProtectedDeathDrops(event);
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onSteelBallToss(ItemTossEvent event) {
      SpinSteelBallProtection.handleToss(event);
   }

   @SubscribeEvent
   public static void onMountChanged(EntityMountEvent event) {
      if (event.getEntityMounting() instanceof ServerPlayer player && event.getEntityBeingMounted() instanceof Horse horse && SpinData.isSpinUser(player)) {
         if (event.isMounting()) {
            SpinHorseController.cancelPendingDismount(player);
         } else {
            SpinHorseController.beginDismount(player, horse);
         }

         return;
      }
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.phase == Phase.END && event.player instanceof ServerPlayer player) {
         if (!SpinData.isSpinUser(player)) {
            TuskManager.tickPlayer(player);
         } else {
            SpinRuntime.State spinState = SpinRuntime.state(player);
            if (spinState.isCharging() && !player.getMainHandItem().is((Item)ModItems.STEEL_BALL.get())) {
               spinState.cancelCharge();
               ModNetwork.sendPlayerAnimationToTracking(player, "__jojo_stop_player_animation__");
            }

            SpinRuntime.tick(player);
            SpinManager.tickSpinCharge(player);
            SpinHorseController.tick(player);
            SpinOwnedHorseRecall.tick(player);
            TuskManager.tickPlayer(player);
            if (SpinData.hasCompletedLesson(player, 2)
               && !SpinData.isCorpseLeftArmBound(player)
               && SpinData.isCorpseRightArmAbsorbed(player)
               && player.serverLevel().getBiome(player.blockPosition()).is(Biomes.DESERT)) {
               SpinData.setCorpseLeftArmBound(player, true);
               ModNetwork.sendSpinCorpseBinding(player);
               ModNetwork.sendSpinSync(player);
            }

            int completedLessons = SpinData.getCompletedLessons(player);
            if (completedLessons >= 2) {
               boolean changed = false;
               if (!SpinData.hasObservedSunflower(player) && player.getInventory().contains(new ItemStack(Items.SUNFLOWER))) {
                  SpinData.setObservedSunflower(player, true);
                  changed = true;
               }

               if (!SpinData.hasObservedNautilus(player) && player.getInventory().contains(new ItemStack(Items.NAUTILUS_SHELL))) {
                  SpinData.setObservedNautilus(player, true);
                  changed = true;
               }

               if (changed) {
                  ModNetwork.sendSpinSync(player);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onClone(Clone event) {
      SpinData.copyPersistentStateAfterClone(event.getOriginal(), event.getEntity());
      TuskData.copyPersistentStateAfterClone(event.getOriginal(), event.getEntity());
      SpinOwnedHorseRecall.copyAfterClone(event.getOriginal(), event.getEntity());
      if (event.isWasDeath()) {
         SpinSteelBallProtection.restoreAfterDeathClone(event.getOriginal(), event.getEntity());
      }

      CompoundTag var1 = event.getOriginal().getPersistentData();
      if (var1.contains("jojo_sbr")) {
         event.getEntity().getPersistentData().put("jojo_sbr", var1.getCompound("jojo_sbr").copy());
      }
   }

   @SubscribeEvent
   public static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         ModNetwork.sendSpinSync(player);
         TuskManager.sendSync(player);
         TuskAct4VTimeStopManager.syncTo(player);
      }
   }

   @SubscribeEvent
   public static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         ModNetwork.sendSpinSync(player);
         TuskManager.sendSync(player);
         TuskAct4VTimeStopManager.syncTo(player);
      }
   }

   @SubscribeEvent
   public static void onChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         ModNetwork.sendSpinSync(player);
         TuskManager.sendSync(player);
         TuskAct4VTimeStopManager.syncTo(player);
      }
   }

   @SubscribeEvent
   public static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer subject) {
         ModNetwork.sendSpinPresentation(observer, subject);
      }
   }

   @SubscribeEvent
   public static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         TuskCombatHandler.resetForPowerChange(player);
         com.jojo.mod.stand.tusk.TuskLeftClickCooldowns.clear(player.getUUID());
         SpinOwnedHorseRecall.onLogout(player);
         SpinRuntime.clear(player);
         SpinHorseController.clear(player);
         TuskRuntime.clear(player);
         SpinSteelBallProtection.clearDropConfirmation(player);
      }
   }
}
