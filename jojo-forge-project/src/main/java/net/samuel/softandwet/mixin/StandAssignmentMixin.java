package net.samuel.softandwet.mixin;

import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.component.impl.living.CommonStandComponentImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {CommonStandComponentImpl.class},
   remap = false
)
public abstract class StandAssignmentMixin {
   @Shadow
   @Final
   private Entity entity;

   @Inject(
      method = {"setTypeAndSkin"},
      at = {@At("TAIL")},
      remap = false
   )
   private void saw$assignSpec(StandType type, int skin, boolean loading, CallbackInfo ci) {
      if (!loading && this.entity instanceof ServerPlayer player) {
         SpinSoftAndWetSwapHandler.onStandAssigned(player, type);
      }
   }
}
