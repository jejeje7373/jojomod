package com.blockclover.mixin;

import com.blockclover.client.combat.ClientDodgePose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AvatarRenderer.class})
abstract class AvatarDodgeRenderOriginMixin {
   @Inject(
      method = {"extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V"},
      at = {@At("TAIL")}
   )
   private void blockclover$dodgeOrigin(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo ci) {
      if (avatar instanceof AbstractClientPlayer player) {
         ClientDodgePose.applyRenderOrigin(player, state);
      }
   }
}
