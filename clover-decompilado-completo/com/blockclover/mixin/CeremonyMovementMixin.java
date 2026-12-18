package com.blockclover.mixin;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.magic.unlock.UnlockMoment;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({KeyboardInput.class})
abstract class CeremonyMovementMixin extends ClientInput {
   @Inject(
      method = {"tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$plantParticipant(CallbackInfo ci) {
      if (ClientCeremony.active() || ClientRevchiCutscene.active() || ClientOverlookCutscene.active() || ClientKikka.active() || UnlockMoment.active()) {
         this.keyPresses = Input.EMPTY;
         this.moveVector = Vec2.ZERO;
         ci.cancel();
      }
   }
}
