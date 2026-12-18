package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerEntity.Synchronizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ServerEntity.class})
abstract class FightPassengerCueMixin {
   @Redirect(
      method = {"sendChanges"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerEntity$Synchronizer;sendToTrackingPlayersFiltered(Lnet/minecraft/network/protocol/Packet;Ljava/util/function/Predicate;)V"
      )
   )
   private void blockclover$passengers(Synchronizer watchers, Packet<? super ClientGamePacketListener> packet, Predicate<ServerPlayer> include) {
      FightPackets.sendToTracking(watchers, packet, include);
   }
}
