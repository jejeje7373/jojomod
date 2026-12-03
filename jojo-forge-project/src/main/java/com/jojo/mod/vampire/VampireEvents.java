package com.jojo.mod.vampire;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.mining.StandBarrageMiningSystem;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.vampire.skill.VampireFrozenState;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import com.jojo.mod.vampire.skill.impl.LaserSkill;
import com.jojo.mod.vampire.skill.impl.VampireWeakUltimateSkill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick;
import net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent;
import net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.Clone;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.StartTracking;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.event.level.BlockEvent.BreakEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class VampireEvents {
   private VampireEvents() {
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.phase == Phase.END) {
         if (event.player instanceof ServerPlayer player) {
            VampireNightVisionHandler.tickNightVision(player);
            if (VampireData.isVampire(player)) {
               VampireSunHandler.tickSunBurn(player);
               VampireData.tickAttackCooldown(player);
               VampireSkillRuntime.tickPlayer(player);
               VampireCombatHandler.tickSelfDashAndMovementLock(player);
               VampireCombatHandler.tickPendingPunches(player);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLivingTick(LivingTickEvent event) {
      LivingEntity entity = event.getEntity();
      if (!entity.level().isClientSide()) {
         VampireWeakUltimateSkill.ensureCapturedTargetSurvival(entity);
         VampireStunHandler.tickStun(entity);
         VampireFrozenState.tickFrozen(entity);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingAttack(LivingAttackEvent event) {
      if (isDamageFromLockedEntity(event.getSource())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      } else if (VampireWeakUltimateSkill.shouldBlockIncomingDamage(event.getEntity())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      } else if (BloodsuckingSkill.shouldBlockIncomingDamage(event.getEntity())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      } else if (BloodsuckingSkill.isInternalDamageTarget(event.getEntity())
         || VampireWeakUltimateSkill.isInternalDamageTarget(event.getEntity())
         || !VampireSkillRuntime.handleOwnerAttack(event)) {
         ;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingHurt(LivingHurtEvent event) {
      if (isDamageFromLockedEntity(event.getSource())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      } else if (VampireWeakUltimateSkill.shouldBlockIncomingDamage(event.getEntity())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      } else if (BloodsuckingSkill.shouldBlockIncomingDamage(event.getEntity())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      } else if (BloodsuckingSkill.isInternalDamageTarget(event.getEntity())
         || VampireWeakUltimateSkill.isInternalDamageTarget(event.getEntity())
         || !VampireSkillRuntime.handleOwnerHurt(event)) {
         VampireFrozenState.applyNextDamageMultiplier(event);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingDamage(LivingDamageEvent event) {
      if (isDamageFromLockedEntity(event.getSource())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      } else if (VampireWeakUltimateSkill.shouldBlockIncomingDamage(event.getEntity())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         event.setAmount(0.0F);
      } else {
         if (BloodsuckingSkill.shouldBlockIncomingDamage(event.getEntity())) {
            if (event.isCancelable()) {
               event.setCanceled(true);
            }

            event.setAmount(0.0F);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onWeakNonLethalDamageFinal(LivingDamageEvent event) {
      if (VampireWeakUltimateSkill.isInternalNonLethalDamageTarget(event.getEntity())) {
         event.setAmount(VampireWeakUltimateSkill.capInternalNonLethalDamage(event.getEntity(), event.getAmount()));
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST,
      receiveCanceled = true
   )
   public static void onWeakCapturedTargetDeath(LivingDeathEvent event) {
      LivingEntity entity = event.getEntity();
      if (VampireWeakUltimateSkill.shouldPreventCapturedTargetDeath(entity)) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         VampireWeakUltimateSkill.restoreNonLethalHealthAfterPreventedDeath(entity);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingKnockBack(LivingKnockBackEvent event) {
      if (LaserSkill.isSuperArmorActive(event.getEntity())
         || BloodsuckingSkill.isGrabbed(event.getEntity())
         || BloodsuckingSkill.shouldBlockIncomingDamage(event.getEntity())
         || VampireWeakUltimateSkill.shouldBlockIncomingDamage(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onStunnedUseItemStart(Start event) {
      if (shouldCancelUseOrInteract(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onStunnedUseItemTick(Tick event) {
      if (shouldCancelUseOrInteract(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onStunnedJump(LivingJumpEvent event) {
      LivingEntity entity = event.getEntity();
      if (isActionLocked(entity)) {
         Vec3 motion = entity.getDeltaMovement();
         entity.setDeltaMovement(motion.x, Math.min(0.0, motion.y), motion.z);
         entity.hasImpulse = true;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onVanillaAttackEntity(AttackEntityEvent event) {
      if (isActionLocked(event.getEntity())) {
         event.setCanceled(true);
      } else {
         if (!event.getEntity().level().isClientSide() && shouldInterceptVanillaLeftClick(event.getEntity())) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLeftClickBlock(LeftClickBlock event) {
      if (isActionLocked(event.getEntity())) {
         event.setCanceled(true);
      } else {
         if (!event.getEntity().level().isClientSide()
            && shouldInterceptVanillaLeftClick(event.getEntity())
            && !isTimeStopOwnerBlockInteraction(event.getEntity())) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickBlock(RightClickBlock event) {
      if (isActionLocked(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickItem(RightClickItem event) {
      if (isActionLocked(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onEntityInteract(EntityInteract event) {
      if (isActionLocked(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onEntityInteractSpecific(EntityInteractSpecific event) {
      if (isActionLocked(event.getEntity())) {
         event.getEntity().stopUsingItem();
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onBreakBlock(BreakEvent event) {
      if (!StandBarrageMiningSystem.isBarrageBreak(event.getPlayer())) {
         if (isActionLocked(event.getPlayer())) {
            event.setCanceled(true);
         } else {
            if (shouldInterceptVanillaLeftClick(event.getPlayer()) && !isTimeStopOwnerBlockInteraction(event.getPlayer())) {
               event.setCanceled(true);
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onStunnedProjectileSpawn(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof AbstractArrow arrow) {
         if (arrow.getOwner() instanceof LivingEntity living && isDamageBlockedEntity(living) || isLikelyFromStunnedSkeleton(arrow)) {
            if (event.isCancelable()) {
               event.setCanceled(true);
            } else {
               arrow.discard();
            }
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerClone(Clone event) {
      VampireData.copyPersistentStateAfterClone(event.getOriginal(), event.getEntity());
      VampireSkillRuntime.clear(event.getOriginal());
      VampireSkillRuntime.clear(event.getEntity());
   }

   @SubscribeEvent
   public static void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
      VampireCombatHandler.cancelPendingPunch(event.getEntity());
      VampireSkillRuntime.clear(event.getEntity());
      VampireStunHandler.clear(event.getEntity());
      VampireFrozenState.clear(event.getEntity(), false);
   }

   @SubscribeEvent
   public static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof LivingEntity target && VampireFrozenState.isVisualActive(target)) {
         ModNetwork.sendVampireFrozenVisual(observer, target, VampireFrozenState.getFrozenTicks(target));
      }
   }

   @SubscribeEvent
   public static void onPlayerLoggedIn(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         VampireFrozenState.clear(player, false);
         VampireStunHandler.clear(player);
         VampireSkillRuntime.clear(player);
         VampireData.resetCombat(player);
         VampireManager.sync(player);
      }
   }

   @SubscribeEvent
   public static void onPlayerRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         VampireFrozenState.clear(player, false);
         VampireStunHandler.clear(player);
         VampireData.resetCombat(player);
         VampireCombatHandler.cancelPendingPunch(player);
         VampireSkillRuntime.clear(player);
         VampireManager.sync(player);
      }
   }

   @SubscribeEvent
   public static void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         VampireFrozenState.clear(player, false);
         VampireStunHandler.clear(player);
         VampireData.resetCombat(player);
         VampireCombatHandler.cancelPendingPunch(player);
         VampireSkillRuntime.clear(player);
         VampireManager.sync(player);
      }
   }

   private static boolean isTimeStopOwnerBlockInteraction(Player player) {
      if (player instanceof ServerPlayer serverPlayer && TheWorldTimeStopManager.isOwner(serverPlayer)) {
         return true;
      }

      return false;
   }

   private static boolean shouldInterceptVanillaLeftClick(Player player) {
      if (player == null || !VampireData.isCombatMode(player)) {
         return false;
      } else if (VampireData.isVampire(player)) {
         return true;
      } else {
         if (player instanceof ServerPlayer serverPlayer && StandManager.hasOwnedStand(serverPlayer)) {
            return true;
         }

         return false;
      }
   }

   private static boolean isLikelyFromStunnedSkeleton(AbstractArrow arrow) {
      return arrow != null && !arrow.level().isClientSide()
         ? !arrow.level().getEntitiesOfClass(AbstractSkeleton.class, arrow.getBoundingBox().inflate(4.0), VampireStunHandler::isStunned).isEmpty()
         : false;
   }

   private static boolean shouldCancelUseOrInteract(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else {
         return !VampireFrozenState.isFrozen(entity)
               && !VampireStunHandler.isHardStunned(entity)
               && !BloodsuckingSkill.isGrabbed(entity)
               && !VampireWeakUltimateSkill.isCinematicActor(entity)
            ? entity instanceof ServerPlayer && VampireStunHandler.isStunned(entity)
            : true;
      }
   }

   private static boolean isActionLocked(LivingEntity entity) {
      return entity == null
         ? false
         : VampireFrozenState.isFrozen(entity)
            || VampireStunHandler.isStunned(entity)
            || BloodsuckingSkill.isGrabbed(entity)
            || VampireWeakUltimateSkill.isCinematicActor(entity);
   }

   private static boolean isDamageFromLockedEntity(DamageSource source) {
      if (source == null) {
         return false;
      } else {
         if (source.getEntity() instanceof LivingEntity attacker && isDamageBlockedEntity(attacker)) {
            return true;
         }

         if (source.getDirectEntity() instanceof LivingEntity direct && isDamageBlockedEntity(direct)) {
            return true;
         }

         return false;
      }
   }

   private static boolean isDamageBlockedEntity(LivingEntity entity) {
      return entity == null
         ? false
         : VampireFrozenState.isFrozen(entity)
            || VampireStunHandler.isStunned(entity)
            || BloodsuckingSkill.isGrabbed(entity)
            || VampireWeakUltimateSkill.isCapturedTarget(entity);
   }
}
