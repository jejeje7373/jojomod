package com.blockclover.mixin;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.encounter.FogGateTravel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ClientPacketListener.class})
abstract class FogGateClientPositionMixin {
   @WrapOperation(
      method = {"setValuesFromPositionPacket"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;setPos(Lnet/minecraft/world/phys/Vec3;)V"
      )}
   )
   private static void blockclover$serverPosition(Entity entity, Vec3 pos, Operation<Void> original) {
      if (entity instanceof Player player && player == Minecraft.getInstance().player) {
         ClientFightGroups.receivedPosition(player.position(), pos);
         FogGateTravel.transfer(player, () -> original.call(new Object[]{entity, pos}));
      } else {
         original.call(new Object[]{entity, pos});
      }
   }
}
