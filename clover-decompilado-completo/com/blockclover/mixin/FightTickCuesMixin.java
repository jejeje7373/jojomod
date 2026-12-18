package com.blockclover.mixin;

import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightPackets;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ServerLevel.class})
abstract class FightTickCuesMixin {
   @Inject(
      method = {"sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
      )},
      cancellable = true
   )
   private void blockclover$scopedParticles(
      ServerPlayer viewer, boolean far, double x, double y, double z, Packet<?> packet, CallbackInfoReturnable<Boolean> cir
   ) {
      if (FightCueOrigin.current() != null) {
         cir.setReturnValue(FightPackets.send(viewer, packet));
      }
   }

   @WrapMethod(
      method = {"tickNonPassenger"}
   )
   private void blockclover$entityCues(Entity actor, Operation<Void> original) {
      Entity previous = FightCueOrigin.enter(actor);

      try {
         original.call(new Object[]{actor});
      } finally {
         FightCueOrigin.exit(previous);
      }
   }

   @WrapMethod(
      method = {"tickPassenger"}
   )
   private void blockclover$passengerCues(Entity vehicle, Entity actor, Operation<Void> original) {
      Entity previous = FightCueOrigin.enter(actor);

      try {
         original.call(new Object[]{vehicle, actor});
      } finally {
         FightCueOrigin.exit(previous);
      }
   }
}
