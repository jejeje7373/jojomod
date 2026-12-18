package com.blockclover.mixin;

import com.blockclover.client.camera.CloverDoorPick;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Minecraft.class})
abstract class DoorUsePickMixin {
   @WrapMethod(
      method = {"startUseItem"}
   )
   private void blockclover$pickDoorForUse(Operation<Void> original) {
      Minecraft mc = (Minecraft)this;
      HitResult pick = mc.hitResult;
      mc.hitResult = CloverDoorPick.forUse(mc, pick);

      try {
         original.call(new Object[0]);
      } finally {
         mc.hitResult = pick;
      }
   }
}
