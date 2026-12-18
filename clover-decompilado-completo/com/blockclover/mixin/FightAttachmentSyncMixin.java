package com.blockclover.mixin;

import com.blockclover.encounter.FightPackets;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.attachment.AttachmentSync;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload.EntityTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({AttachmentSync.class})
abstract class FightAttachmentSyncMixin {
   @Redirect(
      method = {"syncUpdate"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )
   )
   private static void blockclover$entityAttachment(ServerGamePacketListenerImpl connection, Packet<?> packet) {
      if (packet instanceof ClientboundCustomPayloadPacket custom
         && custom.payload() instanceof SyncAttachmentsPayload sync
         && sync.target() instanceof EntityTarget) {
         FightPackets.send(connection.player, packet);
      } else {
         connection.send(packet);
      }
   }
}
