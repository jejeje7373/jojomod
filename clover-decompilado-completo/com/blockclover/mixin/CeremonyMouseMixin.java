package com.blockclover.mixin;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({MouseHandler.class})
abstract class CeremonyMouseMixin {
   @Inject(
      method = {"turnPlayer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$keepWalkingHeading(double mouseDelta, CallbackInfo ci) {
      if (ClientCeremony.active() || ClientRevchiCutscene.active() || ClientOverlookCutscene.active() || ClientKikka.active()) {
         ci.cancel();
      }
   }
}
