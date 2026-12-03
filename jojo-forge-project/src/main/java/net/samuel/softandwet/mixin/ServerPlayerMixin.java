package net.samuel.softandwet.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.samuel.softandwet.util.PlunderPlayerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerPlayer.class})
public abstract class ServerPlayerMixin {
   @Inject(
      method = {"restoreFrom"},
      at = {@At("TAIL")}
   )
   private void saw$copyPreferences(ServerPlayer previous, boolean alive, CallbackInfo ci) {
      PlunderPlayerData old = (PlunderPlayerData)previous;
      PlunderPlayerData current = (PlunderPlayerData)(Object)this;
      current.saw$setBubbleKind(old.saw$getBubbleKind());
      current.saw$setUseWithoutStand(old.saw$useWithoutStand());
      current.saw$setSelectionSynced(false);
   }
}
