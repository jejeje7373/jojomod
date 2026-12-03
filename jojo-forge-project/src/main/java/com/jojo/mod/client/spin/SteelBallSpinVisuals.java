package com.jojo.mod.client.spin;

import com.jojo.mod.client.render.UniversalLivingEntityRenderOverride;
import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.jojo.mod.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class SteelBallSpinVisuals {
   private static final int LATITUDE = 16;
   private static final int LONGITUDE = 32;
   private static final float RADIUS = 4.0F;
   private static final ResourceLocation STEEL_TEXTURE = new ResourceLocation("jojo", "textures/item/steel_surface.png");
   private static final ResourceLocation STEEL_SPIN_TEXTURE = new ResourceLocation("jojo", "textures/item/steel_surface_spin.png");
   private static final ResourceLocation[] CHARGE_TEXTURES = new ResourceLocation[]{
      new ResourceLocation("jojo", "textures/effect/charge_1.png"),
      new ResourceLocation("jojo", "textures/effect/charge_2.png"),
      new ResourceLocation("jojo", "textures/effect/charge_3.png"),
      new ResourceLocation("jojo", "textures/effect/charge_4.png")
   };
   private static final ResourceLocation[] TRAIL_TEXTURES = new ResourceLocation[]{
      new ResourceLocation("jojo", "textures/effect/trail_1.png"),
      new ResourceLocation("jojo", "textures/effect/trail_2.png"),
      new ResourceLocation("jojo", "textures/effect/trail_3.png")
   };

   private SteelBallSpinVisuals() {
   }

   public static void renderHeldOrGuiSteelBall(
      ItemStack var0, ItemDisplayContext var1, boolean var2, PoseStack var3, MultiBufferSource var4, int var5, int var6
   ) {
      if (var0 != null && var0.is((Item)ModItems.STEEL_BALL.get())) {
         boolean var7 = var1 == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
            || var1 == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
            || var1 == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
            || var1 == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
         Minecraft var8 = Minecraft.getInstance();
         float var9 = var8 != null ? var8.getFrameTime() : 0.0F;
         float var10 = (var8 != null && var8.player != null ? (float)var8.player.tickCount : 0.0F) + var9;
         boolean var11 = var7 && SpinClientData.isAnySpinCharging();
         float var12 = var11 ? Mth.clamp((float)SpinClientData.getEffectiveChargeTicks() / 40.0F, 0.0F, 1.0F) : 0.0F;
         var3.pushPose();
         var3.translate(0.5F, 0.421875F, 0.5F);
         int var13 = var11 ? 15728880 : var5;
         float var10004 = 0.0F;
         float var10005 = var10 * 72.0F;
         if (var7) {
            var3.mulPose(Axis.ZP.rotationDegrees(15.0F));
         }

         drawBall(var3, var4, var13, var7, var10 * (24.0F + 48.0F * var12), var10 * 72.0F, var11 ? Math.max(var12, 0.08F) : 0.0F);
         if (var11 && var12 >= 0.5F) {
            int var14 = (int)var10 / 2 % CHARGE_TEXTURES.length;
            drawMaxChargeAura(var3, var4, CHARGE_TEXTURES[var14], var12);
         }

         var3.popPose();
      }
   }

   private static void drawSphere(PoseStack var0, VertexConsumer var1, int var2) {
      Pose var3 = var0.last();
      Matrix4f var4 = var3.pose();
      Matrix3f var5 = var3.normal();

      for (int var6 = 0; var6 < 16; var6++) {
         float var7 = (float)var6 / 16.0F;
         float var8 = (float)(var6 + 1) / 16.0F;
         double var9 = ((double)var7 - 0.5) * 3.141592653589793;
         double var11 = ((double)var8 - 0.5) * 3.141592653589793;

         for (int var13 = 0; var13 < 32; var13++) {
            float var14 = (float)var13 / 32.0F;
            float var15 = (float)(var13 + 1) / 32.0F;
            double var16 = (double)var14 * 3.141592653589793 * 2.0;
            double var18 = (double)var15 * 3.141592653589793 * 2.0;
            emitSphereVertex(var1, var4, var5, var9, var16, var14, var7, var2);
            emitSphereVertex(var1, var4, var5, var11, var16, var14, var8, var2);
            emitSphereVertex(var1, var4, var5, var11, var18, var15, var8, var2);
            emitSphereVertex(var1, var4, var5, var9, var18, var15, var7, var2);
         }
      }
   }

   private static void emitSphereVertex(VertexConsumer var0, Matrix4f var1, Matrix3f var2, double var3, double var5, float var7, float var8, int var9) {
      float var10 = (float)Math.cos(var3);
      float var11 = (float)Math.sin(var3);
      float var12 = (float)Math.cos(var5);
      float var13 = (float)Math.sin(var5);
      float var14 = var10 * var12;
      float var16 = var10 * var13;
      float var17 = var14 * 2.5F;
      float var18 = var11 * 2.5F;
      float var19 = var16 * 2.5F;
      var0.vertex(var1, var17, var18, var19)
         .color(255, 255, 255, 255)
         .uv(var7, var8)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(var9)
         .normal(var2, var14, var11, var16)
         .endVertex();
   }

   private static void drawChargeArcs(PoseStack var0, MultiBufferSource var1, float var2, float var3) {
      drawSmoothGoldenRibbons(var0, var1, var2, var3);
   }

   private static void emitColorQuadDoubleSided(
      VertexConsumer var0,
      Matrix4f var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      int var14,
      int var15,
      int var16,
      int var17
   ) {
      var0.vertex(var1, var2, var3, var4).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var5, var6, var7).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var8, var9, var10).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var11, var12, var13).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var11, var12, var13).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var8, var9, var10).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var5, var6, var7).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var2, var3, var4).color(var14, var15, var16, var17).endVertex();
   }

   private static void drawMaxChargeAura(PoseStack var0, MultiBufferSource var1, ResourceLocation var2, float var3) {
   }

   private static void emitRibbonSegment(
      VertexConsumer var0, Matrix4f var1, Matrix3f var2, Vec3 var3, Vec3 var4, Vec3 var5, float var6, float var7, int var8, int var9
   ) {
      Vec3 var10 = var5.scale((double)var6);
      Vec3 var11 = var5.scale((double)var7);
      Vec3 var12 = var3.add(var10);
      Vec3 var13 = var3.add(var10.scale(-1.0));
      Vec3 var14 = var4.add(var11.scale(-1.0));
      Vec3 var15 = var4.add(var11);
      emitTrailVertex(var0, var1, var2, var12, 0.0F, 0.0F, var8);
      emitTrailVertex(var0, var1, var2, var13, 0.0F, 1.0F, var8);
      emitTrailVertex(var0, var1, var2, var14, 1.0F, 1.0F, var9);
      emitTrailVertex(var0, var1, var2, var15, 1.0F, 0.0F, var9);
      emitTrailVertex(var0, var1, var2, var15, 1.0F, 0.0F, var9);
      emitTrailVertex(var0, var1, var2, var14, 1.0F, 1.0F, var9);
      emitTrailVertex(var0, var1, var2, var13, 0.0F, 1.0F, var8);
      emitTrailVertex(var0, var1, var2, var12, 0.0F, 0.0F, var8);
   }

   private static void emitTrailVertex(VertexConsumer var0, Matrix4f var1, Matrix3f var2, Vec3 var3, float var4, float var5, int var6) {
      var0.vertex(var1, (float)var3.x, (float)var3.y, (float)var3.z)
         .color(255, 255, 255, var6)
         .uv(var4, var5)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(var2, 0.0F, 1.0F, 0.0F)
         .endVertex();
   }

   private static void emitTexturedQuad(
      VertexConsumer var0,
      Matrix4f var1,
      Matrix3f var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      int var15
   ) {
      var0.vertex(var1, var3, var4, var5)
         .color(255, 255, 255, var15)
         .uv(0.0F, 1.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(var2, 0.0F, 1.0F, 0.0F)
         .endVertex();
      var0.vertex(var1, var6, var7, var8)
         .color(255, 255, 255, var15)
         .uv(1.0F, 1.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(var2, 0.0F, 1.0F, 0.0F)
         .endVertex();
      var0.vertex(var1, var9, var10, var11)
         .color(255, 255, 255, var15)
         .uv(1.0F, 0.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(var2, 0.0F, 1.0F, 0.0F)
         .endVertex();
      var0.vertex(var1, var12, var13, var14)
         .color(255, 255, 255, var15)
         .uv(0.0F, 0.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(var2, 0.0F, 1.0F, 0.0F)
         .endVertex();
   }

   public static UniversalLivingEntityRenderOverride.Transform resolveSpinEntityTransform(LivingEntity var0, float var1) {
      if (var0 != null && !(var0 instanceof AbstractHorse)) {
         Minecraft var2 = Minecraft.getInstance();
         if (var2 != null && var2.level != null) {
            for (Entity var4 : var2.level.entitiesForRendering()) {
               if (var4 instanceof SteelBallProjectile var5 && var5.isImpactHolding() && var5.resolveAttachedEntity() == var0) {
                  float var6 = ((float)var0.tickCount + var1) * 30.0F;
                  float var7 = Mth.lerp(var1, var0.yRotO, var0.getYRot()) + var6;
                  float var8 = Mth.lerp(var1, var0.xRotO, var0.getXRot());
                  float var9 = Mth.lerp(var1, var0.yBodyRotO, var0.yBodyRot) + var6;
                  float var10 = Mth.lerp(var1, var0.yHeadRotO, var0.yHeadRot) + var6;
                  return new UniversalLivingEntityRenderOverride.Transform(null, Vec3.ZERO, null, var7, var8, var9, var10, false);
               }
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static void drawBall(PoseStack var0, MultiBufferSource var1, int var2, boolean var3, float var4, float var5, float var6) {
      var0.pushPose();
      var0.scale(0.0625F, 0.0625F, 0.0625F);
      var0.pushPose();
      if (var3 && Math.abs(var4) > 0.001F) {
         var0.mulPose(Axis.YP.rotationDegrees(var4));
      }

      ResourceLocation var7 = var3 ? STEEL_SPIN_TEXTURE : STEEL_TEXTURE;
      VertexConsumer var8 = var1.getBuffer(RenderType.entityCutout(var7));
      drawSphere(var0, var8, var2);
      var0.popPose();
      if (var6 > 0.01F) {
         drawChargeArcs(var0, var1, var5, var6);
      }

      var0.popPose();
   }

   private static void drawSmoothGoldenRibbons(PoseStack var0, MultiBufferSource var1, float var2, float var3) {
      VertexConsumer var4 = var1.getBuffer(SteelBallPhotonVfx.getGoldenVortexRenderType());
      boolean goldenCharge = SpinClientData.isGoldenRectangleCharging()
         || SpinClientData.isGoldenRectangleReady()
         || SpinClientData.getSpinGauge() > 0;
      float outerR = goldenCharge ? 1.0F : 0.04F;
      float outerG = goldenCharge ? 0.8F : 0.58F;
      float outerB = goldenCharge ? 0.14F : 1.0F;
      float coreR = goldenCharge ? 1.0F : 0.35F;
      float coreG = goldenCharge ? 0.91F : 0.86F;
      float coreB = goldenCharge ? 0.3F : 1.0F;
      float midR = goldenCharge ? 1.0F : 0.08F;
      float midG = goldenCharge ? 0.82F : 0.68F;
      float midB = goldenCharge ? 0.16F : 1.0F;
      float var5 = Math.max(0.0F, Math.min(1.0F, (var3 - 0.08F) / 0.88F));
      float var6 = 0.28F + 1.55F * var5;
      float var7 = var2 * var6;
      byte var8 = 4;
      byte var9 = 48;

      for (int var10 = 0; var10 < var8; var10++) {
         float var11;
         if (var5 <= 0.005F) {
            var11 = var10 == 0 ? 0.22F : (var10 == 1 ? 0.12F : 0.0F);
         } else {
            float var12 = (float)var10 * 0.14F;
            float var13 = 0.52F + (float)var10 * 0.15F;
            float var14 = (var5 - var12) / Math.max(0.001F, var13 - var12);
            float var15 = var10 == 0 ? 0.22F : (var10 == 1 ? 0.12F : 0.0F);
            var11 = Math.max(var15, Math.max(0.0F, Math.min(1.0F, var14)));
         }

         if (!(var11 <= 0.01F)) {
            var0.pushPose();
            float var48;
            float var49;
            float var50;
            if (var10 == 0) {
               var48 = var7 * 0.54F + 22.0F;
               var49 = var7 * 0.38F + 15.0F;
               var50 = var7 * 0.66F;
            } else if (var10 == 1) {
               var48 = -var7 * 0.46F + 68.0F;
               var49 = var7 * 0.62F - 35.0F;
               var50 = -var7 * 0.52F + 90.0F;
            } else if (var10 == 2) {
               var48 = var7 * 0.64F + 115.0F;
               var49 = -var7 * 0.5F + 55.0F;
               var50 = var7 * 0.44F + 180.0F;
            } else {
               var48 = -var7 * 0.58F + 160.0F;
               var49 = -var7 * 0.4F - 75.0F;
               var50 = -var7 * 0.7F + 270.0F;
            }

            var0.mulPose(Axis.XP.rotationDegrees(var48));
            var0.mulPose(Axis.ZP.rotationDegrees(var49));
            var0.mulPose(Axis.YP.rotationDegrees(var50));
            Matrix4f var51 = var0.last().pose();
            float var16 = 2.68F + (float)var10 * 0.13F;
            float var17 = 0.092F + 0.025F * var5;
            float var18 = 0.044F + 0.014F * var5;
            float var19 = var11 * 6.2831855F;
            float var20 = var2 * 0.045F * (var10 % 2 == 0 ? 1.0F : -1.0F) + (float)var10 * 1.5707963F;
            float var21 = Math.max(0.0F, Math.min(1.0F, (var11 - 0.82F) / 0.18F));
            float var22 = (0.55F + 0.35F * var5) * Math.min(1.0F, var11 * 1.8F);

            for (int var23 = 0; var23 < var9; var23++) {
               float var24 = (float)var23 / (float)var9;
               float var25 = (float)(var23 + 1) / (float)var9;
               float var26 = var20 + var24 * var19;
               float var27 = var20 + var25 * var19;
               float var28 = (float)Math.sin(3.141592653589793 * (double)var24);
               float var29 = (float)Math.sin(3.141592653589793 * (double)var25);
               float var30 = var28 * (1.0F - var21) + var21;
               float var31 = var29 * (1.0F - var21) + var21;
               float var32 = (float)Math.cos((double)var26);
               float var33 = (float)Math.sin((double)var26);
               float var34 = (float)Math.cos((double)var27);
               float var35 = (float)Math.sin((double)var27);
               float var36 = var32 * var16;
               float var37 = var33 * var16;
               float var38 = var34 * var16;
               float var39 = var35 * var16;
               float var40 = var17 * (0.45F + 0.55F * var30);
               float var41 = var17 * (0.45F + 0.55F * var31);
               float var42 = var18 * (0.45F + 0.55F * var30);
               float var43 = var18 * (0.45F + 0.55F * var31);
               float var44 = var22 * 0.58F * var30;
               float var45 = var22 * 0.58F * var31;
               float var46 = Math.min(0.95F, var22 * 0.9F * var30);
               float var47 = Math.min(0.95F, var22 * 0.9F * var31);
               emitVortexRibbonQuad(
                  var4, var51, var36, 0.0F, var37, var38, 0.0F, var39, 0.0F, var40, 0.0F, 0.0F, var41, 0.0F, outerR, outerG, outerB, var44, outerR, outerG, outerB, var45
               );
               emitVortexRibbonQuad(
                  var4, var51, var36, 0.0F, var37, var38, 0.0F, var39, 0.0F, var42, 0.0F, 0.0F, var43, 0.0F, coreR, coreG, coreB, var46, coreR, coreG, coreB, var47
               );
               emitVortexRibbonQuad(
                  var4,
                  var51,
                  var36,
                  0.0F,
                  var37,
                  var38,
                  0.0F,
                  var39,
                  var32 * var40 * 0.75F,
                  0.0F,
                  var33 * var40 * 0.75F,
                  var34 * var41 * 0.75F,
                  0.0F,
                  var35 * var41 * 0.75F,
                  midR,
                  midG,
                  midB,
                  var44 * 0.85F,
                  midR,
                  midG,
                  midB,
                  var45 * 0.85F
               );
            }

            var0.popPose();
         }
      }
   }

   public static void renderProjectile(SteelBallProjectile var0, float var1, PoseStack var2, MultiBufferSource var3, int var4) {
      float var5 = (float)var0.tickCount + var1;
      var2.pushPose();
      var2.translate(0.0, 0.125, 0.0);
      if (var0.isImpactHolding()) {
         float var10000 = 72.0F;
      } else {
         float var8 = var0.isReturningToOwner() ? 45.0F : 50.0F;
      }

      float var7 = var0.isGoldenRectangleShot() ? 1.0F : 0.65F;
      var2.pushPose();
      var2.mulPose(Axis.ZP.rotationDegrees(45.0F));
      drawBall(var2, var3, 15728880, true, var5 * 72.0F, var5 * 72.0F, 0.0F);
      var2.popPose();
      if (!var0.isImpactHolding()) {
         SteelBallPhotonVfx.updateProjectileEffect(var0, var1);
         drawProjectileGoldenSpinAura(var2, var3, var5);
         drawTrail(var2, var3, var0, var1);
      } else {
         SteelBallPhotonVfx.stopProjectileEffect(var0);
         drawProjectileGoldenSpinAura(var2, var3, var5);
      }

      var2.popPose();
   }

   public static void drawTrail(PoseStack var0, MultiBufferSource var1, SteelBallProjectile var2, float var3) {
      Vec3 var4 = var2.getDeltaMovement();
      if (var4 != null && !(var4.lengthSqr() < 0.001)) {
         Vec3 var5 = var4.normalize().scale(-1.0);
         Vec3 var6 = Math.abs(var5.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
         Vec3 var7 = var5.cross(var6).normalize();
         Vec3 var8 = var5.cross(var7).normalize();
         VertexConsumer var9 = var1.getBuffer(SteelBallPhotonVfx.getGoldenVortexRenderType());
         Matrix4f var10 = var0.last().pose();
         float var11 = ((float)var2.tickCount + var3) * 0.55F;
         drawHelixRibbons(var9, var10, var5, var7, var8, var11);
      }
   }

   private static void emitVortexRibbonQuad(
      VertexConsumer var0,
      Matrix4f var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15,
      float var16,
      float var17,
      float var18,
      float var19,
      float var20,
      float var21
   ) {
      var0.vertex(var1, var2 - var8, var3 - var9, var4 - var10).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var2 + var8, var3 + var9, var4 + var10).color(var14, var15, var16, var17).endVertex();
      var0.vertex(var1, var5 + var11, var6 + var12, var7 + var13).color(var18, var19, var20, var21).endVertex();
      var0.vertex(var1, var5 - var11, var6 - var12, var7 - var13).color(var18, var19, var20, var21).endVertex();
   }

   private static void emitVortexSparkDiamond(
      VertexConsumer var0, Matrix4f var1, float var2, float var3, float var4, float var5, float var6, float var7, float var8, float var9
   ) {
      var0.vertex(var1, var2, var3 - var5, var4).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2 + var5, var3, var4).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2, var3 + var5, var4).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2 - var5, var3, var4).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2, var3, var4 - var5).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2 + var5, var3, var4).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2, var3, var4 + var5).color(var6, var7, var8, var9).endVertex();
      var0.vertex(var1, var2 - var5, var3, var4).color(var6, var7, var8, var9).endVertex();
   }

   private static void drawHelixRibbons(VertexConsumer var0, Matrix4f var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      float var6 = (float)var2.x;
      float var7 = (float)var2.y;
      float var8 = (float)var2.z;
      float var9 = (float)var3.x;
      float var10 = (float)var3.y;
      float var11 = (float)var3.z;
      float var12 = (float)var4.x;
      float var13 = (float)var4.y;
      float var14 = (float)var4.z;
      float var15 = Math.min(1.0F, Math.max(0.18F, var5 / 1.1F));
      byte var16 = 5;
      byte var17 = 40;
      float var18 = 0.08F;
      float var19 = 2.65F * var15;
      float var20 = 0.22F * var15;
      float var21 = 0.016F;
      float var22 = 46.0F;

      for (int var23 = 0; var23 < var16; var23++) {
         float var24 = (float)var23 * 1.2566371F;
         float var25 = var23 % 2 == 0 ? 1.0F : 0.9F;

         for (int var26 = 0; var26 < var17; var26++) {
            float var27 = (float)var26 / (float)var17;
            float var28 = (float)(var26 + 1) / (float)var17;
            float var29 = var18 + var27 * var19;
            float var30 = var18 + var28 * var19;
            float var31 = (float)Math.pow((double)(1.0F - var27), 0.85);
            float var32 = (float)Math.pow((double)(1.0F - var28), 0.85);
            float var33 = 1.0F + 0.05F * (float)Math.sin((double)(var27 * 18.0F - var5 * 3.0F + var24));
            float var34 = 1.0F + 0.05F * (float)Math.sin((double)(var28 * 18.0F - var5 * 3.0F + var24));
            float var35 = (var21 + (var20 - var21) * var31) * var33 * var25;
            float var36 = (var21 + (var20 - var21) * var32) * var34 * var25;
            float var37 = var27 * 6.5F - var5 * 2.2F;
            float var38 = var28 * 6.5F - var5 * 2.2F;
            float var39 = 0.025F * var27 * (1.0F - 0.25F * var27);
            float var40 = 0.025F * var28 * (1.0F - 0.25F * var28);
            float var41 = var6 * var29 + var9 * (float)Math.cos((double)var37) * var39 + var12 * (float)Math.sin((double)var37) * var39;
            float var42 = var7 * var29 + var10 * (float)Math.cos((double)var37) * var39 + var13 * (float)Math.sin((double)var37) * var39;
            float var43 = var8 * var29 + var11 * (float)Math.cos((double)var37) * var39 + var14 * (float)Math.sin((double)var37) * var39;
            float var44 = var6 * var30 + var9 * (float)Math.cos((double)var38) * var40 + var12 * (float)Math.sin((double)var38) * var40;
            float var45 = var7 * var30 + var10 * (float)Math.cos((double)var38) * var40 + var13 * (float)Math.sin((double)var38) * var40;
            float var46 = var8 * var30 + var11 * (float)Math.cos((double)var38) * var40 + var14 * (float)Math.sin((double)var38) * var40;
            float var47 = var24 - var5 * 4.2F + var27 * var22;
            float var48 = var24 - var5 * 4.2F + var28 * var22;
            float var49 = (float)Math.cos((double)var47);
            float var50 = (float)Math.sin((double)var47);
            float var51 = (float)Math.cos((double)var48);
            float var52 = (float)Math.sin((double)var48);
            float var53 = var9 * var49 + var12 * var50;
            float var54 = var10 * var49 + var13 * var50;
            float var55 = var11 * var49 + var14 * var50;
            float var56 = var9 * var51 + var12 * var52;
            float var57 = var10 * var51 + var13 * var52;
            float var58 = var11 * var51 + var14 * var52;
            float var59 = var41 + var53 * var35;
            float var60 = var42 + var54 * var35;
            float var61 = var43 + var55 * var35;
            float var62 = var44 + var56 * var36;
            float var63 = var45 + var57 * var36;
            float var64 = var46 + var58 * var36;
            float var65 = 0.009F * (0.35F + 0.65F * var31);
            float var66 = 0.009F * (0.35F + 0.65F * var32);
            float var67 = 0.0042F * (0.35F + 0.65F * var31);
            float var68 = 0.0042F * (0.35F + 0.65F * var32);
            float var69 = (1.0F - var27 * 0.88F) * var15;
            float var70 = (1.0F - var28 * 0.88F) * var15;
            float var71 = 0.98F;
            float var72 = Math.max(0.6F, 0.8F - var27 * 0.18F);
            float var73 = Math.max(0.06F, 0.14F * (1.0F - var27 * 0.6F));
            float var74 = 0.48F * var69;
            float var75 = 0.98F;
            float var76 = Math.max(0.6F, 0.8F - var28 * 0.18F);
            float var77 = Math.max(0.06F, 0.14F * (1.0F - var28 * 0.6F));
            float var78 = 0.48F * var70;
            float var79 = 1.0F;
            float var80 = Math.max(0.72F, 0.9F - var27 * 0.14F);
            float var81 = Math.max(0.12F, 0.26F * (1.0F - var27 * 0.5F));
            float var82 = 0.76F * var69;
            float var83 = 1.0F;
            float var84 = Math.max(0.72F, 0.9F - var28 * 0.14F);
            float var85 = Math.max(0.12F, 0.26F * (1.0F - var28 * 0.5F));
            float var86 = 0.76F * var70;
            emitVortexRibbonQuad(
               var0,
               var1,
               var59,
               var60,
               var61,
               var62,
               var63,
               var64,
               var53 * var65,
               var54 * var65,
               var55 * var65,
               var56 * var66,
               var57 * var66,
               var58 * var66,
               var71,
               var72,
               var73,
               var74,
               var75,
               var76,
               var77,
               var78
            );
            emitVortexRibbonQuad(
               var0,
               var1,
               var59,
               var60,
               var61,
               var62,
               var63,
               var64,
               var6 * var67,
               var7 * var67,
               var8 * var67,
               var6 * var68,
               var7 * var68,
               var8 * var68,
               var79,
               var80,
               var81,
               var82,
               var83,
               var84,
               var85,
               var86
            );
         }
      }

      byte var87 = 12;
      byte var88 = 24;

      for (int var89 = 0; var89 < var87; var89++) {
         float var91 = 0.04F + (float)var89 / (float)var87 * 0.84F;
         float var93 = var18 + var91 * var19;
         float var95 = (float)Math.pow((double)(1.0F - var91), 0.85);
         float var96 = (var21 + (var20 - var21) * var95) * 0.95F;
         float var98 = 0.0065F * (0.4F + 0.6F * var95);
         float var100 = var91 * 6.5F - var5 * 2.2F;
         float var102 = 0.025F * var91 * (1.0F - 0.25F * var91);
         float var104 = var6 * var93 + var9 * (float)Math.cos((double)var100) * var102 + var12 * (float)Math.sin((double)var100) * var102;
         float var106 = var7 * var93 + var10 * (float)Math.cos((double)var100) * var102 + var13 * (float)Math.sin((double)var100) * var102;
         float var108 = var8 * var93 + var11 * (float)Math.cos((double)var100) * var102 + var14 * (float)Math.sin((double)var100) * var102;
         float var110 = -var5 * 4.5F + (float)var89 * 0.65F;
         float var112 = 1.0F;
         float var114 = Math.max(0.68F, 0.86F - var91 * 0.16F);
         float var116 = Math.max(0.1F, 0.2F * (1.0F - var91 * 0.5F));
         float var118 = 0.52F * (1.0F - var91 * 0.82F) * var15;

         for (int var120 = 0; var120 < var88; var120++) {
            float var122 = var110 + (float)var120 * 6.2831855F / (float)var88;
            float var124 = var110 + (float)(var120 + 1) * 6.2831855F / (float)var88;
            float var126 = (float)Math.cos((double)var122);
            float var128 = (float)Math.sin((double)var122);
            float var129 = (float)Math.cos((double)var124);
            float var130 = (float)Math.sin((double)var124);
            float var131 = 0.018F * var95 * var128;
            float var132 = 0.018F * var95 * var130;
            float var133 = var104 + (var9 * var126 + var12 * var128) * var96 + var6 * var131;
            float var134 = var106 + (var10 * var126 + var13 * var128) * var96 + var7 * var131;
            float var135 = var108 + (var11 * var126 + var14 * var128) * var96 + var8 * var131;
            float var136 = var104 + (var9 * var129 + var12 * var130) * var96 + var6 * var132;
            float var137 = var106 + (var10 * var129 + var13 * var130) * var96 + var7 * var132;
            float var138 = var108 + (var11 * var129 + var14 * var130) * var96 + var8 * var132;
            emitVortexRibbonQuad(
               var0,
               var1,
               var133,
               var134,
               var135,
               var136,
               var137,
               var138,
               var6 * var98,
               var7 * var98,
               var8 * var98,
               var6 * var98,
               var7 * var98,
               var8 * var98,
               var112,
               var114,
               var116,
               var118,
               var112,
               var114,
               var116,
               var118
            );
         }
      }

      byte var90 = 28;

      for (int var92 = 0; var92 < var90; var92++) {
         float var94 = ((float)var92 / (float)var90 + var5 * 0.08F) % 1.0F;
         if (var94 < 0.0F) {
            var94++;
         }

         float var97 = var18 + var94 * var19;
         float var99 = (float)Math.pow((double)(1.0F - var94), 0.85);
         float var101 = var21 + (var20 - var21) * var99;
         float var103 = 1.1F + 0.22F * (0.5F + 0.5F * (float)Math.sin((double)((float)var92 * 13.7F + var5 * 2.0F)));
         float var105 = var101 * var103 + 0.015F;
         float var107 = (float)var92 * 2.399963F - var5 * (3.2F + (float)(var92 % 3) * 0.45F) + var94 * 14.0F;
         float var109 = (float)Math.cos((double)var107);
         float var111 = (float)Math.sin((double)var107);
         float var113 = var6 * var97 + (var9 * var109 + var12 * var111) * var105;
         float var115 = var7 * var97 + (var10 * var109 + var13 * var111) * var105;
         float var117 = var8 * var97 + (var11 * var109 + var14 * var111) * var105;
         float var119 = (0.008F + 0.007F * (1.0F - var94)) * (0.75F + 0.25F * (float)Math.sin((double)(var5 * 4.5F + (float)var92)));
         float var121 = 1.0F;
         float var123 = var92 % 2 == 0 ? 0.88F : 0.78F;
         float var125 = var92 % 2 == 0 ? 0.24F : 0.12F;
         float var127 = 0.68F * (1.0F - var94 * 0.8F) * var15;
         emitVortexSparkDiamond(var0, var1, var113, var115, var117, var119, var121, var123, var125, var127);
      }
   }

   public static void drawProjectileGoldenSpinAura(PoseStack var0, MultiBufferSource var1, float var2) {
      VertexConsumer var3 = var1.getBuffer(SteelBallPhotonVfx.getGoldenVortexRenderType());
      float var4 = var2 * 28.0F;
      byte var5 = 40;

      for (int var6 = 0; var6 < 4; var6++) {
         var0.pushPose();
         float var7 = var6 == 0 ? var4 * 0.54F + 22.0F : (var6 == 1 ? -var4 * 0.46F + 68.0F : (var6 == 2 ? var4 * 0.64F + 115.0F : -var4 * 0.58F + 160.0F));
         float var8 = var6 == 0 ? var4 * 0.38F + 15.0F : (var6 == 1 ? var4 * 0.62F - 35.0F : (var6 == 2 ? -var4 * 0.5F + 55.0F : -var4 * 0.4F - 75.0F));
         float var9 = var6 == 0 ? var4 * 0.66F : (var6 == 1 ? -var4 * 0.52F + 90.0F : (var6 == 2 ? var4 * 0.44F + 180.0F : -var4 * 0.7F + 270.0F));
         var0.mulPose(Axis.XP.rotationDegrees(var7));
         var0.mulPose(Axis.ZP.rotationDegrees(var8));
         var0.mulPose(Axis.YP.rotationDegrees(var9));
         Matrix4f var10 = var0.last().pose();
         float var11 = 0.168F + (float)var6 * 0.01F;
         float var12 = 0.0068F;
         float var13 = 0.0032F;

         for (int var14 = 0; var14 < var5; var14++) {
            float var15 = (float)var14 * 6.2831855F / (float)var5;
            float var16 = (float)(var14 + 1) * 6.2831855F / (float)var5;
            float var17 = (float)Math.cos((double)var15);
            float var18 = (float)Math.sin((double)var15);
            float var19 = (float)Math.cos((double)var16);
            float var20 = (float)Math.sin((double)var16);
            float var21 = var11 * var17;
            float var22 = var11 * var18;
            float var23 = var11 * var19;
            float var24 = var11 * var20;
            emitVortexRibbonQuad(
               var3, var10, var21, 0.0F, var22, var23, 0.0F, var24, 0.0F, var12, 0.0F, 0.0F, var12, 0.0F, 1.0F, 0.8F, 0.14F, 0.55F, 1.0F, 0.8F, 0.14F, 0.55F
            );
            emitVortexRibbonQuad(
               var3, var10, var21, 0.0F, var22, var23, 0.0F, var24, 0.0F, var13, 0.0F, 0.0F, var13, 0.0F, 1.0F, 0.91F, 0.3F, 0.85F, 1.0F, 0.91F, 0.3F, 0.85F
            );
            emitVortexRibbonQuad(
               var3,
               var10,
               var21,
               0.0F,
               var22,
               var23,
               0.0F,
               var24,
               var17 * var12 * 0.75F,
               0.0F,
               var18 * var12 * 0.75F,
               var19 * var12 * 0.75F,
               0.0F,
               var20 * var12 * 0.75F,
               1.0F,
               0.82F,
               0.16F,
               0.45F,
               1.0F,
               0.82F,
               0.16F,
               0.45F
            );
         }

         var0.popPose();
      }
   }
}
