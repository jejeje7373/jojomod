package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ServerEntity.class})
abstract class FightEntityPairingMixin {
   @Redirect(
      method = {"addPairing", "removePairing"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$pairing(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      FightPackets.send(connection.player, packet);
   }
}
