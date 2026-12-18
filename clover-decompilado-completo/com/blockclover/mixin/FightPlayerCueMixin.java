package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ServerPlayer.class})
abstract class FightPlayerCueMixin {
   @Redirect(
      method = {"crit", "magicCrit"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;sendToTrackingPlayersAndSelf(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$crit(ServerChunkCache chunks, Entity attacker, Packet<? super ClientGamePacketListener> packet) {
      FightPackets.sendToTracking(chunks, attacker, packet, true);
   }

   @Redirect(
      method = {"startRiding", "removeVehicle"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$ride(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      FightPackets.send(connection.player, packet);
   }
}
