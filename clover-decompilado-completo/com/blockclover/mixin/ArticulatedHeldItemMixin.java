package com.blockclover.mixin;

import com.blockclover.client.character.ComboOneEquipment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PlayerModel.class})
abstract class ArticulatedHeldItemMixin {
   @Inject(
      method = {"translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$heldItem(AvatarRenderState state, HumanoidArm arm, PoseStack stack, CallbackInfo ci) {
      if (ComboOneEquipment.translateToHand(state, arm, stack)) {
         ci.cancel();
      }
   }
}
