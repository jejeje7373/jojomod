package com.jojo.mod.combat;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class ServerPlayerMovementLock {
   private ServerPlayerMovementLock() {
   }

   public static void apply(ServerPlayer player, double lockedX, double lockedY, double lockedZ) {
      if (player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         player.setPos(lockedX, lockedY, lockedZ);
         syncZeroMotion(player);
      }
   }

   public static void release(ServerPlayer player) {
      if (player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hasImpulse = true;
         player.hurtMarked = true;
         syncZeroMotion(player);
      }
   }

   private static void syncZeroMotion(ServerPlayer player) {
      if (player.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(player, new ClientboundSetEntityMotionPacket(player));
      }

      player.connection.send(new ClientboundSetEntityMotionPacket(player));
   }
}
