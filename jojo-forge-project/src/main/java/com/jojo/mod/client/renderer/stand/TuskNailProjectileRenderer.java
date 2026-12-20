package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.effect.TuskAct1ShotClientEffects;
import com.jojo.mod.client.effect.TuskLoveTrainPhotonVfx;
import com.jojo.mod.client.effect.TuskNailPhotonBridge;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class TuskNailProjectileRenderer extends ThrownItemRenderer<TuskNailProjectile> {
   private static final ResourceLocation NAIL_SPIN_OVAL_TEX = new ResourceLocation("jojo", "textures/effect/tusk/nail_spin_oval.png");

   public TuskNailProjectileRenderer(Context var1) {
      super(var1, 0.65F, true);
      this.shadowRadius = 0.0F;
   }

   private static Vec3 resolveShooterHandOrigin(TuskNailProjectile entity, float partialTick) {
      net.minecraft.world.entity.Entity owner = entity.getOwner();
      if (!(owner instanceof net.minecraft.client.player.AbstractClientPlayer shooter)) {
         return null;
      }
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (mc != null
         && shooter == mc.player
         && mc.options != null
         && mc.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON
         && mc.gameRenderer != null) {
         Vec3 fpOrigin = TuskAct1ShotClientEffects.resolveLiveFirstPersonHandOrigin(mc, mc.gameRenderer.getMainCamera(), partialTick);
         if (fpOrigin != null) {
            return fpOrigin;
         }
      }
      com.jojo.mod.client.animation.TuskAct1PalmAnchor.Palms palms = com.jojo.mod.client.animation.TuskAct1PalmAnchor.getFresh(shooter);
      if (palms != null) {
         return entity.isFiringRight() ? palms.right() : palms.left();
      }
      return null;
   }

   private static Vec3 computeHandConvergenceOffset(TuskNailProjectile entity, Vec3 handOrigin, Vec3 nailPos, float partialTick) {
      if (entity.getVisualStyle() == 1) {
         return Vec3.ZERO;
      }
      float convergeTicks = 1.5F;
      float ageTicks = (float)entity.tickCount + Mth.clamp(partialTick, 0.0F, 1.0F);
      if (ageTicks >= convergeTicks || handOrigin == null) {
         return Vec3.ZERO;
      }
      Vec3 spawnOrigin = entity.hasVisualOrigin() ? entity.getVisualOrigin() : nailPos;
      Vec3 spawnOffset = handOrigin.subtract(spawnOrigin);
      double distSq = spawnOffset.lengthSqr();
      if (distSq < 1.0E-8 || distSq > 2.25) {
         return Vec3.ZERO;
      }
      float u = Mth.clamp(ageTicks / convergeTicks, 0.0F, 1.0F);
      float rem = 1.0F - u;
      float weight = rem * rem * (3.0F - 2.0F * rem);
      return spawnOffset.scale(weight);
   }

   public void render(TuskNailProjectile var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
      TuskNailPhotonBridge.tryAttachProjectileFx(var1);
      double px = Mth.lerp(var3, var1.xOld, var1.getX());
      double py = Mth.lerp(var3, var1.yOld, var1.getY());
      double pz = Mth.lerp(var3, var1.zOld, var1.getZ());
      Vec3 nailPos = new Vec3(px, py, pz);
      Vec3 handOrigin = resolveShooterHandOrigin(var1, var3);
      Vec3 handOffset = computeHandConvergenceOffset(var1, handOrigin, nailPos, var3);
      Vec3 renderedPos = nailPos.add(handOffset);
      boolean pushedOffset = handOffset.lengthSqr() > 1.0E-8;
      if (pushedOffset) {
         var4.pushPose();
         var4.translate(handOffset.x, handOffset.y, handOffset.z);
      }
      try {
         TuskLoveTrainPhotonVfx.onRenderNailProjectile(var1, var3, var4, var5);
         if (var1.getVisualStyle() != 1) {
            super.render(var1, var2, var3, var4, var5, var6);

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
         renderSpiralHelixTrail(var1, var3, var4, var5, handOrigin, renderedPos);
         }
      } finally {
         if (pushedOffset) {
            var4.popPose();
         }
      }
   }

   private static void renderSpiralHelixTrail(
      TuskNailProjectile projectile, float partialTick, PoseStack poseStack, MultiBufferSource buffer, Vec3 handOrigin, Vec3 renderedPos
   ) {
      Vec3 velocity = projectile.getDeltaMovement();
      if (velocity.lengthSqr() <= 1.0E-4) {
         return;
      }
      Vec3 velDir = velocity.normalize();
      Vec3 backDir = velDir.scale(-1.0);
      Vec3 ref = Math.abs(backDir.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
      Vec3 right = backDir.cross(ref).normalize();
      Vec3 up = right.cross(backDir).normalize();

      double trailLen = 1.85;
      if (handOrigin != null) {
         double distAheadOfHand = renderedPos.subtract(handOrigin).dot(velDir);
         if (distAheadOfHand <= 0.12) {
            return;
         }
         trailLen = Math.min(trailLen, distAheadOfHand);
      }
      int bulbSteps = 10;
      int needleSteps = 8;
      int totalSteps = bulbSteps + needleSteps;
      int slices = 14;
      boolean bluePalette = projectile.getAct() <= 1;
      float rBulb = 0.088F;
      double dFront = -Math.min(0.10, trailLen * 0.15);
      double dNeck = Math.min(0.24, trailLen * 0.42);
      float yOffset = projectile.getVisualStyle() == 1 ? 0.0F : 0.15F;

      poseStack.pushPose();
      try {
         if (yOffset != 0.0F) {
            poseStack.translate(0.0F, yOffset, 0.0F);
         }
         Matrix4f pose = poseStack.last().pose();

         net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
         Vec3 toCamLocal = Vec3.ZERO;
         if (mc != null && mc.gameRenderer != null && mc.gameRenderer.getMainCamera() != null) {
            toCamLocal = mc.gameRenderer.getMainCamera().getPosition().subtract(renderedPos.x, renderedPos.y + (double)yOffset, renderedPos.z);
         } else {
            toCamLocal = new Vec3(0.0, 1.0, 0.0);
         }

         Vec3[] centers = new Vec3[totalSteps + 1];
         float[] tVals = new float[totalSteps + 1];
         float[] profiles = new float[totalSteps + 1];
         for (int s = 0; s <= totalSteps; s++) {
            float t;
            double d;
            if (s <= bulbSteps) {
               float u = (float)s / (float)bulbSteps;
               t = 0.18F * u;
               d = Mth.lerp((double)u, dFront, dNeck);
            } else {
               float w = (float)(s - bulbSteps) / (float)needleSteps;
               t = 0.18F + 0.82F * w;
               d = Mth.lerp((double)w, dNeck, trailLen);
            }
            tVals[s] = t;
            centers[s] = backDir.scale(d);
            profiles[s] = TuskAct1ShotClientEffects.bulbNeedleProfile(t) * rBulb;
         }

         double[] cosA = new double[slices + 1];
         double[] sinA = new double[slices + 1];
         float angStep = Mth.TWO_PI / (float)slices;
         for (int i = 0; i <= slices; i++) {
            double ang = (double)i * (double)angStep;
            cosA[i] = Math.cos(ang);
            sinA[i] = Math.sin(ang);
         }

         VertexConsumer outlineBuf = buffer.getBuffer(TuskAct1ShotClientEffects.SHOT_CEL_OUTLINE_TYPE);
         TuskAct1ShotClientEffects.emitCelBulbNeedlePass(
            pose, outlineBuf, toCamLocal, centers, tVals, profiles, right, up, cosA, sinA, totalSteps, slices, 1.08F, 0.90F, bluePalette, false
         );
         VertexConsumer coreBuf = buffer.getBuffer(TuskAct1ShotClientEffects.SHOT_CEL_CORE_TYPE);
         TuskAct1ShotClientEffects.emitCelBulbNeedlePass(
            pose, coreBuf, toCamLocal, centers, tVals, profiles, right, up, cosA, sinA, totalSteps, slices, 0.90F, 0.96F, bluePalette, true
         );
      } finally {
         poseStack.popPose();
      }
   }
}
