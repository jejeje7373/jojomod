package com.jojo.mod.mixin.client;

import com.jojo.mod.client.effect.SpinChargeClientEffects;
import com.jojo.mod.client.spin.SteelBallSpinVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemRenderer.class})
public abstract class ItemRendererSpinMixin {
   @Inject(
      method = {"render"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V",
         shift = Shift.AFTER
      )},
      require = 1
   )
   private void jojo$spinHeldSteelBall(
      ItemStack var1, ItemDisplayContext var2, boolean var3, PoseStack var4, MultiBufferSource var5, int var6, int var7, BakedModel var8, CallbackInfo var9
   ) {
      SpinChargeClientEffects.beginHeldBallModelTransform(var4);
   }

   @Inject(
      method = {"render"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V",
         ordinal = 1,
         shift = Shift.BEFORE
      )},
      require = 1
   )
   private void jojo$renderHeldSteelBallRings(
      ItemStack var1, ItemDisplayContext var2, boolean var3, PoseStack var4, MultiBufferSource var5, int var6, int var7, BakedModel var8, CallbackInfo var9
   ) {
      SteelBallSpinVisuals.renderHeldOrGuiSteelBall(var1, var2, var3, var4, var5, var6, var7);
      SpinChargeClientEffects.finishHeldBallModelRender(var4, var5);
   }
}
