package com.blockclover.mixin;

import com.blockclover.party.Parties;
import com.blockclover.worldevent.WorldEvents;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
abstract class PartyAllyMixin {
   @Inject(
      method = {"isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$party(Entity other, CallbackInfoReturnable<Boolean> cir) {
      Entity self = (Entity)this;
      if (other != null && other != self && (Parties.together(self, other) || WorldEvents.allied(self, other))) {
         cir.setReturnValue(true);
      }
   }
}
