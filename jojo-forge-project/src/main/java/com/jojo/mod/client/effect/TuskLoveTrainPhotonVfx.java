package com.jojo.mod.client.effect;

import com.jojo.mod.client.spin.SteelBallPhotonVfx;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.lowdragmc.lowdraglib.utils.GradientColor;
import com.lowdragmc.photon.client.fx.EntityEffect;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXEffect;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.EntityEffect.AutoRotate;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamConfig;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting.Layer;
import com.lowdragmc.photon.client.gameobject.emitter.data.VelocityOverLifetimeSetting.OrbitalMode;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.CustomShaderMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Color;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig.Space;
import com.lowdragmc.photon.client.gameobject.emitter.trail.TrailConfig;
import com.lowdragmc.photon.client.gameobject.emitter.trail.TrailEmitter;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TuskLoveTrainPhotonVfx {
   private static Boolean photonLoaded = null;
   private static final float[] CURTAIN_Y_SLICES = new float[]{-0.3F, 0.25F, 0.8F, 1.38F, 2.02F, 2.85F, 3.95F, 5.45F};
   private static final List<TuskLoveTrainPhotonVfx.ActiveGoldenShot> GOLDEN_SHOTS = new ArrayList<>();

   private TuskLoveTrainPhotonVfx() {
   }

   private static boolean isPhotonAvailable() {
      if (photonLoaded == null) {
         try {
            Class.forName("com.lowdragmc.photon.client.fx.FXEffect", false, TuskLoveTrainPhotonVfx.class.getClassLoader());
            photonLoaded = Boolean.TRUE;
         } catch (Throwable var1) {
            photonLoaded = Boolean.FALSE;
         }
      }

      return photonLoaded;
   }

   public static void onShotSpawn(Vec3 var0, Vec3 var1, boolean var2, float var3) {
      onShotSpawn(var0, var1, var2, var3, Vec3.ZERO, false, -1, true);
   }

   public static void onShotSpawn(Vec3 var0, Vec3 var1, boolean var2, float var3, Vec3 visualOffset, boolean firstPersonLocal) {
      onShotSpawn(var0, var1, var2, var3, visualOffset, firstPersonLocal, -1, true);
   }

   public static void onShotSpawn(
      Vec3 var0, Vec3 var1, boolean var2, float var3, Vec3 visualOffset, boolean firstPersonLocal, int shooterId, boolean firingRight
   ) {
      if (!var2 && var0 != null && var1 != null) {
         Vec3 safeOffset = visualOffset != null ? visualOffset : Vec3.ZERO;
         Vec3 startPos = var0.add(safeOffset);
         Vec3 straightDelta = var1.subtract(startPos);
         if (straightDelta.lengthSqr() < 1.0E-4) {
            startPos = var0;
            straightDelta = var1.subtract(var0);
         }
         double straightDist = straightDelta.length();
         if (!(straightDist < 1.0E-4)) {
            Vec3 straightDir = straightDelta.scale(1.0 / straightDist);
            Minecraft var8 = Minecraft.getInstance();
            if (var8 != null && var8.level != null) {
               double var9 = Math.max(0.0, Math.min(1.0, (double)var8.getFrameTime()));
               double var11 = (double)var8.level.getGameTime() + var9;
               double var13 = Math.max(0.6, Math.min(straightDist / 9.0, 4.0));
               synchronized (GOLDEN_SHOTS) {
                  while (GOLDEN_SHOTS.size() >= 16) {
                     GOLDEN_SHOTS.remove(0);
                  }

                  GOLDEN_SHOTS.add(new TuskLoveTrainPhotonVfx.ActiveGoldenShot(startPos, Vec3.ZERO, straightDir, straightDist, var13, var11, var3, shooterId, firingRight, firstPersonLocal));
               }
            }
         }
      }
   }

   public static void onRenderGoldenShots(PoseStack var0, double var1) {
      Minecraft mc = Minecraft.getInstance();
      onRenderGoldenShots(var0, var1, mc != null ? mc.getFrameTime() : 0.0F);
   }

   public static void onRenderGoldenShots(PoseStack var0, double var1, float partialTick) {
      if (var0 != null) {
         ArrayList var3;
         synchronized (GOLDEN_SHOTS) {
            if (GOLDEN_SHOTS.isEmpty()) {
               return;
            }

            Iterator var5 = GOLDEN_SHOTS.iterator();

            while (var5.hasNext()) {
               TuskLoveTrainPhotonVfx.ActiveGoldenShot var6 = (TuskLoveTrainPhotonVfx.ActiveGoldenShot)var5.next();
               double var7 = var1 - var6.startTime;
               double var9 = var6.travelTicks + 6.5;
               if (var7 < -1.0 || var7 > var9) {
                  var5.remove();
               }
            }

            if (GOLDEN_SHOTS.isEmpty()) {
               return;
            }

            var3 = new ArrayList<>(GOLDEN_SHOTS);
         }

         Minecraft var59 = Minecraft.getInstance();
         if (var59 != null) {
            BufferSource var60 = var59.renderBuffers().bufferSource();
            VertexConsumer var61 = var60.getBuffer(SteelBallPhotonVfx.getGoldenVortexRenderType());
            Matrix4f var62 = var0.last().pose();

            for (int var8 = 0; var8 < var3.size(); var8++) {
               TuskLoveTrainPhotonVfx.ActiveGoldenShot var63 = (TuskLoveTrainPhotonVfx.ActiveGoldenShot)var3.get(var8);
               double var10 = Math.max(0.0, var1 - var63.startTime);
               double var12 = var63.travelTicks + 6.5;
               float var14 = (float)Math.max(0.0, Math.min(1.0, var10 / var63.travelTicks));
               float var15 = (float)Math.max(0.0, Math.min(1.0, (var10 - var63.travelTicks * 0.45) / (var12 - var63.travelTicks * 0.45)));
               float var16 = 1.0F - var15 * var15;
               if (!(var16 <= 0.02F)) {
                  Vec3 var17 = var63.dir;
                  Vec3 var18 = Math.abs(var17.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
                  Vec3 var19 = var17.cross(var18).normalize();
                  Vec3 var20 = var19.cross(var17).normalize();
                  double maxVisualDist = Math.min(var63.distance, 48.0);
                  double var21 = maxVisualDist * (double)var14;
                  double boltLen = Math.min(var21, 10.0) * (1.0 - (double)var15 * 0.55);
                  double var23 = Math.max(0.0, var21 - boltLen);
                  double var25 = var21 - var23;
                  if (var25 > 0.08) {
                     Vec3 beamStart = var63.origin.add(var17.scale(var23));
                     Vec3 beamEnd = var63.origin.add(var17.scale(var21));
                     float coreHalf = 0.026F * (1.0F - 0.35F * var15);
                     float coreAlpha = var16 * 0.85F;
                     Vec3 coreSideA = var20.scale((double)coreHalf);
                     Vec3 coreSideB = var19.scale((double)coreHalf);
                     emitQuad3D(
                        var61,
                        var62,
                        (float)(beamStart.x - coreSideA.x),
                        (float)(beamStart.y - coreSideA.y),
                        (float)(beamStart.z - coreSideA.z),
                        (float)(beamEnd.x - coreSideA.x),
                        (float)(beamEnd.y - coreSideA.y),
                        (float)(beamEnd.z - coreSideA.z),
                        (float)(beamEnd.x + coreSideA.x),
                        (float)(beamEnd.y + coreSideA.y),
                        (float)(beamEnd.z + coreSideA.z),
                        (float)(beamStart.x + coreSideA.x),
                        (float)(beamStart.y + coreSideA.y),
                        (float)(beamStart.z + coreSideA.z),
                        1.0F,
                        0.94F,
                        0.55F,
                        coreAlpha
                     );
                     emitQuad3D(
                        var61,
                        var62,
                        (float)(beamStart.x - coreSideB.x),
                        (float)(beamStart.y - coreSideB.y),
                        (float)(beamStart.z - coreSideB.z),
                        (float)(beamEnd.x - coreSideB.x),
                        (float)(beamEnd.y - coreSideB.y),
                        (float)(beamEnd.z - coreSideB.z),
                        (float)(beamEnd.x + coreSideB.x),
                        (float)(beamEnd.y + coreSideB.y),
                        (float)(beamEnd.z + coreSideB.z),
                        (float)(beamStart.x + coreSideB.x),
                        (float)(beamStart.y + coreSideB.y),
                        (float)(beamStart.z + coreSideB.z),
                        1.0F,
                        0.94F,
                        0.55F,
                        coreAlpha * 0.9F
                     );

                     int var27 = Math.max(10, Math.min(24, (int)(var25 * 2.4)));
                     float var28 = (float)(var10 * 1.45);
                     float var29 = 0.068F + 0.022F * Math.min(1.0F, var63.scale);

                     for (int var30 = 0; var30 < 2; var30++) {
                        float var31 = (float)((double)var30 * Math.PI);
                        float var32 = 1.0F;
                        float var33 = var30 == 0 ? 0.94F : 0.84F;
                        float var34 = var30 == 0 ? 0.48F : 0.2F;

                        for (int var35 = 0; var35 < var27; var35++) {
                           float var36 = (float)var35 / (float)var27;
                           float var37 = (float)(var35 + 1) / (float)var27;
                           double var38 = var23 + var25 * (double)var36;
                           double var40 = var23 + var25 * (double)var37;
                           float var42 = (float)Math.sin((double)var36 * 3.141592653589793);
                           float var43 = (float)Math.sin((double)var37 * 3.141592653589793);
                           float var44 = 0.010F + var29 * var42;
                           float var45 = 0.010F + var29 * var43;
                           float var46 = (float)(var38 * 1.8) - var28 + var31;
                           float var47 = (float)(var40 * 1.8) - var28 + var31;
                           Vec3 var48 = var63.origin
                              .add(var17.scale(var38))
                              .add(var19.scale(Math.cos((double)var46) * (double)var44))
                              .add(var20.scale(Math.sin((double)var46) * (double)var44));
                           Vec3 var49 = var63.origin
                              .add(var17.scale(var40))
                              .add(var19.scale(Math.cos((double)var47) * (double)var45))
                              .add(var20.scale(Math.sin((double)var47) * (double)var45));
                           float var50 = (0.022F + 0.012F * var42) * (1.0F - 0.35F * var15);
                           float var51 = var16 * (0.35F + 0.55F * var42);
                           Vec3 var52 = var20.scale((double)var50);
                           Vec3 var53 = var19.scale((double)var50);
                           emitQuad3D(
                              var61,
                              var62,
                              (float)(var48.x - var52.x),
                              (float)(var48.y - var52.y),
                              (float)(var48.z - var52.z),
                              (float)(var49.x - var52.x),
                              (float)(var49.y - var52.y),
                              (float)(var49.z - var52.z),
                              (float)(var49.x + var52.x),
                              (float)(var49.y + var52.y),
                              (float)(var49.z + var52.z),
                              (float)(var48.x + var52.x),
                              (float)(var48.y + var52.y),
                              (float)(var48.z + var52.z),
                              var32,
                              var33,
                              var34,
                              var51
                           );
                           emitQuad3D(
                              var61,
                              var62,
                              (float)(var48.x - var53.x),
                              (float)(var48.y - var53.y),
                              (float)(var48.z - var53.z),
                              (float)(var49.x - var53.x),
                              (float)(var49.y - var53.y),
                              (float)(var49.z - var53.z),
                              (float)(var49.x + var53.x),
                              (float)(var49.y + var53.y),
                              (float)(var49.z + var53.z),
                              (float)(var48.x + var53.x),
                              (float)(var48.y + var53.y),
                              (float)(var48.z + var53.z),
                              var32,
                              var33,
                              var34,
                              var51 * 0.85F
                           );
                        }
                     }
                  }

                  if (var21 > 0.15) {
                     Vec3 var64 = var63.origin.add(var17.scale(var21));
                     float var66 = 0.14F + 0.04F * Math.min(1.0F, var63.scale);
                     byte var68 = 12;

                     for (int var69 = 0; var69 < 2; var69++) {
                        float var71 = (var66 + 0.032F * (float)var69) * (1.0F + 0.2F * var15);
                        float var73 = 0.018F * (1.0F - 0.35F * var15);
                        float var75 = (float)(var10 * (0.48 + 0.11 * (double)var69) + (double)var69 * 0.7853982);
                        float var77 = (float)(var10 * (0.36 - 0.08 * (double)var69) + (double)var69 * 1.15);
                        float var79 = (float)Math.cos((double)var75);
                        float var81 = (float)Math.sin((double)var75);
                        float var83 = (float)Math.cos((double)var77);
                        float var85 = (float)Math.sin((double)var77);
                        float var39 = var69 == 0 ? 0.94F : (var69 == 1 ? 0.85F : 0.74F);
                        float var88 = var69 == 0 ? 0.44F : (var69 == 1 ? 0.2F : 0.1F);
                        float var41 = var16 * (0.82F - 0.1F * (float)var69);

                        for (int var91 = 0; var91 < var68; var91++) {
                           float var93 = (float)((double)var91 * 3.141592653589793 * 2.0 / (double)var68);
                           float var95 = (float)((double)(var91 + 1) * 3.141592653589793 * 2.0 / (double)var68);
                           float var96 = (float)Math.cos((double)var93) * var71;
                           float var97 = (float)Math.sin((double)var93) * var71;
                           float var98 = (float)Math.cos((double)var95) * var71;
                           float var99 = (float)Math.sin((double)var95) * var71;
                           float var100 = var96 * var79 - var97 * var81 * var85;
                           float var101 = var97 * var83;
                           float var102 = var96 * var81 + var97 * var79 * var85;
                           float var103 = var98 * var79 - var99 * var81 * var85;
                           float var104 = var99 * var83;
                           float var54 = var98 * var81 + var99 * var79 * var85;
                           Vec3 var55 = var64.add(var19.scale((double)var100))
                              .add(var20.scale((double)var101))
                              .add(var17.scale((double)var102));
                           Vec3 var56 = var64.add(var19.scale((double)var103))
                              .add(var20.scale((double)var104))
                              .add(var17.scale((double)var54));
                           Vec3 var57 = var20.scale((double)var73);
                           emitQuad3D(
                              var61,
                              var62,
                              (float)(var55.x - var57.x),
                              (float)(var55.y - var57.y),
                              (float)(var55.z - var57.z),
                              (float)(var56.x - var57.x),
                              (float)(var56.y - var57.y),
                              (float)(var56.z - var57.z),
                              (float)(var56.x + var57.x),
                              (float)(var56.y + var57.y),
                              (float)(var56.z + var57.z),
                              (float)(var55.x + var57.x),
                              (float)(var55.y + var57.y),
                              (float)(var55.z + var57.z),
                              1.0F,
                              var39,
                              var88,
                              var41
                           );
                        }
                     }
                  }

               }
            }

            var60.endBatch(SteelBallPhotonVfx.getGoldenVortexRenderType());
         }
      }
   }

   public static void onRenderNailProjectile(TuskNailProjectile var0, float var1, PoseStack var2, MultiBufferSource var3) {
      if (var0 != null && var0.tickCount <= 18) {
         boolean var4 = var0.getAct() >= 2 && (var0.getAct() >= 4 || var0.getMode() != 0 || var0.getVisualStyle() == 1);
         if (var4) {
            Minecraft var5 = Minecraft.getInstance();
            boolean var6 = var5 != null && var5.options != null && var5.options.getCameraType() == CameraType.FIRST_PERSON;
            if (!var6 || var0.tickCount >= 8) {
               if (var5 != null && var5.gameRenderer != null && var5.gameRenderer.getMainCamera() != null) {
                  Vec3 camPos = var5.gameRenderer.getMainCamera().getPosition();
                  if (camPos.distanceToSqr(var0.position()) > 2304.0) {
                     return;
                  }
               }

               try {
                  renderGoldenNailGyroRings(var0, var1, var2, var3);
               } catch (Throwable var8) {
               }
            }
         }
      }
   }

   private static void renderGoldenNailGyroRings(TuskNailProjectile var0, float var1, PoseStack var2, MultiBufferSource var3) {
      if (var2 != null && var3 != null) {
         VertexConsumer var4 = var3.getBuffer(SteelBallPhotonVfx.getGoldenVortexRenderType());
         Matrix4f var5 = var2.last().pose();
         float var6 = (float)var0.tickCount + var1;
         Vec3 var7 = var0.getDeltaMovement();
         double var8 = var7 != null ? var7.length() : 0.0;
         Vec3 var10 = var8 > 1.0E-4 ? var7.scale(1.0 / var8) : new Vec3(0.0, 0.0, 1.0);
         Vec3 var11 = Math.abs(var10.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
         Vec3 var12 = var10.cross(var11).normalize();
         Vec3 var13 = var12.cross(var10).normalize();
         float var14 = 0.12F;
         byte var15 = 12;

         for (int var16 = 0; var16 < 2; var16++) {
            float var17 = 0.16F + 0.045F * (float)var16;
            float var18 = 0.022F;
            float var19 = var6 * (0.38F + 0.09F * (float)var16) + (float)var16 * 0.7853982F;
            float var20 = var6 * (0.29F - 0.07F * (float)var16) + (float)var16 * 1.15F;
            float var21 = (float)Math.cos((double)var19);
            float var22 = (float)Math.sin((double)var19);
            float var23 = (float)Math.cos((double)var20);
            float var24 = (float)Math.sin((double)var20);
            float var25 = 1.0F;
            float var26 = var16 == 0 ? 0.92F : (var16 == 1 ? 0.82F : 0.72F);
            float var27 = var16 == 0 ? 0.42F : (var16 == 1 ? 0.18F : 0.1F);
            float var28 = 0.76F - 0.1F * (float)var16;

            for (int var29 = 0; var29 < var15; var29++) {
               float var30 = (float)((double)var29 * 3.141592653589793 * 2.0 / (double)var15);
               float var31 = (float)((double)(var29 + 1) * 3.141592653589793 * 2.0 / (double)var15);
               float var32 = (float)Math.cos((double)var30) * var17;
               float var33 = (float)Math.sin((double)var30) * var17;
               float var34 = (float)Math.cos((double)var31) * var17;
               float var35 = (float)Math.sin((double)var31) * var17;
               float var36 = var32 * var21 - var33 * var22 * var24;
               float var37 = var33 * var23 + var14;
               float var38 = var32 * var22 + var33 * var21 * var24;
               float var39 = var34 * var21 - var35 * var22 * var24;
               float var40 = var35 * var23 + var14;
               float var41 = var34 * var22 + var35 * var21 * var24;
               emitQuad3D(
                  var4,
                  var5,
                  var36,
                  var37 - var18,
                  var38,
                  var39,
                  var40 - var18,
                  var41,
                  var39,
                  var40 + var18,
                  var41,
                  var36,
                  var37 + var18,
                  var38,
                  var25,
                  var26,
                  var27,
                  var28
               );
            }
         }
      }
   }

   private static void emitQuad3D(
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
      float var17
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

   public static void onRenderPreEntryCage(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, float var6, boolean var7) {
      if (var2 != null && var3 != null && var4 != null) {
         if (!var7 && isPhotonAvailable()) {
            try {
               Vec3 var8 = var2.subtract(var3.scale(0.68));
               TuskLoveTrainPhotonVfx.PhotonBridge.updateLoveTrainBarrier(var8, var3, var4, var5, 0.0F, 0.0F, var6);
            } catch (Throwable var9) {
            }
         }
      }
   }

   public static void onRenderCurtainPass(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, boolean var6) {
      if (var2 != null && var3 != null && var4 != null) {
         float var7 = TuskLoveTrainRaysVfx.smoothStep(TuskLoveTrainRaysVfx.clamp(var5 / 14.0F, 0.0F, 1.0F));
         float var8 = 1.0F - TuskLoveTrainRaysVfx.smoothStep(TuskLoveTrainRaysVfx.clamp((var5 - 534.0F) / 34.0F, 0.0F, 1.0F));
         float var9 = var7 * var8;
         if (!(var9 <= 0.01F)) {
            float var10 = TuskLoveTrainRaysVfx.computeOpenProgress(var5);
            float var11 = TuskLoveTrainRaysVfx.computeBowStrength(var5, var10);
            if (!var6 && isPhotonAvailable()) {
               try {
                  Vec3 var12 = var2.add(var3.scale(0.56));
                  TuskLoveTrainPhotonVfx.PhotonBridge.updateLoveTrainBarrier(var12, var3, var4, var5, var10, var11, var9);
               } catch (Throwable var13) {
               }
            }
         }
      }
   }

   private static void renderGoldenBarrierRimAndHandRings(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, float var6, float var7, float var8, boolean var9
   ) {
      Vec3 var10 = var2.add(var3.scale(0.56));
      float var11 = 0.03F + 0.62F * var6;

      for (byte var12 = -1; var12 <= 1; var12 += 2) {
         for (int var13 = 0; var13 < 4; var13++) {
            float var14 = var11 + (float)var13 * 0.12F;
            float var15 = (float)Math.exp((double)(-var13) * 0.42);
            float var16 = (0.24F * var7 + 0.16F * var6) * var15;
            Vec3 var17 = var10.add(var4.scale((double)((float)var12 * var14)));
            float var18 = var9 ? 0.14F - 0.018F * (float)var13 : 0.055F - 0.008F * (float)var13;
            float var19 = var9 ? 0.12F - 0.015F * (float)var13 : 0.042F - 0.006F * (float)var13;
            float var20 = 1.0F;
            float var21 = var9 ? 0.84F + 0.08F * var15 : 0.94F + 0.04F * var15;
            float var22 = var9 ? 0.16F + 0.14F * var15 : 0.48F + 0.28F * var15;
            float var23 = var8 * (var9 ? 0.36F : 0.82F) * var15;
            TuskLoveTrainRaysVfx.drawVerticalRay(
               var0, var1, var17, var3, var4, var18, var19, var20, var21, var22, var23 * 0.75F, var23, var23 * 0.45F, var12, var16, CURTAIN_Y_SLICES
            );
         }
      }

      if (!var9 && var5 >= 16.0F && var5 <= 102.0F) {
         float var24 = TuskLoveTrainRaysVfx.smoothStep(TuskLoveTrainRaysVfx.clamp((var5 - 16.0F) / 10.0F, 0.0F, 1.0F));
         float var25 = 1.0F - TuskLoveTrainRaysVfx.smoothStep(TuskLoveTrainRaysVfx.clamp((var5 - 80.0F) / 22.0F, 0.0F, 1.0F));
         float var26 = var8 * var24 * var25;
         if (var26 > 0.02F) {
            float var27 = var11 + 0.16F * var7;
            Vec3 var28 = var2.add(var3.scale(0.63));

            for (byte var29 = -1; var29 <= 1; var29 += 2) {
               Vec3 var30 = var28.add(var4.scale((double)((float)var29 * var27))).add(0.0, 1.46, 0.0);

               for (int var31 = 0; var31 < 3; var31++) {
                  float var32 = 0.19F + 0.1F * (float)var31 + 0.03F * (float)Math.sin((double)(var5 * 0.45F + (float)var31));
                  float var33 = var5 * (0.28F - 0.06F * (float)var31) * (float)var29 + (float)var31 * 1.047F;
                  TuskLoveTrainRaysVfx.drawVerticalSpinRing(
                     var0,
                     var1,
                     var30,
                     var3,
                     var4,
                     var32,
                     0.038F,
                     24,
                     1.0F,
                     0.88F - 0.06F * (float)var31,
                     0.24F - 0.04F * (float)var31,
                     var26 * (0.82F - 0.16F * (float)var31),
                     var33
                  );
               }
            }
         }
      }
   }

   public static void clearActiveGoldenShots() {
      synchronized (GOLDEN_SHOTS) {
         GOLDEN_SHOTS.clear();
      }
   }

   public static void onClearAll() {
      synchronized (GOLDEN_SHOTS) {
         GOLDEN_SHOTS.clear();
      }

      if (isPhotonAvailable()) {
         try {
            TuskLoveTrainPhotonVfx.PhotonBridge.clearAll();
         } catch (Throwable var2) {
         }
      }
   }

   private static final class ActiveGoldenShot {
      final Vec3 origin;
      final Vec3 visualOffset;
      final Vec3 dir;
      final double distance;
      final double travelTicks;
      final double startTime;
      final float scale;
      final int shooterId;
      final boolean firingRight;
      final boolean firstPersonLocal;

      ActiveGoldenShot(
         Vec3 var1, Vec3 visualOffset, Vec3 var2, double var3, double var5, double var7, float var9,
         int shooterId, boolean firingRight, boolean firstPersonLocal
      ) {
         this.origin = var1;
         this.visualOffset = visualOffset;
         this.dir = var2;
         this.distance = var3;
         this.travelTicks = var5;
         this.startTime = var7;
         this.scale = var9;
         this.shooterId = shooterId;
         this.firingRight = firingRight;
         this.firstPersonLocal = firstPersonLocal;
      }
   }

   public static final class PhotonBridge {
      private static final ResourceLocation PURE_WHITE_BEAM_TEX = new ResourceLocation("jojo", "textures/effect/tusk/love_train_beam.png");
      private static final int BEAM_PAIRS = 10;
      private static final float[] BEAM_BASE_OFFSETS = new float[]{0.06F, 0.2F, 0.36F, 0.54F, 0.74F, 0.96F, 1.2F, 1.46F, 1.74F, 2.04F};
      private static FX shotBurstFx;
      private static FX nailVortexFx;
      private static FX loveTrainCageFx;
      private static final List<TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect> ACTIVE_EFFECTS = new ArrayList<>();
      private static TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect activeBarrierEffect = null;

      private static Gradient createPureGoldGradient(float var0, float var1) {
         Gradient var2 = new Gradient();
         GradientColor var3 = var2.getGradientColor();
         var3.getRP().clear();
         var3.getGP().clear();
         var3.getBP().clear();
         var3.getAP().clear();
         var3.addRGB(0.0F, 1.0F, 0.94F, 0.46F);
         var3.addRGB(0.35F, 1.0F, 0.84F, 0.18F);
         var3.addRGB(0.75F, 0.96F, 0.72F, 0.1F);
         var3.addRGB(1.0F, 0.88F, 0.58F, 0.06F);
         var3.addAlpha(0.0F, var0);
         var3.addAlpha(0.55F, var1);
         var3.addAlpha(1.0F, 0.0F);
         return var2;
      }

      private static synchronized FX getOrCreateShotBurstFx() {
         if (shotBurstFx != null) {
            return shotBurstFx;
         } else {
            FX var0 = new FX();
            var0.setFxLocation(new ResourceLocation("jojo", "tusk_act4_shot_muzzle_burst_v2"));
            List var1 = var0.getMainFX().objects();
            var1.clear();
            Gradient var2 = createPureGoldGradient(0.84F, 0.58F);
            ParticleEmitter var3 = new ParticleEmitter();
            var3.setName("shot_spiral_burst");
            ParticleConfig var4 = var3.config;
            var4.setDuration(5);
            var4.setLooping(false);
            var4.setSimulationSpace(Space.Local);
            var4.setStartLifetime(NumberFunction.constant(6));
            var4.setStartSpeed(NumberFunction.constant(14.0F));
            var4.setStartSize(new NumberFunction3(0.045F, 0.045F, 0.045F));
            var4.setMaxParticles(220);
            var4.emission.setEmissionRate(NumberFunction.constant(12.0F));
            Cone var5 = new Cone();
            var5.setRadius(0.03F);
            var5.setAngle(6.0F);
            var5.setRadiusThickness(0.2F);
            var5.setArc(360.0F);
            var4.shape.setShape(var5);
            var4.velocityOverLifetime.setEnable(true);
            var4.velocityOverLifetime.setOrbitalMode(OrbitalMode.AngularVelocity);
            var4.velocityOverLifetime.setOrbital(new NumberFunction3(0.0F, 36.0F, 0.0F));
            var4.colorOverLifetime.setEnable(true);
            var4.colorOverLifetime.setColor(var2);
            var4.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
            var4.material.setCull(false);
            var4.material.setDepthMask(false);
            var4.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var4.renderer.setLayer(Layer.Translucent);
            var4.renderer.setBloomEffect(false);
            var4.trails.setEnable(true);
            var4.trails.setRatio(1.0F);
            var4.trails.setLifetime(NumberFunction.constant(0.55F));
            var4.trails.setDieWithParticles(false);
            var4.trails.setSizeAffectsWidth(true);
            var4.trails.setInheritParticleColor(true);
            TrailConfig var6 = var4.trails.config;
            var6.setTime(8);
            var6.setMinVertexDistance(0.02F);
            var6.setWidthOverTrail(NumberFunction.constant(0.055F));
            var6.material.setMaterial(new TextureMaterial(PURE_WHITE_BEAM_TEX));
            var6.material.setCull(false);
            var6.material.setDepthMask(false);
            var6.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var6.renderer.setLayer(Layer.Translucent);
            var6.renderer.setBloomEffect(false);
            var1.add(var3);
            shotBurstFx = var0;
            return shotBurstFx;
         }
      }

      private static synchronized FX getOrCreateNailVortexFx() {
         if (nailVortexFx != null) {
            return nailVortexFx;
         } else {
            FX var0 = new FX();
            var0.setFxLocation(new ResourceLocation("jojo", "tusk_act4_golden_nail_vortex_v2"));
            List var1 = var0.getMainFX().objects();
            var1.clear();
            Gradient var2 = createPureGoldGradient(0.8F, 0.56F);
            ParticleEmitter var3 = new ParticleEmitter();
            var3.setName("nail_golden_coils");
            ParticleConfig var4 = var3.config;
            var4.setDuration(160);
            var4.setLooping(true);
            var4.setSimulationSpace(Space.Local);
            var4.setStartLifetime(NumberFunction.constant(12));
            var4.setStartSpeed(NumberFunction.constant(3.4F));
            var4.setStartSize(new NumberFunction3(0.03F, 0.03F, 0.03F));
            var4.setMaxParticles(320);
            var4.emission.setEmissionRate(NumberFunction.constant(6.0F));
            Cone var5 = new Cone();
            var5.setRadius(0.02F);
            var5.setAngle(3.0F);
            var5.setRadiusThickness(0.25F);
            var5.setArc(360.0F);
            var4.shape.setShape(var5);
            var4.velocityOverLifetime.setEnable(true);
            var4.velocityOverLifetime.setOrbitalMode(OrbitalMode.AngularVelocity);
            var4.velocityOverLifetime.setOrbital(new NumberFunction3(0.0F, 34.0F, 0.0F));
            var4.colorOverLifetime.setEnable(true);
            var4.colorOverLifetime.setColor(var2);
            var4.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
            var4.material.setCull(false);
            var4.material.setDepthMask(false);
            var4.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var4.renderer.setLayer(Layer.Translucent);
            var4.renderer.setBloomEffect(false);
            var4.trails.setEnable(true);
            var4.trails.setRatio(1.0F);
            var4.trails.setLifetime(NumberFunction.constant(0.55F));
            var4.trails.setDieWithParticles(false);
            var4.trails.setSizeAffectsWidth(true);
            var4.trails.setInheritParticleColor(true);
            TrailConfig var6 = var4.trails.config;
            var6.setTime(9);
            var6.setMinVertexDistance(0.02F);
            var6.setWidthOverTrail(NumberFunction.constant(0.048F));
            var6.material.setMaterial(new TextureMaterial(PURE_WHITE_BEAM_TEX));
            var6.material.setCull(false);
            var6.material.setDepthMask(false);
            var6.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var6.renderer.setLayer(Layer.Translucent);
            var6.renderer.setBloomEffect(false);
            var1.add(var3);
            TrailEmitter var7 = new TrailEmitter();
            var7.setName("nail_golden_core_trail");
            TrailConfig var8 = var7.config;
            var8.setDuration(160);
            var8.setLooping(true);
            var8.setTime(12);
            var8.setMinVertexDistance(0.025F);
            var8.setWidthOverTrail(NumberFunction.constant(0.05F));
            var8.setColorOverTrail(var2);
            var8.material.setMaterial(new TextureMaterial(PURE_WHITE_BEAM_TEX));
            var8.material.setCull(false);
            var8.material.setDepthMask(false);
            var8.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var8.renderer.setLayer(Layer.Translucent);
            var8.renderer.setBloomEffect(false);
            var1.add(var7);
            nailVortexFx = var0;
            return nailVortexFx;
         }
      }

      private static synchronized FX getOrCreateLoveTrainCageFx() {
         if (loveTrainCageFx != null) {
            return loveTrainCageFx;
         } else {
            FX var0 = new FX();
            var0.setFxLocation(new ResourceLocation("jojo", "love_train_photon_cage_gold_v2"));
            List var1 = var0.getMainFX().objects();
            var1.clear();
            Gradient var2 = createPureGoldGradient(0.84F, 0.58F);

            for (int var3 = 0; var3 < 10; var3++) {
               float var4 = var3 == 0 ? 0.095F : (var3 < 3 ? 0.08F : 0.068F - (float)var3 * 0.002F);
               int var5 = var3 == 0 ? -855640934 : (var3 < 3 ? -1191191483 : (var3 < 6 ? -1661615064 : -2065125864));

               for (byte var6 = -1; var6 <= 1; var6 += 2) {
                  String var7 = var6 < 0 ? "beam_L" : "beam_R";
                  BeamEmitter var8 = new BeamEmitter();
                  var8.setName(var7 + var3);
                  var8.transform().localPosition(new Vector3f(0.0F, -0.35F, 0.0F));
                  BeamConfig var9 = var8.getConfig();
                  var9.setDuration(800);
                  var9.setLooping(true);
                  var9.getEnd().set(0.0F, 6.8F, 0.0F);
                  var9.setWidth(NumberFunction.constant(var4));
                  var9.setEmitRate(NumberFunction.constant(1));
                  var9.setColor(new Color(var5));
                  var9.getMaterial().setMaterial(new TextureMaterial(PURE_WHITE_BEAM_TEX));
                  var9.getMaterial().setCull(false);
                  var9.getMaterial().setDepthMask(false);
                  var9.getMaterial().getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
                  var9.getRenderer().setLayer(Layer.Translucent);
                  var9.getRenderer().setBloomEffect(false);
                  var1.add(var8);
               }
            }

            for (byte var10 = -1; var10 <= 1; var10 += 2) {
               ParticleEmitter var12 = new ParticleEmitter();
               var12.setName(var10 < 0 ? "curtain_motes_L" : "curtain_motes_R");
               var12.transform().localPosition(new Vector3f(0.0F, 0.0F, 0.0F));
               ParticleConfig var14 = var12.config;
               var14.setDuration(800);
               var14.setLooping(true);
               var14.setSimulationSpace(Space.World);
               var14.setStartLifetime(NumberFunction.constant(24));
               var14.setStartSpeed(NumberFunction.constant(1.6F));
               var14.setStartSize(new NumberFunction3(0.036F, 0.036F, 0.036F));
               var14.setMaxParticles(200);
               var14.emission.setEmissionRate(NumberFunction.constant(4.0F));
               Cone var16 = new Cone();
               var16.setRadius(0.55F);
               var16.setAngle(3.0F);
               var16.setRadiusThickness(0.85F);
               var16.setArc(360.0F);
               var14.shape.setShape(var16);
               var14.colorOverLifetime.setEnable(true);
               var14.colorOverLifetime.setColor(var2);
               var14.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
               var14.material.setCull(false);
               var14.material.setDepthMask(false);
               var14.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
               var14.renderer.setLayer(Layer.Translucent);
               var14.renderer.setBloomEffect(false);
               var14.trails.setEnable(true);
               var14.trails.setRatio(0.85F);
               var14.trails.setLifetime(NumberFunction.constant(0.5F));
               var14.trails.setDieWithParticles(false);
               var14.trails.setSizeAffectsWidth(true);
               var14.trails.setInheritParticleColor(true);
               TrailConfig var18 = var14.trails.config;
               var18.setTime(8);
               var18.setMinVertexDistance(0.025F);
               var18.setWidthOverTrail(NumberFunction.constant(0.042F));
               var18.material.setMaterial(new TextureMaterial(PURE_WHITE_BEAM_TEX));
               var18.material.setCull(false);
               var18.material.setDepthMask(false);
               var18.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
               var18.renderer.setLayer(Layer.Translucent);
               var18.renderer.setBloomEffect(false);
               var1.add(var12);
            }

            for (byte var11 = -1; var11 <= 1; var11 += 2) {
               ParticleEmitter var13 = new ParticleEmitter();
               var13.setName(var11 < 0 ? "hand_sparks_L" : "hand_sparks_R");
               var13.transform().localPosition(new Vector3f(0.0F, 1.46F, 0.0F));
               ParticleConfig var15 = var13.config;
               var15.setDuration(800);
               var15.setLooping(true);
               var15.setSimulationSpace(Space.World);
               var15.setStartLifetime(NumberFunction.constant(10));
               var15.setStartSpeed(NumberFunction.constant(1.6F));
               var15.setStartSize(new NumberFunction3(0.038F, 0.038F, 0.038F));
               var15.setMaxParticles(160);
               var15.emission.setEmissionRate(NumberFunction.constant(5.0F));
               Cone var17 = new Cone();
               var17.setRadius(0.12F);
               var17.setAngle(42.0F);
               var17.setRadiusThickness(0.35F);
               var17.setArc(360.0F);
               var15.shape.setShape(var17);
               var15.colorOverLifetime.setEnable(true);
               var15.colorOverLifetime.setColor(var2);
               var15.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
               var15.material.setCull(false);
               var15.material.setDepthMask(false);
               var15.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
               var15.renderer.setLayer(Layer.Translucent);
               var15.renderer.setBloomEffect(false);
               var1.add(var13);
            }

            loveTrainCageFx = var0;
            return loveTrainCageFx;
         }
      }

      private static Quaternionf computeDirQuaternionFromY(Vec3 var0) {
         Vec3 var1 = var0.normalize();
         float var2 = (float)var1.x;
         float var3 = (float)var1.y;
         float var4 = (float)var1.z;
         if (var3 < -0.9999F) {
            return new Quaternionf(1.0F, 0.0F, 0.0F, 0.0F);
         } else {
            float var5 = (float)Math.sqrt((double)((1.0F + var3) * 2.0F));
            float var6 = 1.0F / var5;
            return new Quaternionf(var4 * var6, 0.0F, -var2 * var6, var5 * 0.5F);
         }
      }

      private static Quaternionf computeAxisAngleQuaternion(Vec3 var0, float var1) {
         Vec3 var2 = var0.normalize();
         float var3 = var1 * 0.5F;
         float var4 = (float)Math.sin((double)var3);
         float var5 = (float)Math.cos((double)var3);
         return new Quaternionf((float)var2.x * var4, (float)var2.y * var4, (float)var2.z * var4, var5);
      }

      public static void spawnShotBurst(Vec3 var0, Vec3 var1, boolean var2, float var3) {
         if (!var2) {
            Minecraft var4 = Minecraft.getInstance();
            if (var4 != null && var4.level != null) {
               Vec3 var5 = var1.subtract(var0);
               if (!(var5.lengthSqr() < 1.0E-5)) {
                  Vec3 var6 = var5.normalize();
                  Vec3 var7 = var0.add(var6.scale(0.25));
                  FX var8 = getOrCreateShotBurstFx();
                  Vector3f var9 = new Vector3f((float)var7.x, (float)var7.y, (float)var7.z);
                  TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect var10 = new TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect(
                     var8, var4.level, var9, 16
                  );
                  var10.setRotation(computeDirQuaternionFromY(var5));
                  var10.start();
                  ACTIVE_EFFECTS.add(var10);
               }
            }
         }
      }

      public static void updateNailProjectile(TuskNailProjectile var0, float var1) {
         if (var0.tickCount >= 1) {
            Vec3 var2 = var0.getDeltaMovement();
            if (var2 != null && !(var2.lengthSqr() < 0.001)) {
               Quaternionf var3 = computeDirQuaternionFromY(var2.scale(-1.0));
               FX var4 = getOrCreateNailVortexFx();
               List var5 = (List)EntityEffect.CACHE.get(var0);
               EntityEffect var6 = null;
               if (var5 != null) {
                  for (int var7 = 0; var7 < var5.size(); var7++) {
                     EntityEffect var8 = (EntityEffect)var5.get(var7);
                     if (var8 != null && var8.getFx() == var4) {
                        FXRuntime var9 = var8.getRuntime();
                        if (var9 != null && var9.isAlive()) {
                           var6 = var8;
                           break;
                        }
                     }
                  }
               }

               if (var6 == null) {
                  var6 = new EntityEffect(var4, var0.level(), var0, AutoRotate.NONE);
                  var6.setOffset(new Vector3f(0.0F, 0.12F, 0.0F));
                  var6.setRotation(var3);
                  var6.start();
               } else {
                  var6.setRotation(var3);
                  FXRuntime var11 = var6.getRuntime();
                  if (var11 != null && var11.getRoot() != null) {
                     var11.getRoot().updateRotation(var3);
                  }
               }
            }
         }
      }

      public static void updateLoveTrainBarrier(Vec3 var0, Vec3 var1, Vec3 var2, float var3, float var4, float var5, float var6) {
         Minecraft var7 = Minecraft.getInstance();
         if (var7 != null && var7.level != null) {
            ClientLevel var8 = var7.level;
            FX var9 = getOrCreateLoveTrainCageFx();
            Quaternionf var10 = new Quaternionf(0.0F, 0.0F, 0.0F, 1.0F);
            if (activeBarrierEffect == null
               || activeBarrierEffect.getLevel() != var8
               || activeBarrierEffect.getRuntime() == null
               || !activeBarrierEffect.getRuntime().isAlive()) {
               Vector3f var11 = new Vector3f((float)var0.x, (float)var0.y, (float)var0.z);
               activeBarrierEffect = new TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect(var9, var8, var11, 650);
               activeBarrierEffect.setRotation(var10);
               activeBarrierEffect.start();
               ACTIVE_EFFECTS.removeIf(e -> e == null || e.getRuntime() == null || !e.getRuntime().isAlive());
               ACTIVE_EFFECTS.add(activeBarrierEffect);
            }

            activeBarrierEffect.idleTicks = 0;
            activeBarrierEffect.worldPos.set((float)var0.x, (float)var0.y, (float)var0.z);
            activeBarrierEffect.setRotation(var10);
            FXRuntime var28 = activeBarrierEffect.getRuntime();
            if (var28 != null) {
               IFXObject var12 = var28.getRoot();
               if (var12 != null) {
                  var12.updatePos(activeBarrierEffect.worldPos);
                  var12.updateRotation(var10);
               }

               Vec3 var13 = new Vec3(var2.x, 0.0, var2.z).normalize();
               Vec3 var14 = new Vec3(var1.x, 0.0, var1.z).normalize();
               float var15 = 0.03F + 1.56F * var4;
               Quaternionf var16 = new Quaternionf(0.0F, 0.0F, 0.0F, 1.0F);

               for (int var17 = 0; var17 < 10; var17++) {
                  int var18 = var17 * 2;
                  float var19 = (float)var18 / 19.0F;
                  float var20 = 1.0F - 0.38F * var4 * (float)Math.exp((double)(-var18) * 0.34);
                  float var21 = 0.04F + (float)var18 * 0.155F * var20 + var15;
                  float var22 = (float)(var18 % 3 - 1) * 0.16F + 0.28F * var19 * var19;
                  Vec3 var23 = var13.scale((double)(-var21)).subtract(var14.scale((double)var22));
                  Vec3 var24 = var13.scale((double)var21).subtract(var14.scale((double)var22));
                  if (var28.findObject("beam_L" + var17) instanceof BeamEmitter var26) {
                     var26.transform().localPosition(new Vector3f((float)var23.x, -0.35F, (float)var23.z));
                     var26.transform().localRotation(var16);
                  }

                  if (var28.findObject("beam_R" + var17) instanceof BeamEmitter var27) {
                     var27.transform().localPosition(new Vector3f((float)var24.x, -0.35F, (float)var24.z));
                     var27.transform().localRotation(var16);
                  }
               }

               Vec3 var29 = var13.scale((double)(-(0.75F + var15)));
               Vec3 var30 = var13.scale((double)(0.75F + var15));
               IFXObject var31 = var28.findObject("curtain_motes_L");
               if (var31 != null) {
                  var31.updatePos(new Vector3f((float)var29.x, 0.0F, (float)var29.z));
               }

               IFXObject var32 = var28.findObject("curtain_motes_R");
               if (var32 != null) {
                  var32.updatePos(new Vector3f((float)var30.x, 0.0F, (float)var30.z));
               }

               boolean var33 = var4 > 0.01F && var3 >= 15.0F && var3 <= 106.0F;
               float var34 = 0.08F + var15 + 0.18F * var5;
               Vec3 var35 = var13.scale((double)(-var34)).add(var14.scale(0.06));
               Vec3 var36 = var13.scale((double)var34).add(var14.scale(0.06));
               IFXObject var38 = var28.findObject("hand_sparks_L");
               if (var38 != null) {
                  var38.setVisible(var33);
                  var38.updatePos(new Vector3f((float)var35.x, 1.46F, (float)var35.z));
               }

               IFXObject var39 = var28.findObject("hand_sparks_R");
               if (var39 != null) {
                  var39.setVisible(var33);
                  var39.updatePos(new Vector3f((float)var36.x, 1.46F, (float)var36.z));
               }
            }
         }
      }

      public static void clearAll() {
         if (activeBarrierEffect != null) {
            FXRuntime var0 = activeBarrierEffect.getRuntime();
            if (var0 != null && var0.isAlive()) {
               var0.destroy(false);
            }

            activeBarrierEffect = null;
         }

         for (Iterator var2 = ACTIVE_EFFECTS.iterator(); var2.hasNext(); var2.remove()) {
            TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect var1 = (TuskLoveTrainPhotonVfx.PhotonBridge.DynamicWorldEffect)var2.next();
            if (var1 != null && var1.getRuntime() != null && var1.getRuntime().isAlive()) {
               var1.getRuntime().destroy(false);
            }
         }
      }

      public static final class DynamicWorldEffect extends FXEffect {
         public final Vector3f worldPos = new Vector3f();
         public int idleTicks = 0;
         public int ageTicks = 0;
         public int maxLifeTicks = 200;

         public DynamicWorldEffect(FX var1, Level var2, Vector3f var3, int var4) {
            super(var1, var2);
            this.worldPos.set(var3.x, var3.y, var3.z);
            this.maxLifeTicks = var4;
         }

         public void updateFXObjectTick(IFXObject var1) {
            if (this.runtime != null && var1 == this.runtime.getRoot()) {
               this.idleTicks++;
               this.ageTicks++;
               if (this.idleTicks > 15 || this.ageTicks > this.maxLifeTicks) {
                  this.runtime.destroy(false);
               }
            }
         }

         public void updateFXObjectFrame(IFXObject var1, float var2) {
            if (this.runtime != null && var1 == this.runtime.getRoot()) {
               this.runtime.getRoot().updatePos(this.worldPos);
               this.runtime.getRoot().updateRotation(this.rotation);
            }
         }

         public void start() {
            this.runtime = this.fx.createRuntime();
            IFXObject var1 = this.runtime.getRoot();
            var1.updatePos(this.worldPos);
            var1.updateRotation(this.rotation);
            var1.updateScale(this.scale);
            this.runtime.emmit(this);
         }
      }
   }
}
