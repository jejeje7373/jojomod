package net.arna.jcraft.mixin;

import net.arna.jcraft.common.item.Peacemaker;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
public abstract class ServerPlayNetworkHandlerMixin {
   @Shadow
   public ServerPlayer player;

   @Inject(
      method = {"handlePlayerAction"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jcraft$noGunsInOffhand(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
      if (packet.getAction() == Action.SWAP_ITEM_WITH_OFFHAND) {
         if (this.player.getMainHandItem().getItem() instanceof Peacemaker || this.player.getOffhandItem().getItem() instanceof Peacemaker) {
            ci.cancel();
         }
      }
   }
}
