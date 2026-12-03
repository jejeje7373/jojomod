package com.jojo.mod.sequence;

import com.jojo.mod.JojoMod;
import com.jojo.mod.item.StandArrowItem;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class StandArrowServerSequence {
   private static final Map<UUID, StandArrowServerSequence.ServerSequenceData> ACTIVE = new HashMap<>();

   private StandArrowServerSequence() {
   }

   public static boolean isActive(ServerPlayer player) {
      return player != null && ACTIVE.containsKey(player.getUUID());
   }

   public static boolean start(ServerPlayer player) {
      if (player == null || ACTIVE.containsKey(player.getUUID())) {
         return false;
      } else if (StandManager.ownsAnyStand(player)) {
         player.displayClientMessage(Component.literal("You already have a Stand"), true);
         return false;
      } else {
         ItemStack stack = player.getMainHandItem();
         if (stack.getItem() instanceof StandArrowItem && !stack.isEmpty()) {
            StandArrowServerSequence.ServerSequenceData data = new StandArrowServerSequence.ServerSequenceData(
               player.getInventory().selected, player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()
            );
            ACTIVE.put(player.getUUID(), data);
            applyOwnerLock(player, data);
            player.level()
               .playSound(null, data.lockedX, data.lockedY, data.lockedZ, (SoundEvent)ModSounds.STAND_ARROW_USE.get(), SoundSource.PLAYERS, 1.35F, 1.0F);
            JojoMod.LOGGER.info("[StandArrowServerSequence] Started for {}", player.getName().getString());
            return true;
         } else {
            return false;
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.phase == Phase.END && event.player instanceof ServerPlayer player) {
         StandArrowServerSequence.ServerSequenceData data = ACTIVE.get(player.getUUID());
         if (data != null) {
            if (!player.isAlive()) {
               cancel(player, "player died");
            } else {
               protectPlayer(player);
               applyOwnerLock(player, data);
               if (!data.arrowConsumed && !hasOriginalArrow(player, data)) {
                  cancel(player, "arrow or selected slot changed before throw timing");
               } else {
                  data.tick++;
                  if (!data.vfxStarted && data.tick >= 80) {
                     data.vfxStarted = true;
                     ModNetwork.sendStandArrowAwakeningVfxToTracking(player, new Vec3(data.lockedX, data.lockedY, data.lockedZ), data.lockedYaw, 120);
                  }

                  if (!data.arrowConsumed && data.tick >= 200) {
                     consumeArrow(player, data);
                  }

                  if (data.tick >= 220) {
                     finish(player);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         ACTIVE.remove(player.getUUID());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingAttack(LivingAttackEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
         event.setCanceled(true);
         protectPlayer(player);
         applyOwnerLock(player, ACTIVE.get(player.getUUID()));
         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
         event.setAmount(0.0F);
         event.setCanceled(true);
         protectPlayer(player);
         applyOwnerLock(player, ACTIVE.get(player.getUUID()));
         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingDamage(LivingDamageEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
         event.setAmount(0.0F);
         event.setCanceled(true);
         protectPlayer(player);
         applyOwnerLock(player, ACTIVE.get(player.getUUID()));
         return;
      }
   }

   private static boolean hasOriginalArrow(ServerPlayer player, StandArrowServerSequence.ServerSequenceData data) {
      if (player.getInventory().selected != data.selectedSlot) {
         return false;
      } else {
         ItemStack stack = getOriginalSlotStack(player, data);
         return !stack.isEmpty() && stack.getItem() instanceof StandArrowItem;
      }
   }

   private static ItemStack getOriginalSlotStack(ServerPlayer player, StandArrowServerSequence.ServerSequenceData data) {
      return data.selectedSlot >= 0 && data.selectedSlot < player.getInventory().items.size()
         ? (ItemStack)player.getInventory().items.get(data.selectedSlot)
         : ItemStack.EMPTY;
   }

   private static void consumeArrow(ServerPlayer player, StandArrowServerSequence.ServerSequenceData data) {
      ItemStack source = getOriginalSlotStack(player, data);
      if (!source.isEmpty() && source.getItem() instanceof StandArrowItem) {
         source.shrink(1);
         player.getInventory().setChanged();
         player.inventoryMenu.broadcastChanges();
         data.arrowConsumed = true;
         resolveStandAwakening(player);
         JojoMod.LOGGER.info("[StandArrowServerSequence] Consumed Stand Arrow for {} at tick {}", player.getName().getString(), data.tick);
      } else {
         cancel(player, "original arrow missing at throw timing");
      }
   }

   private static void resolveStandAwakening(ServerPlayer var0) {
      StandMobSupport.resolveCombinedStandAwakening(var0);
   }

   private static void protectPlayer(ServerPlayer player) {
      player.setRemainingFireTicks(0);
      player.fallDistance = 0.0F;
      player.setAirSupply(player.getMaxAirSupply());
      player.hurtTime = 0;
      player.hurtDuration = 0;
   }

   private static void applyOwnerLock(ServerPlayer player, StandArrowServerSequence.ServerSequenceData data) {
      if (data != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         player.setPos(data.lockedX, data.lockedY, data.lockedZ);
         player.setYBodyRot(data.lockedYaw);
         player.yBodyRotO = data.lockedYaw;
         player.setYHeadRot(data.lockedYaw);
         player.yHeadRotO = data.lockedYaw;
         syncZeroMotion(player);
      }
   }

   private static void syncZeroMotion(ServerPlayer player) {
      ClientboundSetEntityMotionPacket packet = new ClientboundSetEntityMotionPacket(player);
      if (player.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(player, packet);
      }

      player.connection.send(packet);
   }

   private static void finish(ServerPlayer player) {
      ACTIVE.remove(player.getUUID());
      player.setDeltaMovement(Vec3.ZERO);
      JojoMod.LOGGER.info("[StandArrowServerSequence] Ended for {}", player.getName().getString());
   }

   private static void cancel(ServerPlayer player, String reason) {
      StandArrowServerSequence.ServerSequenceData data = ACTIVE.remove(player.getUUID());
      if (data != null && data.vfxStarted) {
         ModNetwork.sendStandArrowAwakeningVfxToTracking(player, new Vec3(data.lockedX, data.lockedY, data.lockedZ), data.lockedYaw, 0);
      }

      player.setDeltaMovement(Vec3.ZERO);
      JojoMod.LOGGER.info("[StandArrowServerSequence] Canceled for {}: {}", player.getName().getString(), reason);
   }

   private static final class ServerSequenceData {
      private final int selectedSlot;
      private final double lockedX;
      private final double lockedY;
      private final double lockedZ;
      private final float lockedYaw;
      private final float lockedPitch;
      private int tick;
      private boolean arrowConsumed;
      private boolean vfxStarted;

      private ServerSequenceData(int selectedSlot, double lockedX, double lockedY, double lockedZ, float lockedYaw, float lockedPitch) {
         this.selectedSlot = selectedSlot;
         this.lockedX = lockedX;
         this.lockedY = lockedY;
         this.lockedZ = lockedZ;
         this.lockedYaw = lockedYaw;
         this.lockedPitch = lockedPitch;
      }
   }
}
