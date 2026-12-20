package com.jojo.mod.client.effect;

import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.util.GoldenRatioGeometry;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class SpinGoldenRatioClientEffects {
   private static final double PHI = GoldenRatioGeometry.PHI;
   private static final int GOLDEN_RECURSION_DEPTH = 8;
   private static final double MAX_RENDER_DISTANCE_SQR = 2304.0;
   private static final float OUTLINE_RED = 1.0F;
   private static final float OUTLINE_GREEN = 0.29F;
   private static final float OUTLINE_BLUE = 0.035F;
   private static final float CORE_RED = 1.0F;
   private static final float CORE_GREEN = 0.8F;
   private static final float CORE_BLUE = 0.16F;
   private static final float SPRING_OUTLINE_RED = 0.08F;
   private static final float SPRING_OUTLINE_GREEN = 0.29F;
   private static final float SPRING_OUTLINE_BLUE = 1.0F;
   private static final float SPRING_CORE_RED = 0.46F;
   private static final float SPRING_CORE_GREEN = 0.88F;
   private static final float SPRING_CORE_BLUE = 1.0F;

   private SpinGoldenRatioClientEffects() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         TuskAct4VHitClientState.CinematicView vHitView = TuskAct4VHitClientState.getLocalCinematicView(event.getPartialTick());
         if (vHitView != null && vHitView.age() < (float)TuskAct4VHitClientState.BARRAGE_START_TICK) {
            return;
         }

         Minecraft minecraft = Minecraft.getInstance();
         Player player = minecraft.player;
         if (minecraft.level != null && player != null && SpinClientData.isSpinUser()) {
            float partialTick = event.getPartialTick();
            int gauge = TuskTimeStopHitClientSupport.adjustSpinForAct4Sequence(Mth.clamp(SpinClientData.getHorseSpin(), 0, 1000), player);
            boolean mounted = player.getVehicle() instanceof Horse;
            if (gauge >= 250) {
               Camera camera = minecraft.gameRenderer.getMainCamera();
               Vec3 cameraPosition = camera.getPosition();
               float age = (float)player.tickCount + partialTick;
               PoseStack poseStack = event.getPoseStack();
               poseStack.pushPose();
               poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
               Matrix4f pose = poseStack.last().pose();
               BufferSource buffers = minecraft.renderBuffers().bufferSource();
               RenderType renderType = RenderType.lightning();
               VertexConsumer consumer = buffers.getBuffer(renderType);
               Entity excludedVehicle = mounted ? player.getVehicle() : null;
               renderUnmounted(minecraft, pose, consumer, cameraPosition, player, excludedVehicle, gauge, partialTick, age);
               buffers.endBatch(renderType);
               poseStack.popPose();
            }
         }
      }
   }

   private static void renderUnmounted(
      Minecraft minecraft, Matrix4f pose, VertexConsumer consumer, Vec3 camera, Player player, Entity excludedEntity, int gauge, float partialTick, float age
   ) {
      float frameProgress = stageProgress(gauge, 250, 500);
      float spiralProgress = stageProgress(gauge, 500, 900);
      if (!(frameProgress <= 0.001F) || !(spiralProgress <= 0.001F)) {
         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (isGoldenRectangleTarget(player, excludedEntity, entity)) {
               renderEntityGoldenRectangle(pose, consumer, camera, entity, partialTick, frameProgress, spiralProgress, 1.0F, age);
            }
         }
      }
   }

   private static boolean isGoldenRectangleTarget(Player player, Entity excludedEntity, Entity entity) {
      if (entity instanceof LivingEntity living && entity != player && entity.isAlive() && !entity.isSpectator() && !(player.distanceToSqr(entity) > 2304.0)) {
         return !(living instanceof AbstractStandEntity)
            && !(living instanceof ArmorStand)
            && !(living instanceof SnowGolem)
            && (!(living instanceof IronGolem ironGolem) || !ironGolem.isPlayerCreated())
            && (!(living instanceof OwnableEntity ownable) || ownable.getOwnerUUID() == null);
      }

      return false;
   }

   private static void renderEntityGoldenRectangle(
      Matrix4f pose, VertexConsumer consumer, Vec3 camera, Entity entity, float partialTick, float frameProgress, float spiralProgress, float reveal, float age
   ) {
      SpinGoldenRatioClientEffects.EntityBasis basis = entityBasis(entity, partialTick);
      double entityWidth = Math.max(0.24, (double)entity.getBbWidth());
      double entityHeight = Math.max(0.24, (double)entity.getBbHeight());
      boolean vertical = entityHeight >= entityWidth * 1.35;
      float rectangleWidth;
      float rectangleHeight;
      if (vertical) {
         rectangleWidth = (float)Math.max(entityWidth * 1.26, entityHeight * 1.06 / PHI);
         rectangleHeight = (float)((double)rectangleWidth * PHI);
      } else {
         rectangleHeight = (float)Math.max(entityHeight * 1.06, entityWidth * 1.26 / PHI);
         rectangleWidth = (float)((double)rectangleHeight * PHI);
      }

      Vec3 center = basis.origin.add(basis.up.scale(entityHeight * 0.52)).add(basis.forward.scale(entityWidth * 0.68 + 0.075));
      Vec3 displayRight = basis.right;
      Vec3 displayUp = basis.up;
      renderGoldenFrame(pose, consumer, camera, center, displayRight, displayUp, rectangleWidth, rectangleHeight, frameProgress, true, 0.76F * reveal);
      if (spiralProgress > 0.001F) {
         renderGoldenQuarterArcSpiral(pose, consumer, camera, center, displayRight, displayUp, rectangleWidth, rectangleHeight, spiralProgress, 0.76F * reveal);
      }
   }

   private static SpinGoldenRatioClientEffects.PlayerVfxPose playerVfxPose(
      Player player, SpinGoldenRatioClientEffects.EntityBasis fallbackBasis, double width, double height
   ) {
      if (player instanceof AbstractClientPlayer clientPlayer) {
         SpinPlayerVfxAnchor.Anchor captured = SpinPlayerVfxAnchor.getFresh(clientPlayer);
         if (captured != null) {
            return new SpinGoldenRatioClientEffects.PlayerVfxPose(
               captured.chest(),
               captured.shoulder(),
               captured.elbow(),
               captured.palm(),
               captured.bodyForward(),
               captured.bodyRight(),
               captured.bodyUp(),
               captured.palmOut(),
               captured.palmAcross(),
               captured.palmDepth(),
               captured.handWidth(),
               captured.handDepth(),
               captured.handScale()
            );
         }
      }

      double sideSign = player.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
      Vec3 chest = fallbackBasis.origin.add(fallbackBasis.up.scale(height * 0.66));
      Vec3 shoulder = fallbackBasis.origin.add(fallbackBasis.up.scale(height * 0.76)).add(fallbackBasis.right.scale(width * 0.58 * sideSign));
      Vec3 elbow = fallbackBasis.origin
         .add(fallbackBasis.up.scale(height * 0.54))
         .add(fallbackBasis.right.scale(width * 0.64 * sideSign))
         .add(fallbackBasis.forward.scale(width * 0.04));
      Vec3 palm = fallbackBasis.origin
         .add(fallbackBasis.up.scale(height * 0.34))
         .add(fallbackBasis.right.scale(width * 0.67 * sideSign))
         .add(fallbackBasis.forward.scale(width * 0.07));
      Vec3 palmOut = safeNormalize(palm.subtract(elbow), fallbackBasis.up.scale(-1.0));
      Vec3 palmAcross = safeNormalize(fallbackBasis.right.scale(sideSign), fallbackBasis.right);
      Vec3 palmDepth = safeNormalize(palmOut.cross(palmAcross), fallbackBasis.forward);
      palmAcross = safeNormalize(palmDepth.cross(palmOut), palmAcross);
      return new SpinGoldenRatioClientEffects.PlayerVfxPose(
         chest, shoulder, elbow, palm, fallbackBasis.forward, fallbackBasis.right, fallbackBasis.up, palmOut, palmAcross, palmDepth, 0.25, 0.25, 0.25
      );
   }

   private static float springTurns(SpinGoldenRatioClientEffects.PlayerVfxPose playerPose) {
      double pathLength = playerPose.shoulder.distanceTo(playerPose.elbow) + playerPose.elbow.distanceTo(playerPose.palm);
      double spacing = Math.max(0.085, playerPose.handScale * 0.52);
      return Mth.clamp((float)(pathLength / spacing), 3.8F, 5.9F);
   }

   private static void renderPlayerSpring(
      Matrix4f pose, VertexConsumer consumer, Vec3 camera, SpinGoldenRatioClientEffects.PlayerVfxPose playerPose, boolean unstable, float progress, float age
   ) {
      float visible = Mth.clamp(progress, 0.0F, 1.0F);
      if (!(visible <= 0.001F)) {
         double sideDot = playerPose.shoulder.subtract(playerPose.chest).dot(playerPose.bodyRight);
         float sideSign = sideDot >= 0.0 ? 1.0F : -1.0F;
         float chestRadiusRight = 0.335F;
         float chestRadiusForward = 0.205F;
         float armRadiusAcross = Mth.clamp((float)(playerPose.handWidth * 0.74 + 0.012), 0.15F, 0.205F);
         float armRadiusDepth = Mth.clamp((float)(playerPose.handDepth * 0.74 + 0.012), 0.155F, 0.205F);
         float jitter = unstable ? Math.max(armRadiusAcross, armRadiusDepth) * 0.16F : 0.003F;
         float turns = springTurns(playerPose);
         float chestProgress = smoothStep(visible / 0.22F);
         float armProgress = smoothStep((visible - 0.16F) / 0.84F);
         Vec3 chestCenter = playerPose.chest;
         float ringStartAngle = sideSign > 0.0F ? 0.0F : 3.1415927F;
         renderChestRing(
            pose,
            consumer,
            camera,
            chestCenter,
            playerPose.bodyRight,
            playerPose.bodyForward,
            chestRadiusRight,
            chestRadiusForward,
            unstable ? jitter * 0.18F : 0.0F,
            age,
            ringStartAngle,
            chestProgress
         );
         if (!(armProgress <= 0.001F)) {
            Vec3 springStart = chestCenter.add(playerPose.bodyRight.scale((double)(sideSign * chestRadiusRight)));
            int segments = 58;
            int visibleSegments = Math.max(1, Mth.ceil((float)segments * armProgress));
            Vec3 previous = springStart;

            for (int segment = 0; segment <= visibleSegments; segment++) {
               float t = Math.min(armProgress, (float)segment / (float)segments);
               Vec3 centerLine = cubicBezier(springStart, playerPose.shoulder, playerPose.elbow, playerPose.palm, (double)t);
               Vec3 tangent = safeNormalize(
                  cubicBezierDerivative(springStart, playerPose.shoulder, playerPose.elbow, playerPose.palm, (double)t), playerPose.palm.subtract(springStart)
               );
               Vec3 acrossHint = safeNormalize(
                  playerPose.bodyRight.scale((double)sideSign).lerp(playerPose.palmAcross, (double)t), playerPose.palmAcross
               );
               Vec3 normalSeed = acrossHint.subtract(tangent.scale(acrossHint.dot(tangent)));
               Vec3 normal = safeNormalize(normalSeed, playerPose.palmAcross);
               Vec3 binormal = safeNormalize(tangent.cross(normal), playerPose.palmDepth);
               float angle = t * turns * 6.2831855F + age * 0.085F;
               double unstableA = (double)(Mth.sin(age * 0.77F + (float)segment * 1.91F) * jitter);
               double unstableB = (double)(Mth.sin(age * 1.03F + (float)segment * 1.37F) * jitter * 0.62F);
               Vec3 point = centerLine.add(normal.scale((double)(Mth.cos(angle) * armRadiusAcross) + unstableA))
                  .add(binormal.scale((double)(Mth.sin(angle) * armRadiusDepth) + unstableB));
               if (previous != null) {
                  drawSpringSegment(pose, consumer, camera, previous, point, 1.0F);
               }

               previous = point;
               if (t >= armProgress) {
                  break;
               }
            }
         }
      }
   }

   private static void renderChestRing(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 camera,
      Vec3 center,
      Vec3 right,
      Vec3 forward,
      float radiusRight,
      float radiusForward,
      float jitter,
      float age,
      float startAngle,
      float progress
   ) {
      float visible = Mth.clamp(progress, 0.0F, 1.0F);
      if (!(visible <= 0.001F)) {
         Vec3 axisRight = safeNormalize(right, new Vec3(1.0, 0.0, 0.0));
         Vec3 axisForward = safeNormalize(forward, new Vec3(0.0, 0.0, 1.0));
         int segments = 36;
         int visibleSegments = Math.max(1, Mth.ceil((float)segments * visible));
         Vec3 previous = null;

         for (int segment = 0; segment <= visibleSegments; segment++) {
            float local = Math.min(visible, (float)segment / (float)segments);
            float angle = startAngle + local * 6.2831855F;
            double nudge = (double)(jitter * Mth.sin(age * 0.65F + (float)segment * 0.87F));
            Vec3 point = center.add(axisRight.scale((double)(Mth.cos(angle) * radiusRight)))
               .add(axisForward.scale((double)(Mth.sin(angle) * radiusForward) + nudge));
            if (previous != null) {
               drawSpringSegment(pose, consumer, camera, previous, point, 1.0F);
            }

            previous = point;
            if (local >= visible) {
               break;
            }
         }
      }
   }

   private static Vec3 cubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double u = 1.0 - t;
      return p0.scale(u * u * u).add(p1.scale(3.0 * u * u * t)).add(p2.scale(3.0 * u * t * t)).add(p3.scale(t * t * t));
   }

   private static Vec3 cubicBezierDerivative(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double u = 1.0 - t;
      return p1.subtract(p0).scale(3.0 * u * u).add(p2.subtract(p1).scale(6.0 * u * t)).add(p3.subtract(p2).scale(3.0 * t * t));
   }

   private static void renderGoldenConstruction(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 camera,
      Vec3 center,
      Vec3 horizontal,
      Vec3 vertical,
      float width,
      float height,
      float spiralProgress,
      float alpha
   ) {
      renderGoldenFrame(pose, consumer, camera, center, horizontal, vertical, width, height, 1.0F, true, alpha);
      renderGoldenQuarterArcSpiral(pose, consumer, camera, center, horizontal, vertical, width, height, spiralProgress, alpha);
   }

   private static void renderGoldenFrame(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 camera,
      Vec3 center,
      Vec3 horizontal,
      Vec3 vertical,
      float width,
      float height,
      float progress,
      boolean divisions,
      float alpha
   ) {
      Vec3 right = safeNormalize(horizontal, new Vec3(1.0, 0.0, 0.0));
      Vec3 up = safeNormalize(vertical, new Vec3(0.0, 1.0, 0.0));
      Vec3 planeNormal = safeNormalize(right.cross(up), new Vec3(0.0, 0.0, 1.0));
      Vec3 topLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)height * 0.5);
      Vec3 topRight = planePoint(center, right, up, (double)width * 0.5, (double)height * 0.5);
      Vec3 bottomRight = planePoint(center, right, up, (double)width * 0.5, (double)(-height) * 0.5);
      Vec3 bottomLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)(-height) * 0.5);
      Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
      Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};
      GoldenRatioGeometry.Construction construction = GoldenRatioGeometry.build((double)width, (double)height, 8);
      int divisionCount = divisions ? construction.divisions().size() : 0;
      int segmentCount = 4 + divisionCount;
      float scaledProgress = Mth.clamp(progress, 0.0F, 1.0F) * (float)segmentCount;

      for (int edge = 0; edge < 4; edge++) {
         float edgeProgress = Mth.clamp(scaledProgress - (float)edge, 0.0F, 1.0F);
         if (!(edgeProgress <= 0.0F)) {
            drawGoldenSegment(pose, consumer, starts[edge], starts[edge].lerp(ends[edge], (double)edgeProgress), planeNormal, alpha);
         }
      }

      if (divisions && !(scaledProgress <= 4.0F)) {
         float divisionProgress = scaledProgress - 4.0F;

         for (int index = 0; index < divisionCount; index++) {
            float lineProgress = Mth.clamp(divisionProgress - (float)index, 0.0F, 1.0F);
            if (!(lineProgress <= 0.0F)) {
               GoldenRatioGeometry.Line line = construction.divisions().get(index);
               Vec3 start = planePoint(center, right, up, line.x0(), line.y0());
               Vec3 end = planePoint(center, right, up, line.x1(), line.y1());
               drawGoldenSegment(pose, consumer, start, start.lerp(end, (double)lineProgress), planeNormal, alpha * 0.78F);
            }
         }
      }
   }

   private static void renderGoldenQuarterArcSpiral(
      Matrix4f pose, VertexConsumer consumer, Vec3 camera, Vec3 center, Vec3 horizontal, Vec3 vertical, float width, float height, float progress, float alpha
   ) {
      float visible = Mth.clamp(progress, 0.0F, 1.0F);
      if (!(visible <= 0.001F)) {
         Vec3 right = safeNormalize(horizontal, new Vec3(1.0, 0.0, 0.0));
         Vec3 up = safeNormalize(vertical, new Vec3(0.0, 1.0, 0.0));
         Vec3 planeNormal = safeNormalize(right.cross(up), new Vec3(0.0, 0.0, 1.0));
         GoldenRatioGeometry.Construction construction = GoldenRatioGeometry.build((double)width, (double)height, 12);
         int arcCount = construction.arcs().size();
         if (arcCount != 0) {
            float scaledProgress = visible * (float)arcCount;

            for (int arcIndex = 0; arcIndex < arcCount; arcIndex++) {
               float arcProgress = Mth.clamp(scaledProgress - (float)arcIndex, 0.0F, 1.0F);
               if (!(arcProgress <= 0.0F)) {
                  GoldenRatioGeometry.Arc arc = construction.arcs().get(arcIndex);
                  int totalSegments = Math.max(64, Mth.ceil((float)(arc.radius() * 128.0)));
                  int visibleSegments = Math.max(1, Mth.ceil((float)totalSegments * arcProgress));
                  Vec3 previous = null;

                  for (int segment = 0; segment <= visibleSegments; segment++) {
                     double localProgress = (double)segment / (double)totalSegments;
                     if (localProgress > (double)arcProgress) {
                        localProgress = (double)arcProgress;
                     }

                     double angle = Mth.lerp(localProgress, arc.startRadians(), arc.endRadians());
                     Vec3 point = planePoint(center, right, up, arc.centerX() + Math.cos(angle) * arc.radius(), arc.centerY() + Math.sin(angle) * arc.radius());
                     if (previous != null) {
                        drawGoldenSegment(pose, consumer, previous, point, planeNormal, alpha);
                     }

                     previous = point;
                     if (localProgress >= (double)arcProgress) {
                        break;
                     }
                  }
               }
            }
         }
      }
   }

   private static Vec3 planePoint(Vec3 center, Vec3 horizontal, Vec3 vertical, double x, double y) {
      return center.add(horizontal.scale(x)).add(vertical.scale(y));
   }

   private static void drawSpringSegment(Matrix4f pose, VertexConsumer consumer, Vec3 camera, Vec3 start, Vec3 end, float alpha) {
      drawRibbon(pose, consumer, camera, start, end, 0.0115F, 0.08F, 0.29F, 1.0F, 0.72F * alpha);
      drawRibbon(pose, consumer, camera, start, end, 0.0046F, 0.46F, 0.88F, 1.0F, 0.98F * alpha);
   }

   private static void drawGoldenSegment(Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float alpha) {
      drawPlanarRibbon(pose, consumer, start, end, planeNormal, 0.0145F, 1.0F, 0.29F, 0.035F, 0.98F * alpha);
      drawPlanarRibbon(pose, consumer, start, end, planeNormal, 0.0058F, 1.0F, 0.8F, 0.16F, 0.98F * alpha);
   }

   private static void drawPlanarRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-8)) {
         tangent = tangent.normalize();
         Vec3 normal = safeNormalize(planeNormal, new Vec3(0.0, 0.0, 1.0));
         Vec3 side = safeNormalize(normal.cross(tangent), new Vec3(1.0, 0.0, 0.0)).scale((double)halfWidth);
         Vec3 a = start.add(side);
         Vec3 b = end.add(side);
         Vec3 c = end.subtract(side);
         Vec3 d = start.subtract(side);
         quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
         quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
      }
   }

   private static void drawGlowingSegment(Matrix4f pose, VertexConsumer consumer, Vec3 camera, Vec3 start, Vec3 end, float alpha) {
      drawRibbon(pose, consumer, camera, start, end, 0.0145F, 1.0F, 0.29F, 0.035F, 0.98F * alpha);
      drawRibbon(pose, consumer, camera, start, end, 0.0058F, 1.0F, 0.8F, 0.16F, 0.98F * alpha);
   }

   private static void drawRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 camera, Vec3 start, Vec3 end, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-8)) {
         tangent = tangent.normalize();
         Vec3 midpoint = start.add(end).scale(0.5);
         Vec3 view = camera.subtract(midpoint);
         Vec3 side = tangent.cross(view);
         if (side.lengthSqr() < 1.0E-8) {
            side = tangent.cross(new Vec3(0.0, 1.0, 0.0));
         }

         if (side.lengthSqr() < 1.0E-8) {
            side = tangent.cross(new Vec3(1.0, 0.0, 0.0));
         }

         side = safeNormalize(side, new Vec3(1.0, 0.0, 0.0)).scale((double)halfWidth);
         Vec3 a = start.add(side);
         Vec3 b = end.add(side);
         Vec3 c = end.subtract(side);
         Vec3 d = start.subtract(side);
         quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
         quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
      }
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }

   private static SpinGoldenRatioClientEffects.EntityBasis entityBasis(Entity entity, float partialTick) {
      Vec3 origin = new Vec3(
         Mth.lerp((double)partialTick, entity.xo, entity.getX()),
         Mth.lerp((double)partialTick, entity.yo, entity.getY()),
         Mth.lerp((double)partialTick, entity.zo, entity.getZ())
      );
      float yawDegrees = entity instanceof LivingEntity living
         ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
         : Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
      float yaw = yawDegrees * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      Vec3 right = new Vec3((double)(-Mth.cos(yaw)), 0.0, (double)(-Mth.sin(yaw)));
      return new SpinGoldenRatioClientEffects.EntityBasis(origin, forward, right, new Vec3(0.0, 1.0, 0.0));
   }

   private static Vec3 safeNormalize(Vec3 vector, Vec3 fallback) {
      if (vector != null && vector.lengthSqr() > 1.0E-8) {
         return vector.normalize();
      } else {
         return fallback != null && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(1.0, 0.0, 0.0);
      }
   }

   private static float stageProgress(int gauge, int stageStart, int stageEnd) {
      if (stageEnd <= stageStart) {
         return gauge >= stageEnd ? 1.0F : 0.0F;
      } else {
         return Mth.clamp((float)(gauge - stageStart) / (float)(stageEnd - stageStart), 0.0F, 1.0F);
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static record EntityBasis(Vec3 origin, Vec3 forward, Vec3 right, Vec3 up) {
   }

   private static record PlayerVfxPose(
      Vec3 chest,
      Vec3 shoulder,
      Vec3 elbow,
      Vec3 palm,
      Vec3 bodyForward,
      Vec3 bodyRight,
      Vec3 bodyUp,
      Vec3 palmOut,
      Vec3 palmAcross,
      Vec3 palmDepth,
      double handWidth,
      double handDepth,
      double handScale
   ) {
   }
}
