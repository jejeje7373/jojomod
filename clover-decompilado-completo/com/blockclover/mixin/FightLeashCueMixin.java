package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Leashable.class})
interface FightLeashCueMixin {
   @Redirect(
      method = {"dropLeash(Lnet/minecraft/world/entity/Entity;ZZ)V", "setLeashedTo(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Z)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;sendToTrackingPlayers(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$leash(ServerChunkCache chunks, Entity leashed, Packet<? super ClientGamePacketListener> packet) {
      FightPackets.sendToTracking(chunks, leashed, packet, false);
   }
}
