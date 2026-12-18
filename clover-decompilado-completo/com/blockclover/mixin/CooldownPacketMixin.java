package com.blockclover.mixin;

import com.blockclover.client.ui.battle.ClientMoveLocks;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPacketListener.class})
abstract class CooldownPacketMixin {
   @Inject(
      method = {"handleItemCooldown"},
      at = {@At("TAIL")}
   )
   private void blockclover$moveLocks(ClientboundCooldownPacket packet, CallbackInfo ci) {
      ClientMoveLocks.cooldown(packet.cooldownGroup(), packet.duration());
   }
}
