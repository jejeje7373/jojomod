package com.jojo.mod.mixin.client;

import com.jojo.mod.client.effect.TuskHerbalTeaClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemInHandLayer.class})
public abstract class ItemInHandLayerHerbalTeaMixin {
   @Inject(
      method = {"renderArmWithItem"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$hideRightHandItemForHerbalTea(
      LivingEntity entity,
      ItemStack stack,
      ItemDisplayContext displayContext,
      HumanoidArm arm,
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      CallbackInfo callbackInfo
   ) {
      if (arm == HumanoidArm.RIGHT && TuskHerbalTeaClientState.isActive(entity)) {
         callbackInfo.cancel();
      }
   }
}
