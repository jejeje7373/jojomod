package com.jojo.mod.stand.theworld;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.mining.StandBarrageMiningSystem;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskData;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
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
public final class TheWorldEvents {
   private static final float STAND_GUARD_DAMAGE_MULTIPLIER = 0.2F;
   private static final Set<UUID> GUARD_SUPER_ARMOR_PENDING = new HashSet<>();

   private TheWorldEvents() {
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.player instanceof ServerPlayer player) {
         TheWorldTimeStopManager.enforceFrozenEntity(player);
         if (event.phase == Phase.END) {
            TheWorldCombatRuntime.tickPlayer(player);
            TheWorldTimeStopManager.enforceFrozenEntity(player);
            GUARD_SUPER_ARMOR_PENDING.remove(player.getUUID());
         }
      }
   }

   @SubscribeEvent
   public static void onLevelTick(LevelTickEvent event) {
      if (event.phase == Phase.END && event.level instanceof ServerLevel level) {
         TheWorldTimeStopManager.tick(level);
         TuskAct4VTimeStopManager.tick(level);
         TheWorldStoppedDamageQueue.tick(level);
         if (TheWorldTimeStopManager.isActive(level) || (level.getGameTime() & 1L) == 0L) {
            for (ServerPlayer player : level.players()) {
               TheWorldCombatRuntime.sendSync(player);
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onLivingAttack(LivingAttackEvent event) {
      LivingEntity target = event.getEntity();
      Entity attacker = event.getSource().getEntity();
      if (!TheWorldStoppedDamageQueue.isApplyingQueuedDamage()) {
         if (attacker != null && TheWorldTimeStopManager.shouldFreeze(attacker)) {
            cancel(event);
         } else {
            if (target instanceof ServerPlayer player) {
               if (event.getSource().getDirectEntity() instanceof Projectile projectile
                  && (TheWorldCombatRuntime.isRushActive(player) || TuskCombatHandler.isAct4BarrageActive(player))) {
                  Entity projectileOwner = projectile.getOwner();
                  if (projectileOwner == null || projectileOwner != player && !player.isAlliedTo(projectileOwner)) {
                     projectile.discard();
                     cancel(event);
                     return;
                  }
               }

               if (TheWorldCombatRuntime.tryTriggerCounter(player, event.getSource())) {
                  cancel(event);
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         if (isFrontStandGuard(player, event.getSource())) {
            event.setAmount(Math.max(0.0F, event.getAmount() * 0.2F));
            GUARD_SUPER_ARMOR_PENDING.add(player.getUUID());
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingKnockBack(LivingKnockBackEvent event) {
      if (TheWorldCombatRuntime.isTimeStopSuperArmor(event.getEntity())) {
         event.setCanceled(true);
      } else {
         if (event.getEntity() != null && GUARD_SUPER_ARMOR_PENDING.contains(event.getEntity().getUUID())) {
            event.setCanceled(true);
         }
      }
   }

   public static boolean consumeGuardSuperArmor(LivingEntity target) {
      return target != null && GUARD_SUPER_ARMOR_PENDING.remove(target.getUUID());
   }

   private static boolean isFrontStandGuard(ServerPlayer player, DamageSource source) {
      if (!CombatModeData.isCombatMode(player)) {
         return false;
      } else {
         AbstractStandEntity stand = StandManager.findOwnedStand(player);
         if (stand != null && stand.isBlockHeld() && stand.getActionState().isBlocking()) {
            if (stand instanceof TuskStandEntity && TuskData.getCurrentAct(player) != 4) {
               return false;
            } else {
               Vec3 sourcePosition = null;
               Entity direct = source.getDirectEntity();
               Entity attacker = source.getEntity();
               if (direct != null && direct != player) {
                  sourcePosition = direct.getBoundingBox().getCenter();
               } else if (attacker != null && attacker != player) {
                  sourcePosition = attacker.getBoundingBox().getCenter();
               } else if (source.getSourcePosition() != null) {
                  sourcePosition = source.getSourcePosition();
               }

               if (sourcePosition == null) {
                  return false;
               } else {
                  Vec3 towardSource = sourcePosition.subtract(player.getBoundingBox().getCenter());
                  Vec3 horizontalTowardSource = new Vec3(towardSource.x, 0.0, towardSource.z);
                  if (horizontalTowardSource.lengthSqr() < 1.0E-6) {
                     return true;
                  } else {
                     float yawRadians = player.getYRot() * 0.017453292F;
                     Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
                     return forward.dot(horizontalTowardSource.normalize()) >= 0.0;
                  }
               }
            }
         } else {
            return false;
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onAttackEntity(AttackEntityEvent event) {
      if (isLocked(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLeftClickBlock(LeftClickBlock event) {
      Player player;
      boolean var10000;
      label22: {
         player = event.getEntity();
         if (player instanceof ServerPlayer serverPlayer
            && CombatModeData.isCombatMode(serverPlayer)
            && StandManager.findOwnedStand(serverPlayer) != null
            && !TheWorldTimeStopManager.isOwner(serverPlayer)) {
            var10000 = true;
            break label22;
         }

         var10000 = false;
      }

      boolean standCombatOwnsLeftClick = var10000;
      if (standCombatOwnsLeftClick || isLocked(player)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickBlock(RightClickBlock event) {
      if (isLocked(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRightClickItem(RightClickItem event) {
      if (isLocked(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onEntityInteract(EntityInteract event) {
      if (isLocked(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onBreakBlock(BreakEvent event) {
      if (!StandBarrageMiningSystem.isBarrageBreak(event.getPlayer())) {
         if (isLocked(event.getPlayer())) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         TheWorldCombatRuntime.clear(player);
         TheWorldCombatRuntime.sendSync(player);
         ModNetwork.sendTimeStopAuthority(player);
      }
   }

   @SubscribeEvent
   public static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         TheWorldCombatRuntime.clear(player);
      }
   }

   @SubscribeEvent
   public static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         TheWorldCombatRuntime.clear(player);
         TheWorldCombatRuntime.sendSync(player);
         ModNetwork.sendTimeStopAuthority(player);
      }
   }

   @SubscribeEvent
   public static void onDimensionChange(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         TheWorldCombatRuntime.clear(player);
         TheWorldCombatRuntime.sendSync(player);
         ModNetwork.sendTimeStopAuthority(player);
      }
   }

   @SubscribeEvent
   public static void onLevelUnload(Unload event) {
      if (event.getLevel() instanceof ServerLevel level) {
         TheWorldTimeStopManager.clearDimension(level);
         TuskAct4VTimeStopManager.clearDimension(level);
      }
   }

   private static boolean isLocked(Player player) {
      return !(player instanceof ServerPlayer serverPlayer)
         ? false
         : TheWorldTimeStopManager.isFrozen(serverPlayer) || TheWorldCombatRuntime.isActionLocked(serverPlayer);
   }

   private static void cancel(LivingAttackEvent event) {
      if (event.isCancelable()) {
         event.setCanceled(true);
      }
   }
}
