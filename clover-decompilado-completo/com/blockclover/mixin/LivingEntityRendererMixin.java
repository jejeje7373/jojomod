package com.blockclover.mixin;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientLotusEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LivingEntityRenderer.class})
public abstract class LivingEntityRendererMixin {
   @Shadow
   protected abstract boolean shouldRenderLayers(LivingEntityRenderState var1);

   @Redirect(
      method = {"submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"
      )
   )
   private boolean blockclover$hideConcealedEquipment(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state) {
      return !ClientLotusEffects.concealed(state) && this.shouldRenderLayers(state);
   }

   @Redirect(
      method = {"submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"
      )
   )
   private void blockclover$characterBody(
      SubmitNodeCollector collector,
      Model model,
      Object state,
      PoseStack poseStack,
      RenderType renderType,
      int light,
      int overlay,
      int tint,
      @Nullable TextureAtlasSprite sprite,
      int outlineColor,
      @Nullable CrumblingOverlay crumbling,
      LivingEntityRenderState entityState,
      PoseStack entityStack,
      SubmitNodeCollector entityCollector,
      CameraRenderState camera
   ) {
      if (!CharacterRenderer.submitBody(collector, model, renderType, state, poseStack, light, overlay, tint, outlineColor, camera)) {
         collector.submitModel(model, state, poseStack, renderType, light, overlay, tint, sprite, outlineColor, crumbling);
      }
   }
}
