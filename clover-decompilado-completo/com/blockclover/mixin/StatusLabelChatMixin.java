package com.blockclover.mixin;

import com.blockclover.client.stats.ClientLabelNames;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({GuiMessage.class})
abstract class StatusLabelChatMixin {
   @ModifyArg(
      method = {"splitLines"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"
      ),
      index = 0
   )
   private FormattedText blockclover$statusLabel(FormattedText text) {
      return (FormattedText)(text instanceof Component component ? ClientLabelNames.chat(component) : text);
   }
}
