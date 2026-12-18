package com.blockclover.mixin;

import com.blockclover.client.stats.SocialNameplates;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({FontManager.class})
abstract class NameplateFontMixin {
   @Inject(
      method = {"updateOptions"},
      at = {@At("HEAD")}
   )
   private void blockclover$invalidatePlateGlyphs(CallbackInfo ci) {
      SocialNameplates.invalidateText();
   }
}
