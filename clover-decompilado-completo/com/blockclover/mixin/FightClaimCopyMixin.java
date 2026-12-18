package com.blockclover.mixin;

import com.blockclover.encounter.FightVisibility;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentInternals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {AttachmentInternals.class},
   remap = false
)
abstract class FightClaimCopyMixin {
   @Inject(
      method = {"copyEntityAttachments"},
      at = {@At("RETURN")}
   )
   private static void blockclover$copiedClaims(Entity from, Entity to, boolean death, CallbackInfo ci) {
      ((FightVisibility.ClaimField)to).blockclover$invalidateClaim();
   }
}
