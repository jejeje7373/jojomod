package com.jojo.mod.stand.tusk;

import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.mining.StandBarrageMiningSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.event.level.BlockEvent.BreakEvent;
import net.minecraftforge.event.level.LevelEvent.Unload;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class TuskAct4VTimeStopEvents {
   private TuskAct4VTimeStopEvents() {
   }

   @SubscribeEvent
   public static void onLevelTick(LevelTickEvent event) {
      if (event.phase == Phase.END && event.level instanceof ServerLevel level) {
         TuskAct4VTimeStopManager.tick(level);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onAttackEntity(AttackEntityEvent event) {
      if (isFrozen(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLeftClickBlock(LeftClickBlock event) {
      if (isFrozen(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickBlock(RightClickBlock event) {
      if (isFrozen(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickItem(RightClickItem event) {
      if (isFrozen(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onEntityInteract(EntityInteract event) {
      if (isFrozen(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onBreakBlock(BreakEvent event) {
      if (!StandBarrageMiningSystem.isBarrageBreak(event.getPlayer())) {
         if (isFrozen(event.getPlayer())) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public static void onLevelUnload(Unload event) {
      if (event.getLevel() instanceof ServerLevel level) {
         TuskAct4VTimeStopManager.clearDimension(level);
      }
   }

   private static boolean isFrozen(Player player) {
      if (player instanceof ServerPlayer serverPlayer && TuskAct4VTimeStopManager.shouldFreeze(serverPlayer)) {
         return true;
      }

      return false;
   }

   public static boolean isProtectedDuringAct4V(LivingEntity var0) {
      if (var0 instanceof ServerPlayer var4) {
         return TuskCombatHandler.isAct4VInvulnerable(var4);
      } else if (!(var0 instanceof AbstractStandEntity var1)) {
         return false;
      } else {
         if (var1.getOwnerPlayer() instanceof ServerPlayer var3 && TuskCombatHandler.isAct4VInvulnerable(var3)) {
            return true;
         }

         return false;
      }
   }

   public static boolean isStandOwnerCreativeOrInvulnerable(LivingEntity var0) {
      if (var0 instanceof AbstractStandEntity var1) {
         Player var2 = var1.getOwnerPlayer();
         if (var2 != null) {
            Abilities var3 = var2.getAbilities();
            if (!var2.isCreative() && (var3 == null || !var3.invulnerable)) {
               if (var2 instanceof ServerPlayer var4 && TuskCombatHandler.isAct4VInvulnerable(var4)) {
                  return true;
               }

               return false;
            }

            return true;
         }
      }

      return false;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingAttack(LivingAttackEvent var0) {
      LivingEntity var1 = var0.getEntity();
      if (isProtectedDuringAct4V(var1) || isStandOwnerCreativeOrInvulnerable(var1)) {
         var0.setCanceled(true);
      } else if (TuskCombatHandler.isActiveAct4VHitVictim(var1) && !TuskCombatHandler.isAct4VSequenceOwnerDamage(var1, var0.getSource())) {
         var0.setCanceled(true);
      } else {
         Entity var2 = var0.getSource().getEntity();
         if (var2 != null && TuskAct4VTimeStopManager.shouldFreeze(var2) && var0.isCancelable()) {
            var0.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingHurt(LivingHurtEvent var0) {
      LivingEntity var1 = var0.getEntity();
      if (isProtectedDuringAct4V(var1) || isStandOwnerCreativeOrInvulnerable(var1)) {
         var0.setAmount(0.0F);
         var0.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingDamage(LivingDamageEvent var0) {
      LivingEntity var1 = var0.getEntity();
      if (!isProtectedDuringAct4V(var1) && !isStandOwnerCreativeOrInvulnerable(var1)) {
         if (TuskCombatHandler.isActiveAct4VHitVictim(var1)) {
            float var2 = Math.max(0.5F, TuskCombatHandler.ACT4_V_HIT_NONLETHAL_MIN_HEALTH);
            float var3 = var1.getHealth();
            if (var3 <= var2) {
               var0.setAmount(0.0F);
               var0.setCanceled(true);
            } else {
               float var4 = Math.max(0.0F, var3 - var2);
               if (var0.getAmount() > var4) {
                  var0.setAmount(var4);
               }
            }
         }
      } else {
         var0.setAmount(0.0F);
         var0.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingDeath(LivingDeathEvent var0) {
      LivingEntity var1 = var0.getEntity();
      if (var1 instanceof AbstractStandEntity var2) {
         Player var3 = var2.getOwnerPlayer();
         if (var3 != null && var3.isAlive() && !var3.isRemoved()) {
            var0.setCanceled(true);
            var2.setHealth(Math.max(1.0F, var2.getMaxHealth()));
            var2.deathTime = 0;
            return;
         }
      }

      if (TuskCombatHandler.isActiveAct4VHitVictim(var1)) {
         var0.setCanceled(true);
         var1.setHealth(Math.max(0.5F, var1.getHealth()));
         var1.deathTime = 0;
      } else {
         if (isProtectedDuringAct4V(var1)) {
            var0.setCanceled(true);
            if (var1.getHealth() <= 0.0F) {
               var1.setHealth(Math.max(1.0F, var1.getHealth()));
            }

            var1.deathTime = 0;
         }
      }
   }
}
