package com.jojo.mod.client.effect;

import com.jojo.mod.client.renderer.stand.TuskAct1SphereVfxGeometry;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct1ShotClientEffects {
   private static final double SHOT_SPEED_BLOCKS_PER_TICK = 9.0;
   private static final double SHOT_HOLD_TICKS = 20.0;
   private static final double SHOT_RETRACT_TICKS = 10.0;
   private static final double ORIGIN_SPHERE_LIFETIME_TICKS = 8.0;
   private static final float ORIGIN_SPHERE_START_SCALE = 0.16F;
   private static final float ORIGIN_SPHERE_END_SCALE = 1.42F;
   private static final float ORIGIN_SPHERE_FADE_START = 0.5F;
   private static final RenderType SPHERE_OVERLAY_TYPE = TuskAct1ShotClientEffects.OverlayRenderType.create("jojo_tusk_act1_sphere_overlay", Mode.QUADS);
   private static final RenderType SHOT_OVERLAY_TYPE = TuskAct1ShotClientEffects.OverlayRenderType.create("jojo_tusk_act1_shot_overlay", Mode.TRIANGLES);
   private static final BufferSource SPHERE_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(32768));
   private static final BufferSource SHOT_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(16384));
   private static final List<TuskAct1ShotClientEffects.Shot> SHOTS = new ArrayList<>();
   private static volatile PoseStack HOOK_WORLD_POSE;

   private TuskAct1ShotClientEffects() {
   }

   public static void spawn(Vec3 var0, Vec3 var1, boolean var2, float var3) {
      Vec3 var12 = resolveFirstPersonSpawn(var0);
      if (var12 != null) {
         var0 = var12;
         var3 *= 0.5F;
      }

      Minecraft var4 = Minecraft.getInstance();
      ClientLevel var5 = var4.level;
      if (var5 != null && isFinite(var0) && isFinite(var1)) {
         Vec3 var6 = var1.subtract(var0);
         if (!(var6.lengthSqr() < 1.0E-8)) {
            double var7 = (double)((float)var5.getGameTime() + Mth.clamp(var4.getFrameTime(), 0.0F, 1.0F));
            double var9 = var6.length();
            float var11 = Mth.clamp(var3, 0.1F, 2.0F);
            SHOTS.add(new TuskAct1ShotClientEffects.Shot(var0, var6.normalize(), var9, Math.min(var9 / 9.0, 4.0), var7, var2, var11));
            TuskLoveTrainPhotonVfx.onShotSpawn(var0, var1, var2, var3);
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent var0) {
      if (var0.getStage() == Stage.AFTER_PARTICLES) {
         Minecraft var1 = Minecraft.getInstance();
         ClientLevel var2 = var1.level;
         if (var2 != null && var1.player != null) {
            float var3 = var0.getPartialTick();
            double var4 = (double)((float)var2.getGameTime() + var3);
            Vec3 var6 = var1.gameRenderer.getMainCamera().getPosition();
            PoseStack var7 = var0.getPoseStack();
            var7.pushPose();
            var7.translate(-var6.x, -var6.y, -var6.z);

            try {
               hookRenderShotsFirst(var7, var4);
               hookRenderSpheresSecond(var7.last().pose(), var6, var4);
            } finally {
               SPHERE_BUFFERS.endBatch(SPHERE_OVERLAY_TYPE);
               SHOT_BUFFERS.endBatch(SHOT_OVERLAY_TYPE);
               var7.popPose();
            }
         } else {
            SHOTS.clear();
         }
      }
   }

   private static void renderShotOriginSpheres(PoseStack var0, double var1) {
      VertexConsumer var3 = SPHERE_BUFFERS.getBuffer(SPHERE_OVERLAY_TYPE);

      for (TuskAct1ShotClientEffects.Shot var5 : SHOTS) {
         double var6 = var1 - var5.startTime;
         if (!(var6 < 0.0) && !(var6 >= 8.0)) {
            float var8 = (float)Mth.clamp(var6 / 8.0, 0.0, 1.0);
            float var9 = 1.0F - (1.0F - var8) * (1.0F - var8);
            float var10 = Mth.lerp(var9, 0.04F, 1.42F) * var5.originSphereScale;
            float var11 = 1.0F - smoothStep(0.5F, 1.0F, var8);
            float var12 = var11 * var11;
            PoseStack var13 = new PoseStack();
            var13.last().pose().set(var0.last().pose());
            translateSphereForward(var13, var5, var10);
            var13.mulPose(Axis.YP.rotation((float)(var1 * 0.13)));
            var13.mulPose(Axis.ZP.rotation((float)(var1 * -0.075)));
            var13.scale(var10, var10, var10);
            TuskAct1SphereVfxGeometry.renderChargeSphere(var13, var3, var12);
         }
      }
   }

   private static void renderShots(Matrix4f var0, Vec3 var1, double var2) {
      VertexConsumer var4 = SHOT_BUFFERS.getBuffer(SHOT_OVERLAY_TYPE);
      Iterator var5 = SHOTS.iterator();

      while (var5.hasNext()) {
         TuskAct1ShotClientEffects.Shot var6 = (TuskAct1ShotClientEffects.Shot)var5.next();
         double var7 = var2 - var6.startTime;
         if (!(var7 < -0.5)) {
            double var9 = var6.travelTicks + 3.0 + 5.0;
            if (var7 >= var9) {
               var5.remove();
            } else {
               double var11 = Math.max(0.0, var7);
               double var13 = Math.min(var6.distance, var11 * 9.0);
               Vec3 var15 = getClippedOrigin(var6, var7).add(var6.direction.scale(var13));
               double var16 = var6.travelTicks + 3.0;
               float var18 = var11 <= var16 ? 0.0F : (float)Mth.clamp((var11 - var16) / 5.0, 0.0, 1.0);
               Vec3 var19 = getClippedOrigin(var6, var7).lerp(var15, (double)var18);
               float var20 = 1.0F - var18 * 0.74F;
               float var21 = 1.0F - var18;
               float var22 = 1.0F - var18 * var18;
               renderMangaShot(var0, var4, var19, var15, var6.direction, var1, var20, var21, var22, var6.bluePalette);
            }
         }
      }
   }

   private static void renderMangaShot(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 tail,
      Vec3 head,
      Vec3 direction,
      Vec3 cameraPosition,
      float thickness,
      float rearThickness,
      float alpha,
      boolean bluePalette
   ) {
      Vec3 midpoint = tail.add(head).scale(0.5);
      Vec3 toCamera = cameraPosition.subtract(midpoint);
      Vec3 side = toCamera.cross(direction);
      if (side.lengthSqr() < 1.0E-8) {
         Vec3 reference = Math.abs(direction.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
         side = reference.cross(direction);
      }

      side = side.normalize();
      renderMangaShotWithSide(pose, consumer, tail, head, direction, side, thickness, rearThickness, alpha, bluePalette);
   }

   private static void renderMangaShotWithSide(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 tail,
      Vec3 head,
      Vec3 direction,
      Vec3 side,
      float thickness,
      float rearThickness,
      float alpha,
      boolean bluePalette
   ) {
      Vec3 depthSide = direction.cross(side);
      if (!(depthSide.lengthSqr() < 1.0E-8)) {
         depthSide = depthSide.normalize();
         float safeThickness = Mth.clamp(thickness, 0.05F, 1.0F);
         float safeRearThickness = Mth.clamp(rearThickness, 0.0F, 1.0F);
         TuskAct1ShotClientEffects.Color outlineColor = bluePalette
            ? new TuskAct1ShotClientEffects.Color(0.015F, 0.075F, 0.72F, alpha * 0.99F)
            : new TuskAct1ShotClientEffects.Color(1.0F, 0.115F, 0.005F, alpha * 0.98F);
         TuskAct1ShotClientEffects.Color bodyColor = bluePalette
            ? new TuskAct1ShotClientEffects.Color(0.025F, 0.59F, 1.0F, alpha)
            : new TuskAct1ShotClientEffects.Color(1.0F, 0.77F, 0.025F, alpha);
         TuskAct1ShotClientEffects.Color highlightColor = bluePalette
            ? new TuskAct1ShotClientEffects.Color(0.68F, 0.97F, 1.0F, alpha * 0.98F)
            : new TuskAct1ShotClientEffects.Color(1.0F, 0.975F, 0.64F, alpha * 0.96F);
         boltLayer(pose, consumer, tail, head, direction, side, 0.06F * safeThickness, 0.03F * safeThickness * safeRearThickness, outlineColor);
         boltLayer(pose, consumer, tail, head, direction, depthSide, 0.06F * safeThickness, 0.03F * safeThickness * safeRearThickness, outlineColor);
         endDisc(pose, consumer, head, direction, side, 0.056F * safeThickness, 14, outlineColor);
         boltLayer(
            pose,
            consumer,
            tail.add(direction.scale(0.012)),
            head.add(direction.scale(0.002)),
            direction,
            side,
            0.044F * safeThickness,
            0.022F * safeThickness * safeRearThickness,
            bodyColor
         );
         boltLayer(
            pose,
            consumer,
            tail.add(direction.scale(0.012)),
            head.add(direction.scale(0.002)),
            direction,
            depthSide,
            0.044F * safeThickness,
            0.022F * safeThickness * safeRearThickness,
            bodyColor
         );
         endDisc(pose, consumer, head.add(direction.scale(0.003)), direction, side, 0.041F * safeThickness, 14, bodyColor);
         boltLayer(
            pose,
            consumer,
            tail.add(direction.scale(0.04)),
            head.add(direction.scale(0.006)),
            direction,
            side,
            0.014F * safeThickness,
            0.006F * safeThickness * safeRearThickness,
            highlightColor
         );
         boltLayer(
            pose,
            consumer,
            tail.add(direction.scale(0.04)),
            head.add(direction.scale(0.006)),
            direction,
            depthSide,
            0.014F * safeThickness,
            0.006F * safeThickness * safeRearThickness,
            highlightColor
         );
         endDisc(pose, consumer, head.add(direction.scale(0.007)), direction, side, 0.013F * safeThickness, 12, highlightColor);
      }
   }

   private static void boltLayer(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 tail,
      Vec3 head,
      Vec3 direction,
      Vec3 side,
      float headRadius,
      float tailRadius,
      TuskAct1ShotClientEffects.Color color
   ) {
      double length = head.distanceTo(tail);
      if (!(length < 1.0E-4)) {
         double capLength = Math.min((double)headRadius, length * 0.48);
         Vec3 capCenter = head.subtract(direction.scale(capLength));
         Vec3 tailOffset = side.scale(Math.min((double)tailRadius, length * 0.35));
         Vec3 headOffset = side.scale(Math.min((double)headRadius, length * 0.45));
         triangle(pose, consumer, tail.subtract(tailOffset), tail.add(tailOffset), capCenter.add(headOffset), color);
         triangle(pose, consumer, tail.subtract(tailOffset), capCenter.add(headOffset), capCenter.subtract(headOffset), color);
         int segments = 10;

         for (int segment = 0; segment < segments; segment++) {
            double angle0 = -1.5707963267948966 + 3.141592653589793 * (double)segment / (double)segments;
            double angle1 = -1.5707963267948966 + 3.141592653589793 * (double)(segment + 1) / (double)segments;
            Vec3 point0 = capCenter.add(direction.scale(Math.cos(angle0) * capLength)).add(side.scale(Math.sin(angle0) * (double)headRadius));
            Vec3 point1 = capCenter.add(direction.scale(Math.cos(angle1) * capLength)).add(side.scale(Math.sin(angle1) * (double)headRadius));
            triangle(pose, consumer, capCenter, point0, point1, color);
         }
      }
   }

   private static void endDisc(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 direction, Vec3 side, float radius, int segments, TuskAct1ShotClientEffects.Color color
   ) {
      Vec3 up = direction.cross(side);
      if (!(up.lengthSqr() < 1.0E-8)) {
         up = up.normalize();

         for (int segment = 0; segment < segments; segment++) {
            double angle0 = (double)(6.2831855F * (float)segment / (float)segments);
            double angle1 = (double)(6.2831855F * (float)(segment + 1) / (float)segments);
            Vec3 point0 = center.add(side.scale(Math.cos(angle0) * (double)radius)).add(up.scale(Math.sin(angle0) * (double)radius));
            Vec3 point1 = center.add(side.scale(Math.cos(angle1) * (double)radius)).add(up.scale(Math.sin(angle1) * (double)radius));
            triangle(pose, consumer, center, point0, point1, color);
         }
      }
   }

   private static void triangle(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, TuskAct1ShotClientEffects.Color color) {
      vertex(pose, consumer, a, color);
      vertex(pose, consumer, b, color);
      vertex(pose, consumer, c, color);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, TuskAct1ShotClientEffects.Color color) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(color.red, color.green, color.blue, color.alpha)
         .endVertex();
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static float smoothStep(float edge0, float edge1, float value) {
      float range = Math.max(1.0E-5F, edge1 - edge0);
      float t = Mth.clamp((value - edge0) / range, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void hookRenderShotsFirst(PoseStack var0, double var1) {
      HOOK_WORLD_POSE = var0;
      renderShots(var0.last().pose(), Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), var1);
      SHOT_BUFFERS.endBatch(SHOT_OVERLAY_TYPE);
      TuskLoveTrainPhotonVfx.onRenderGoldenShots(var0, var1);
   }

   private static void hookRenderSpheresSecond(Matrix4f var0, Vec3 var1, double var2) {
      if (HOOK_WORLD_POSE != null) {
         renderShotOriginSpheres(HOOK_WORLD_POSE, var2);
         SPHERE_BUFFERS.endBatch(SPHERE_OVERLAY_TYPE);
         HOOK_WORLD_POSE = null;
      }
   }

   private static Vec3 getClippedOrigin(TuskAct1ShotClientEffects.Shot var0, double var1) {
      return !(var1 >= 8.0) && var0.distance > 0.15 ? var0.origin.add(var0.direction.scale(0.15)) : var0.origin;
   }

   private static Vec3 computeRightFromForward(Vec3 var0, float var1) {
      Vec3 var2 = var0.cross(new Vec3(0.0, 1.0, 0.0));
      if (!(var2.lengthSqr() >= 1.0E-6)) {
         float var3 = var1 * 0.017453292F;
         return new Vec3((double)(-Mth.cos(var3)), 0.0, (double)(-Mth.sin(var3)));
      } else {
         return var2.normalize();
      }
   }

   private static Vec3 resolveFirstPersonSpawn(Vec3 var0) {
      if (var0 != null) {
         Minecraft var1 = Minecraft.getInstance();
         if (var1 != null) {
            LocalPlayer var2 = var1.player;
            if (var2 != null
               && var1.options != null
               && var1.options.getCameraType() == CameraType.FIRST_PERSON
               && var1.gameRenderer != null
               && !(var0.distanceToSqr(var2.getEyePosition()) >= 4.5)) {
               Camera var3 = var1.gameRenderer.getMainCamera();
               if (var3 != null) {
                  Vec3 var4 = var3.getPosition();
                  Vector3f var5 = var3.getLookVector();
                  Vec3 var6 = new Vec3((double)var5.x(), (double)var5.y(), (double)var5.z()).normalize();
                  Vec3 var7 = computeRightFromForward(var6, var2.getYRot());
                  Vec3 var8 = var7.cross(var6).normalize();
                  double var9 = var2.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
                  return var4.add(var6.scale(0.27)).add(var7.scale(0.35 * var9)).add(var8.scale(-0.23));
               }
            }
         }
      }

      return null;
   }

   private static void translateSphereForward(PoseStack var0, TuskAct1ShotClientEffects.Shot var1, float var2) {
      double var3 = (double)var2 * 0.22;
      var0.translate(
         var1.origin.x + var1.direction.x * var3,
         var1.origin.y + var1.direction.y * var3,
         var1.origin.z + var1.direction.z * var3
      );
   }

   private static record Color(float red, float green, float blue, float alpha) {
   }

   private static final class OverlayRenderType extends RenderType {
      private OverlayRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("OverlayRenderType is a static factory");
      }

      private static RenderType create(String name, Mode mode) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setDepthTestState(NO_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, mode, 16384, false, false, state);
      }
   }

   private static record Shot(Vec3 origin, Vec3 direction, double distance, double travelTicks, double startTime, boolean bluePalette, float originSphereScale) {
   }
}
