package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.effect.TuskLoveTrainPhotonVfx;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class TuskNailProjectileRenderer extends ThrownItemRenderer<TuskNailProjectile> {
   private static final ResourceLocation NAIL_SPIN_OVAL_TEX = new ResourceLocation("jojo", "textures/effect/tusk/nail_spin_oval.png");

   public TuskNailProjectileRenderer(Context var1) {
      super(var1, 0.65F, true);
      this.shadowRadius = 0.0F;
   }

   public void render(TuskNailProjectile var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
      TuskLoveTrainPhotonVfx.onRenderNailProjectile(var1, var3, var4, var5);
      if (var1.getVisualStyle() != 1) {
         if (var1.getVisualStyle() != 1) {
            super.render(var1, var2, var3, var4, var5, var6);
         }

         float var7 = (float)var1.tickCount + var3;
         float var8 = var7 * 48.0F;
         float var9 = 1.0F + 0.12F * (float)Math.sin((double)(var7 * 1.4F));
         float var10 = 0.78F + 0.18F * (float)Math.sin((double)(var7 * 1.9F));
         float var11 = 0.24F * var9;
         float var12 = 0.15F * var9;
         var4.pushPose();
         var4.translate(0.0F, 0.15F, 0.0F);
         var4.mulPose(this.entityRenderDispatcher.cameraOrientation());
         var4.translate(0.0F, 0.0F, 0.04F);
         var4.mulPose(Axis.ZP.rotationDegrees(var8));
         Matrix4f var13 = var4.last().pose();
         Matrix3f var14 = var4.last().normal();
         VertexConsumer var15 = var5.getBuffer(RenderType.entityTranslucent(NAIL_SPIN_OVAL_TEX));
         int var16 = 15728880;
         var15.vertex(var13, -var11, -var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(0.0F, 1.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, 1.0F)
            .endVertex();
         var15.vertex(var13, var11, -var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(1.0F, 1.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, 1.0F)
            .endVertex();
         var15.vertex(var13, var11, var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(1.0F, 0.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, 1.0F)
            .endVertex();
         var15.vertex(var13, -var11, var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(0.0F, 0.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, 1.0F)
            .endVertex();
         var15.vertex(var13, -var11, var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(0.0F, 0.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, -1.0F)
            .endVertex();
         var15.vertex(var13, var11, var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(1.0F, 0.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, -1.0F)
            .endVertex();
         var15.vertex(var13, var11, -var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(1.0F, 1.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, -1.0F)
            .endVertex();
         var15.vertex(var13, -var11, -var12, 0.0F)
            .color(1.0F, 1.0F, 1.0F, var10)
            .uv(0.0F, 1.0F)
            .overlayCoords(655360)
            .uv2(var16)
            .normal(var14, 0.0F, 0.0F, -1.0F)
            .endVertex();
         var4.popPose();
      }
   }
}
