package com.jojo.mod.sequence;

import com.jojo.mod.JojoMod;
import com.jojo.mod.item.StoneMaskItem;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.VampireManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import software.bernie.geckolib.animatable.GeoItem;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class StoneMaskServerSequence {
   private static final int SPIKES_OUT_TICK = 66;
   private static final int TOTAL_TICKS = 280;
   private static final Map<UUID, StoneMaskServerSequence.ServerSequenceData> ACTIVE = new HashMap<>();

   private StoneMaskServerSequence() {
   }

   public static boolean isActive(ServerPlayer player) {
      return player != null && ACTIVE.containsKey(player.getUUID());
   }

   public static boolean start(ServerPlayer player) {
      UUID id = player.getUUID();
      if (ACTIVE.containsKey(id)) {
         return false;
      } else if (VampireData.isVampire(player)) {
         return false;
      } else {
         ItemStack stack = player.getMainHandItem();
         if (!(stack.getItem() instanceof StoneMaskItem)) {
            return false;
         } else {
            ACTIVE.put(
               id,
               new StoneMaskServerSequence.ServerSequenceData(
                  player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.getInventory().selected
               )
            );
            JojoMod.LOGGER.info("[StoneMaskServerSequence] Started for {}", player.getName().getString());
            return true;
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.phase == Phase.END) {
         if (event.player instanceof ServerPlayer player) {
            UUID var4 = player.getUUID();
            StoneMaskServerSequence.ServerSequenceData data = ACTIVE.get(var4);
            if (data != null) {
               data.tick++;
               protectPlayer(player);
               lockPlayer(player, data);
               if (!data.spikesTriggered && data.tick >= 66) {
                  data.spikesTriggered = true;
                  triggerSpikesOut(player);
               }

               if (data.tick >= 280) {
                  triggerResetIdle(player);
                  consumeUsedStoneMask(player, data);
                  VampireManager.makeVampire(player);
                  ACTIVE.remove(var4);
                  JojoMod.LOGGER.info("[StoneMaskServerSequence] Ended for {}", player.getName().getString());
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
      if (event.getEntity() instanceof ServerPlayer player) {
         if (isActive(player)) {
            event.setCanceled(true);
            protectPlayer(player);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         if (isActive(player)) {
            event.setAmount(0.0F);
            event.setCanceled(true);
            protectPlayer(player);
         }
      }
   }

   private static void protectPlayer(ServerPlayer player) {
      player.setRemainingFireTicks(0);
      player.fallDistance = 0.0F;
      player.setAirSupply(player.getMaxAirSupply());
   }

   private static void lockPlayer(ServerPlayer player, StoneMaskServerSequence.ServerSequenceData data) {
      player.setDeltaMovement(0.0, 0.0, 0.0);
      player.moveTo(data.x, data.y, data.z, data.yRot, data.xRot);
      player.xo = data.x;
      player.yo = data.y;
      player.zo = data.z;
      player.yRotO = data.yRot;
      player.xRotO = data.xRot;
      player.setYHeadRot(data.yRot);
      player.yHeadRotO = data.yRot;
      player.setYBodyRot(data.yRot);
      player.yBodyRotO = data.yRot;
      player.setOldPosAndRot();
   }

   private static void consumeUsedStoneMask(ServerPlayer player, StoneMaskServerSequence.ServerSequenceData data) {
      if (!data.maskConsumed) {
         data.maskConsumed = true;
         ItemStack stack = ItemStack.EMPTY;
         if (data.selectedSlot >= 0 && data.selectedSlot < player.getInventory().items.size()) {
            stack = (ItemStack)player.getInventory().items.get(data.selectedSlot);
         }

         if (!(stack.getItem() instanceof StoneMaskItem)) {
            stack = player.getMainHandItem();
         }

         if (!(stack.getItem() instanceof StoneMaskItem)) {
            JojoMod.LOGGER.warn("[StoneMaskServerSequence] Cannot consume Stone Mask: item is no longer in the original slot or main hand");
         } else {
            stack.shrink(1);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            JojoMod.LOGGER.info("[StoneMaskServerSequence] Consumed Stone Mask for {}", player.getName().getString());
         }
      }
   }

   private static void triggerSpikesOut(ServerPlayer player) {
      ItemStack stack = player.getMainHandItem();
      if (stack.getItem() instanceof StoneMaskItem stoneMaskItem) {
         if (player.level() instanceof ServerLevel serverLevel) {
            long var7 = GeoItem.getOrAssignId(stack, serverLevel);
            stoneMaskItem.triggerAnim(player, var7, "stone_mask_controller", "spikes_out");
            JojoMod.LOGGER.info("[StoneMaskServerSequence] Triggered stone_mask.spikes_out");
         }
      } else {
         JojoMod.LOGGER.warn("[StoneMaskServerSequence] Cannot trigger spikes_out: main hand item is not StoneMaskItem");
      }
   }

   private static void triggerResetIdle(ServerPlayer player) {
      ItemStack stack = player.getMainHandItem();
      if (stack.getItem() instanceof StoneMaskItem stoneMaskItem) {
         if (player.level() instanceof ServerLevel serverLevel) {
            long var7 = GeoItem.getOrAssignId(stack, serverLevel);
            stoneMaskItem.triggerAnim(player, var7, "stone_mask_controller", "reset_idle");
            JojoMod.LOGGER.info("[StoneMaskServerSequence] Triggered stone_mask.reset_idle");
         }
      }
   }

   private static final class ServerSequenceData {
      private final double x;
      private final double y;
      private final double z;
      private final float yRot;
      private final float xRot;
      private final int selectedSlot;
      private int tick = 0;
      private boolean spikesTriggered = false;
      private boolean maskConsumed = false;

      private ServerSequenceData(double x, double y, double z, float yRot, float xRot, int selectedSlot) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.yRot = yRot;
         this.xRot = xRot;
         this.selectedSlot = selectedSlot;
      }
   }
}
