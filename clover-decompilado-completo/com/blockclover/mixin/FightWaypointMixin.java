package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({WaypointTransmitter.class})
interface FightWaypointMixin {
   @ModifyReturnValue(
      method = {"doesSourceIgnoreReceiver"},
      at = {@At("RETURN")}
   )
   private static boolean blockclover$hideLocator(boolean ignored, LivingEntity source, ServerPlayer viewer) {
      return ignored || !FightGroups.canTrack(viewer, source);
   }
}
