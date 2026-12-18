package com.blockclover.mixin;

import com.blockclover.client.quest.QuestHud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ChatComponent.class})
abstract class FocusedChatLayoutMixin {
   @ModifyVariable(
      method = {"extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0
   )
   private int blockclover$aboveDialogue(int height) {
      return QuestHud.focusedChatHeight(height);
   }

   @Inject(
      method = {"getLinesPerPage"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void blockclover$taskClearance(CallbackInfoReturnable<Integer> result) {
      result.setReturnValue(QuestHud.visibleChatLines(result.getReturnValueI()));
   }
}
