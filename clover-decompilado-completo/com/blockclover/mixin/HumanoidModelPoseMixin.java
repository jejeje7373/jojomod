package com.blockclover.mixin;

import com.blockclover.client.character.ComboOneEquipment;
import com.blockclover.client.character.PlayerContextPose;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({HumanoidModel.class})
abstract class HumanoidModelPoseMixin {
   @Inject(
      method = {"setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V"},
      at = {@At("TAIL")}
   )
   private void blockclover$clipPose(HumanoidRenderState state, CallbackInfo ci) {
      HumanoidModel<?> model = (HumanoidModel<?>)this;
      if (!PlayerContextPose.isTarget(model)) {
         if (!ComboOneEquipment.apply(model, state)) {
            CloverPlayerAnimations.apply(model, state);
         }
      }
   }
}
