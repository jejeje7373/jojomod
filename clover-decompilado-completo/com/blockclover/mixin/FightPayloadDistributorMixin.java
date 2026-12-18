package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({PacketDistributor.class})
abstract class FightPayloadDistributorMixin {
   @Redirect(
      method = {"sendToPlayer", "sendToPlayersTrackingChunk"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$payload(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      FightPackets.send(connection.player, packet);
   }

   @Redirect(
      method = {"sendToPlayersTrackingEntity"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;sendToTrackingPlayers(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$tracking(ServerChunkCache cache, Entity actor, Packet<? super ClientGamePacketListener> packet) {
      FightPackets.sendToTracking(cache, actor, packet, false);
   }

   @Redirect(
      method = {"sendToPlayersTrackingEntityAndSelf"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;sendToTrackingPlayersAndSelf(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$trackingAndSelf(ServerChunkCache cache, Entity actor, Packet<? super ClientGamePacketListener> packet) {
      FightPackets.sendToTracking(cache, actor, packet, true);
   }

   @Redirect(
      method = {"sendToAllPlayers"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$all(PlayerList players, Packet<?> packet) {
      for (ServerPlayer viewer : players.getPlayers()) {
         FightPackets.send(viewer, packet);
      }
   }

   @Redirect(
      method = {"sendToPlayersInDimension"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/resources/ResourceKey;)V"
      )
   )
   private static void blockclover$dimension(PlayerList players, Packet<?> packet, ResourceKey<Level> dimension) {
      for (ServerPlayer viewer : players.getPlayers()) {
         if (viewer.level().dimension() == dimension) {
            FightPackets.send(viewer, packet);
         }
      }
   }

   @Redirect(
      method = {"sendToPlayersNear"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$near(
      PlayerList players, @Nullable Player excluded, double x, double y, double z, double radius, ResourceKey<Level> dimension, Packet<?> packet
   ) {
      for (ServerPlayer viewer : players.getPlayers()) {
         if (viewer != excluded && viewer.level().dimension() == dimension && viewer.distanceToSqr(x, y, z) < radius * radius) {
            FightPackets.send(viewer, packet);
         }
      }
   }
}
