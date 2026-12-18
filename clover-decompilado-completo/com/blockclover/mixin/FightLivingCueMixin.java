package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LivingEntity.class})
abstract class FightLivingCueMixin {
   @Redirect(
      method = {"take"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;sendToTrackingPlayers(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$pickup(ServerChunkCache chunks, Entity item, Packet<? super ClientGamePacketListener> packet) {
      FightPackets.sendToTracking(chunks, item, packet, false);
   }

   @Redirect(
      method = {"sendEffectToPassengers", "onEffectsRemoved"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$riderEffect(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      FightPackets.send(connection.player, packet);
   }
}
