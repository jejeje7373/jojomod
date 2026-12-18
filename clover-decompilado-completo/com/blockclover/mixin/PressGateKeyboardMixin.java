package com.blockclover.mixin;

import com.blockclover.client.CloverPressGate;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {KeyboardHandler.class},
   priority = 500
)
abstract class PressGateKeyboardMixin {
   @Inject(
      method = {"keyPress"},
      at = {@At("HEAD")}
   )
   private void blockclover$pressGate(long window, int action, KeyEvent key, CallbackInfo ci) {
      CloverPressGate.key(action, key);
   }
}
