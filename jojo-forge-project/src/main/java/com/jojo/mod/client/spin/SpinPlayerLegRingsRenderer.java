package com.jojo.mod.client.spin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class SpinPlayerLegRingsRenderer {
   private static final float OUTLINE_R = 1.0F;
   private static final float OUTLINE_G = 0.29F;
   private static final float OUTLINE_B = 0.035F;
   private static final float CORE_R = 1.0F;
   private static final float CORE_G = 0.8F;
   private static final float CORE_B = 0.16F;
   private static final float RING_OUTLINE_HALF_WIDTH = 0.0205F;
   private static final float RING_CORE_HALF_WIDTH = 0.0118F;
   private static final int RING_SEGMENTS = 72;
   private static final List<SpinPlayerLegRingsRenderer.RingSlot> LEG_SLOTS = List.of(
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.RIGHT_LEG, 0.6375F, 0.215F, 0.215F, 0.12F, -0.09F, 0.0F, 0.028F, 0.13F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.LEFT_LEG, 0.6375F, 0.215F, 0.215F, -0.1F, 0.11F, 1.57F, 0.028F, -0.132F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.RIGHT_LEG, 0.5125F, 0.208F, 0.208F, -0.15F, 0.1F, 0.84F, 0.03F, -0.118F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.LEFT_LEG, 0.5125F, 0.208F, 0.208F, 0.14F, -0.12F, 2.41F, 0.03F, 0.12F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.RIGHT_LEG, 0.3875F, 0.21F, 0.21F, 0.11F, 0.16F, 1.92F, 0.032F, 0.142F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.LEFT_LEG, 0.3875F, 0.21F, 0.21F, -0.13F, -0.14F, 3.66F, 0.032F, -0.14F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.RIGHT_LEG, 0.25625F, 0.218F, 0.218F, -0.17F, -0.08F, 4.45F, 0.034F, -0.155F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.LEFT_LEG, 0.25625F, 0.218F, 0.218F, 0.16F, 0.09F, 5.18F, 0.034F, 0.152F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.RIGHT_LEG, 0.13125F, 0.228F, 0.228F, 0.09F, -0.15F, 2.95F, 0.036F, 0.165F),
      new SpinPlayerLegRingsRenderer.RingSlot(SpinPlayerLegRingsRenderer.PartTarget.LEFT_LEG, 0.13125F, 0.228F, 0.228F, -0.09F, 0.15F, 0.42F, 0.036F, -0.163F)
   );

   private SpinPlayerLegRingsRenderer() {
   }

   public static void render(PoseStack var0, MultiBufferSource var1, PlayerModel<AbstractClientPlayer> var2, AbstractClientPlayer var3, float var4) {
      if (var3 != null && var2 != null && !var3.isSpectator()) {
         if (!(var3.getVehicle() instanceof Horse)) {
            if (SpinPlayerPresentationData.isSpinUser(var3)) {
               int var5 = Math.max(SpinPlayerPresentationData.getSpinVisualGauge(var3), SpinPlayerPresentationData.getSpinGauge(var3));
               if (var5 > 0) {
                  VertexConsumer var6 = var1.getBuffer(RenderType.lightning());
                  float var7 = Mth.clamp((float)var5 / 249.0F, 0.0F, 1.0F);
                  renderSequentialSlots(var0, var6, var2, var3, LEG_SLOTS, var7, var4, 85724641L);
               }
            }
         }
      }
   }

   private static void renderSequentialSlots(
      PoseStack var0,
      VertexConsumer var1,
      PlayerModel<AbstractClientPlayer> var2,
      AbstractClientPlayer var3,
      List<SpinPlayerLegRingsRenderer.RingSlot> var4,
      float var5,
      float var6,
      long var7
   ) {
      int var9 = var4.size();
      if (var9 != 0 && !(var5 <= 0.0F)) {
         ArrayList var10 = new ArrayList(var4);
         Collections.shuffle(var10, new Random(var3.getUUID().getMostSignificantBits() ^ var7));
         float var11 = var5 * (float)var9;

         for (int var12 = 0; var12 < var9; var12++) {
            float var13 = Mth.clamp(var11 - (float)var12, 0.0F, 1.0F);
            if (!(var13 <= 0.005F)) {
               SpinPlayerLegRingsRenderer.RingSlot var14 = (SpinPlayerLegRingsRenderer.RingSlot)var10.get(var12);
               ModelPart var15 = resolvePart(var2, var14.part());
               if (var15 != null && var15.visible) {
                  float var16 = var13 * var13 * (3.0F - 2.0F * var13);
                  var0.pushPose();
                  var15.translateAndRotate(var0);
                  Matrix4f var17 = var0.last().pose();
                  renderClosedWobblingRing(
                     var17,
                     var1,
                     new Vec3(0.0, (double)var14.yBlocks(), 0.0),
                     var14.radiusX(),
                     var14.radiusZ(),
                     var14.tiltX(),
                     var14.tiltZ(),
                     var14.phase(),
                     var14.wobbleAmp(),
                     var14.speed(),
                     var16,
                     var6
                  );
                  var0.popPose();
               }
            }
         }
      }
   }

   private static ModelPart resolvePart(PlayerModel<AbstractClientPlayer> var0, SpinPlayerLegRingsRenderer.PartTarget var1) {
      return switch (var1) {
         case RIGHT_LEG -> var0.rightLeg;
         case LEFT_LEG -> var0.leftLeg;
      };
   }

   private static void renderClosedWobblingRing(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11
   ) {
      float var12 = Mth.clamp(var10, 0.0F, 1.0F);
      boolean var13 = var12 >= 0.999F;
      float var14 = var11 * (0.105F + Math.abs(var9) * 0.42F) + var7;
      float var15 = var5 + Mth.sin(var14 * 1.11F + var7 * 0.31F) * (0.105F + var8 * 1.45F) + Mth.sin(var14 * 1.87F - var7) * 0.022F;
      float var16 = var6 + Mth.cos(var14 * 0.93F - var7 * 0.27F) * (0.095F + var8 * 1.25F) + Mth.sin(var14 * 1.71F + var7) * 0.019F;
      float var17 = Mth.sin(var14 * 0.69F + var7 * 0.46F) * 0.115F;
      Vec3 var18 = new Vec3((double)var3, 0.0, 0.0).yRot(var17).xRot(var15).zRot(var16);
      Vec3 var19 = new Vec3(0.0, 0.0, (double)var4).yRot(var17).xRot(var15).zRot(var16);
      Vec3 var20 = safeNormalize(var18.cross(var19), new Vec3(0.0, -1.0, 0.0));
      Vec3 var21 = var2.add(
         (double)(Mth.sin(var14 * 1.37F + var7) * var8 * 0.54F),
         (double)(Mth.cos(var14 * 1.19F - var7 * 0.5F) * var8 * 0.34F),
         (double)(Mth.sin(var14 * 1.29F - var7) * var8 * 0.46F)
      );
      int var22 = var13 ? 72 : Math.max(2, Mth.ceil(72.0F * var12));
      int var23 = var13 ? 72 : var22 + 1;
      ArrayList var24 = new ArrayList(var23);
      float var25 = var7 + var11 * var9;

      for (int var26 = 0; var26 < var23; var26++) {
         float var27 = var13 ? (float)var26 / 72.0F : (float)var26 / (float)Math.max(1, var22);
         float var28 = (var13 ? var27 : var27 * var12) * 6.2831855F + var25;
         float var29 = Mth.cos(var28);
         float var30 = Mth.sin(var28);
         float var31 = 1.0F + Mth.sin(var28 * 3.0F + var14 * 1.4F) * 0.045F;
         float var32 = Mth.sin(var28 * 2.0F - var14 * 1.1F) * var8 * 0.45F;
         Vec3 var33 = var21.add(var18.scale((double)(var29 * var31)))
            .add(var19.scale((double)(var30 * var31)))
            .add(var20.scale((double)var32));
         var24.add(var33);
      }

      drawGoldenRingPolyline(var0, var1, var24, var20, var13);
   }

   private static void drawGoldenRingPolyline(Matrix4f var0, VertexConsumer var1, List<Vec3> var2, Vec3 var3, boolean var4) {
      int var5 = var2.size();
      if (var5 >= 2) {
         Vec3[] var6 = new Vec3[var5];

         for (int var7 = 0; var7 < var5; var7++) {
            Vec3 var8 = (Vec3)var2.get(var7);
            Vec3 var9 = var4 ? (Vec3)var2.get((var7 - 1 + var5) % var5) : (var7 == 0 ? var8 : (Vec3)var2.get(var7 - 1));
            Vec3 var10 = var4 ? (Vec3)var2.get((var7 + 1) % var5) : (var7 == var5 - 1 ? var8 : (Vec3)var2.get(var7 + 1));
            var6[var7] = safeNormalize(var10.subtract(var9), new Vec3(1.0, 0.0, 0.0));
         }

         Vec3[] var24 = new Vec3[var5];
         Vec3[] var25 = new Vec3[var5];

         for (int var26 = 0; var26 < var5; var26++) {
            Vec3 var28 = var6[var26];
            Vec3 var11 = safeNormalize(var28.cross(var3), new Vec3(1.0, 0.0, 0.0));
            Vec3 var12 = safeNormalize(var11.cross(var28), var3);
            var24[var26] = var12;
            var25[var26] = var11;
         }

         int var27 = var4 ? var5 : var5 - 1;

         for (int var29 = 0; var29 < 2; var29++) {
            float var30 = var29 == 0 ? 0.0205F : 0.0118F;
            float var31 = var29 == 0 ? 1.0F : 1.0F;
            float var13 = var29 == 0 ? 0.29F : 0.8F;
            float var14 = var29 == 0 ? 0.035F : 0.16F;
            float var15 = var29 == 0 ? 0.58F : 0.92F;

            for (int var16 = 0; var16 < var27; var16++) {
               int var17 = (var16 + 1) % var5;
               Vec3 var18 = (Vec3)var2.get(var16);
               Vec3 var19 = (Vec3)var2.get(var17);
               Vec3 var20 = var24[var16].scale((double)var30);
               Vec3 var21 = var24[var17].scale((double)var30);
               quadDoubleSided(
                  var0, var1, var18.subtract(var20), var18.add(var20), var19.add(var21), var19.subtract(var21), var31, var13, var14, var15
               );
               Vec3 var22 = var25[var16].scale((double)(var30 * 0.65F));
               Vec3 var23 = var25[var17].scale((double)(var30 * 0.65F));
               quadDoubleSided(
                  var0, var1, var18.subtract(var22), var18.add(var22), var19.add(var23), var19.subtract(var23), var31, var13, var14, var15 * 0.72F
               );
            }
         }
      }
   }

   private static Vec3 safeNormalize(Vec3 var0, Vec3 var1) {
      double var2 = var0.lengthSqr();
      return var2 > 1.0E-8 ? var0.scale(1.0 / Math.sqrt(var2)) : var1;
   }

   private static void quadDoubleSided(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, Vec3 var5, float var6, float var7, float var8, float var9
   ) {
      vertex(var0, var1, var2, var6, var7, var8, var9);
      vertex(var0, var1, var3, var6, var7, var8, var9);
      vertex(var0, var1, var4, var6, var7, var8, var9);
      vertex(var0, var1, var5, var6, var7, var8, var9);
      vertex(var0, var1, var5, var6, var7, var8, var9);
      vertex(var0, var1, var4, var6, var7, var8, var9);
      vertex(var0, var1, var3, var6, var7, var8, var9);
      vertex(var0, var1, var2, var6, var7, var8, var9);
   }

   private static void vertex(Matrix4f var0, VertexConsumer var1, Vec3 var2, float var3, float var4, float var5, float var6) {
      var1.vertex(var0, (float)var2.x, (float)var2.y, (float)var2.z).color(var3, var4, var5, var6).endVertex();
   }

   private static enum PartTarget {
      RIGHT_LEG,
      LEFT_LEG;
   }

   private static record RingSlot(
      SpinPlayerLegRingsRenderer.PartTarget part,
      float yBlocks,
      float radiusX,
      float radiusZ,
      float tiltX,
      float tiltZ,
      float phase,
      float wobbleAmp,
      float speed
   ) {
   }
}
