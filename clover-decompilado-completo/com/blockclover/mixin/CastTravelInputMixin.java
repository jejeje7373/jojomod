package com.blockclover.mixin;

import com.blockclover.client.combat.ClientCastMovement;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.quest.site.Drills;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LocalPlayer.class})
abstract class CastTravelInputMixin {
   @Shadow
   protected int sprintTriggerTime;

   @Inject(
      method = {"canStartSprinting"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$castSprint(CallbackInfoReturnable<Boolean> result) {
      if (ClientControlLock.blocksSprint() || Drills.blocksSprint((LocalPlayer)this)) {
         this.sprintTriggerTime = 0;
         result.setReturnValue(false);
      }
   }

   @Inject(
      method = {"isSprintingPossible"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$carryBlocksSprint(boolean allowInShallowWater, CallbackInfoReturnable<Boolean> result) {
      if (Drills.blocksSprint((LocalPlayer)this)) {
         this.sprintTriggerTime = 0;
         result.setReturnValue(false);
      }
   }

   @Redirect(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/player/ClientInput;makeJump()V"
      )
   )
   private void blockclover$queuedJump(ClientInput input) {
      if (ClientControlLock.allowsAutoJump(input)) {
         input.makeJump();
      }
   }

   @Inject(
      method = {"modifyInput"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void blockclover$castSpeed(Vec2 raw, CallbackInfoReturnable<Vec2> result) {
      result.setReturnValue(ClientCastMovement.travelInput((LocalPlayer)this, (Vec2)result.getReturnValue()));
   }
}
