package com.blockclover.mixin;

import com.blockclover.encounter.FightWireAudit;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerCommonPacketListenerImpl.class})
abstract class FightWireAuditMixin implements FightWireAudit.ObservesSends {
   @Inject(
      method = {"send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V"
      )}
   )
   private void blockclover$observe(Packet<?> packet, @Nullable ChannelFutureListener listener, CallbackInfo ci) {
      if (FightWireAudit.active() && this instanceof ServerGamePacketListenerImpl game) {
         FightWireAudit.queued(game.player, packet);
      }
   }
}
