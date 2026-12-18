package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({PlayerList.class})
abstract class FightRiderEffectsMixin {
   @Redirect(
      method = {"sendActiveEffects"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private void blockclover$initialEffects(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      FightPackets.send(connection.player, packet);
   }
}
