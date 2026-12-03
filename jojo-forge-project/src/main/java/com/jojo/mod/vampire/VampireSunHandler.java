package com.jojo.mod.vampire;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public final class VampireSunHandler {
   private static final int BURN_SECONDS = 8;
   private static final int REFRESH_INTERVAL_TICKS = 20;

   private VampireSunHandler() {
   }

   public static void tickSunBurn(ServerPlayer player) {
      if (player != null && !player.level().isClientSide()) {
         if (VampireData.isVampire(player)) {
            if (!isSunBurnImmune(player)) {
               if (isExposedToDaylight(player)) {
                  if (!player.isOnFire() || player.tickCount % 20 == 0) {
                     player.setSecondsOnFire(8);
                  }
               }
            }
         }
      }
   }

   private static boolean isSunBurnImmune(ServerPlayer player) {
      return player.isCreative() || player.isSpectator() || player.isInvulnerable() || player.fireImmune() || player.isInWaterRainOrBubble() || hasHeadProtection(player);
   }

   private static boolean hasHeadProtection(ServerPlayer player) {
      ItemStack headItem = player.getItemBySlot(EquipmentSlot.HEAD);
      return !headItem.isEmpty();
   }

   private static boolean isExposedToDaylight(ServerPlayer player) {
      if (!(player.level() instanceof ServerLevel level)) {
         return false;
      } else if (level.dimensionType().hasSkyLight() && level.isDay()) {
         BlockPos eyePos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
         BlockPos feetPos = player.blockPosition();
         return level.canSeeSky(eyePos) || level.canSeeSky(feetPos);
      } else {
         return false;
      }
   }
}
