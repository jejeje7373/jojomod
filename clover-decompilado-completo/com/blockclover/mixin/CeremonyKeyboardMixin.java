package com.blockclover.mixin;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.magic.unlock.UnlockMoment;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({KeyboardHandler.class})
abstract class CeremonyKeyboardMixin {
   @Inject(
      method = {"keyPress"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$storyInput(long window, int action, KeyEvent key, CallbackInfo ci) {
      if (ClientCeremony.key(action, key)
         || ClientRevchiCutscene.key(action, key)
         || ClientOverlookCutscene.key(action, key)
         || ClientKikka.key(action, key)
         || UnlockMoment.key(action, key)) {
         ci.cancel();
      }
   }
}
