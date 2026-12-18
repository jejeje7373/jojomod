package com.blockclover.mixin;

import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightPackets;
import com.blockclover.encounter.FightWireAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ServerLevel.class})
abstract class FightSoundMixin {
   @WrapOperation(
      method = {"playSeededSound", "levelEvent"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"
      )}
   )
   private void blockclover$localCue(
      PlayerList players,
      @Nullable Player except,
      double x,
      double y,
      double z,
      double range,
      ResourceKey<Level> dimension,
      Packet<?> packet,
      Operation<Void> original,
      @Local(argsOnly = true,ordinal = 0) @Nullable Entity source
   ) {
      ServerLevel level = (ServerLevel)this;
      Entity producer = FightCueOrigin.current();
      Entity subject = packet instanceof ClientboundSoundEntityPacket sound ? level.getEntity(sound.getId()) : source;
      Entity actor = producer != null ? producer : subject;
      if (actor == null && !(packet instanceof ClientboundSoundEntityPacket)) {
         original.call(new Object[]{players, except, x, y, z, range, dimension, packet});
      } else {
         Runnable deliver = () -> {
            double radius = Math.abs(range);
            Set<UUID> roster = FightPackets.privateCueRoster(actor);
            if (roster != null) {
               for (UUID id : roster) {
                  ServerPlayer viewer = players.getPlayer(id);
                  if (viewer != null && viewer.level() == level && viewer != except && viewer.distanceToSqr(x, y, z) < radius * radius) {
                     blockclover$sendCue(viewer, actor, subject, packet);
                  }
               }
            } else {
               for (ServerPlayer viewer : Double.isFinite(radius) && !(radius > 128.0)
                  ? level.getEntitiesOfClass(ServerPlayer.class, new AABB(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius), p -> true)
                  : level.players()) {
                  if (viewer != except && viewer.distanceToSqr(x, y, z) < radius * radius) {
                     blockclover$sendCue(viewer, actor, subject, packet);
                  }
               }
            }
         };
         if (actor == null) {
            deliver.run();
         } else {
            FightCueOrigin.run(actor, deliver);
         }
      }
   }

   @Unique
   private static void blockclover$sendCue(ServerPlayer viewer, @Nullable Entity actor, @Nullable Entity subject, Packet<?> packet) {
      if (!(packet instanceof ClientboundLevelEventPacket) || subject == null || subject == actor || FightGroups.canTrack(viewer, subject)) {
         FightPackets.send(viewer, packet);
      } else if (FightWireAudit.active()) {
         FightWireAudit.record(viewer, packet, false);
      }
   }
}
