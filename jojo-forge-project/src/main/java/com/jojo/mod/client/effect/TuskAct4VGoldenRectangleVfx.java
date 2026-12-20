package com.jojo.mod.client.effect;

import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.eventbus.api.EventPriority;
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
public final class TuskAct4VGoldenRectangleVfx {
   private static final double PHI = 1.618033988749895;
   private static final double MAX_RENDER_DISTANCE_SQR = 9216.0;
   private static final float OUTLINE_R = 1.0F;
   private static final float OUTLINE_G = 0.29F;
   private static final float OUTLINE_B = 0.035F;
   private static final float CORE_R = 1.0F;
   private static final float CORE_G = 0.8F;
   private static final float CORE_B = 0.16F;
   private static final double DEFAULT_CENTER_Y_OFFSET = 0.9;
   private static TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor anchor;
   private static boolean renderedCameraSampleValid;
   private static Object renderedCameraLevelIdentity;
   private static float renderedCameraYaw;
   private static float renderedCameraPitch;
   private static float renderedCameraRoll;

   private TuskAct4VGoldenRectangleVfx() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onFinalCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.player != null && TuskAct4VTimeStopClientData.isLocalOwner()) {
         renderedCameraYaw = event.getYaw();
         renderedCameraPitch = event.getPitch();
         renderedCameraRoll = event.getRoll();
         renderedCameraLevelIdentity = minecraft.level;
         renderedCameraSampleValid = true;
      } else {
         renderedCameraSampleValid = false;
         renderedCameraLevelIdentity = null;
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         if (TuskAct4VHitClientState.getLocalCinematicView(event.getPartialTick()) != null) {
            return;
         }

         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && TuskAct4VTimeStopClientData.isActive()) {
            UUID ownerUuid = TuskAct4VTimeStopClientData.getOwnerUuid();
            if (ownerUuid == null) {
               anchor = null;
            } else {
               Player owner = minecraft.level.getPlayerByUUID(ownerUuid);
               if (owner != null && !owner.isSpectator()) {
                  Camera camera = event.getCamera();
                  float partialTick = event.getPartialTick();
                  float age = TuskAct4VTimeStopClientData.getActiveAge(partialTick);
                  ensureAnchor(owner, camera, partialTick, age);
                  if (anchor != null) {
                     Vec3 cameraPosition = camera.getPosition();
                     if (!(cameraPosition.distanceToSqr(anchor.originPosition) > 9216.0)) {
                        PoseStack poseStack = event.getPoseStack();
                        poseStack.pushPose();
                        poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
                        Matrix4f pose = poseStack.last().pose();
                        BufferSource buffers = minecraft.renderBuffers().bufferSource();
                        RenderType renderType = TuskAct4VGoldenRectangleTuning.USE_GLOW_RENDER ? RenderType.lightning() : RenderType.debugQuads();
                        VertexConsumer consumer = buffers.getBuffer(renderType);
                        renderFrameSet(pose, consumer, anchor, age);
                        buffers.endBatch(renderType);
                        poseStack.popPose();
                     }
                  }
               }
            }
         } else {
            anchor = null;
            renderedCameraSampleValid = false;
            renderedCameraLevelIdentity = null;
         }
      }
   }

   private static void ensureAnchor(Player owner, Camera camera, float partialTick, float age) {
      UUID uuid = owner.getUUID();
      boolean restarted = anchor == null || !uuid.equals(anchor.ownerUuid) || anchor.levelIdentity != owner.level() || age + 0.001F < anchor.lastSeenAge;
      if (restarted) {
         anchor = TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor.capture(owner, camera, partialTick, age);
      } else {
         anchor.update(owner, camera, partialTick, age);
      }
   }

   private static void renderFrameSet(Matrix4f pose, VertexConsumer consumer, TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor anchor, float age) {
      double globalScale = Math.max(0.001, TuskAct4VGoldenRectangleTuning.GLOBAL_SCALE);

      for (TuskAct4VGoldenRectangleTuning.Frame frame : TuskAct4VGoldenRectangleTuning.FRAMES) {
         if (frame != null && frame.enabled) {
            float reveal = smoothStep((age - frame.revealDelay) / Math.max(0.001F, TuskAct4VGoldenRectangleTuning.REVEAL_TICKS));
            if (!(reveal <= 0.001F)) {
               float motion = settleMotion((age - frame.motionDelay) / Math.max(0.001F, TuskAct4VGoldenRectangleTuning.MOTION_TICKS));
               double spawnWeight = 1.0 - (double)motion;
               TuskAct4VGoldenRectangleVfx.BreathMotion breath = computeAimBreath(frame, age);
               Vec3 localCenter = new Vec3(
                  TuskAct4VGoldenRectangleTuning.GLOBAL_X + frame.centerX + frame.spawnOffsetX * spawnWeight + breath.offsetX,
                  TuskAct4VGoldenRectangleTuning.GLOBAL_Y + frame.centerY + frame.spawnOffsetY * spawnWeight + breath.offsetY,
                  TuskAct4VGoldenRectangleTuning.GLOBAL_Z + frame.centerZ + frame.spawnOffsetZ * spawnWeight + breath.offsetZ
               );
               TuskAct4VGoldenRectangleVfx.FrameBasis localBasis = createFrameBasis(
                  frame.yawDeg + frame.spawnYawOffsetDeg * spawnWeight + breath.yawDeg,
                  frame.pitchDeg + frame.spawnPitchOffsetDeg * spawnWeight + breath.pitchDeg,
                  frame.rollDeg + frame.spawnRollOffsetDeg * spawnWeight + breath.rollDeg
               );
               Vec3 center = anchor.localPoint(localCenter);
               Vec3 right = anchor.localDirection(localBasis.right);
               Vec3 up = anchor.localDirection(localBasis.up);
               double startScale = Math.max(0.001, frame.spawnScale);
               double animatedScale = Mth.lerp((double)motion, startScale, 1.0) * globalScale;
               float width = (float)(Math.max(0.001, frame.width) * animatedScale * breath.widthScale);
               float height = (float)(Math.max(0.001, frame.height) * animatedScale * breath.heightScale);
               renderGoldenFrame(pose, consumer, center, right, up, width, height, reveal, Mth.clamp(frame.alpha, 0.0F, 1.0F));
            }
         }
      }
   }

   private static TuskAct4VGoldenRectangleVfx.BreathMotion computeAimBreath(TuskAct4VGoldenRectangleTuning.Frame frame, float age) {
      float aimAge = age - (float)Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS);
      if (aimAge <= 0.0F) {
         return TuskAct4VGoldenRectangleVfx.BreathMotion.NONE;
      } else {
         float blend = smootherStep(aimAge / Math.max(0.001F, TuskAct4VGoldenRectangleTuning.AIM_BREATH_BLEND_TICKS));
         double continuousRollDeg = 0.0;
         if (TuskAct4VGoldenRectangleTuning.AIM_CONTINUOUS_ROTATION_ENABLED) {
            continuousRollDeg = (double)(aimAge * blend) * TuskAct4VGoldenRectangleTuning.AIM_CONTINUOUS_ROLL_DEG_PER_TICK * frame.aimSpinMultiplier;
         }

         if (!TuskAct4VGoldenRectangleTuning.AIM_BREATH_ENABLED) {
            return TuskAct4VGoldenRectangleVfx.BreathMotion.rotationOnly(continuousRollDeg);
         } else {
            double motionStrength = Math.max(0.0, frame.breathStrength) * (double)blend;
            if (motionStrength <= 1.0E-6) {
               return TuskAct4VGoldenRectangleVfx.BreathMotion.rotationOnly(continuousRollDeg);
            } else {
               double seedPhase = frame.breathPhaseDeg * 0.01745329238474369;
               double phaseVariation = Math.sin(seedPhase * 1.71) * 0.5 + 0.5;
               double speedScale = 0.92 + phaseVariation * 0.18;
               double speed = (double)TuskAct4VGoldenRectangleTuning.AIM_RING_SWAY_SPEED * speedScale;
               double wobble = Math.max(0.0, TuskAct4VGoldenRectangleTuning.AIM_RING_WOBBLE);
               double lurchClock = (double)aimAge * (0.1 + Math.abs(speed) * 0.52) + seedPhase;
               double pitchRad = (
                     Math.sin(lurchClock * 1.03 + seedPhase * 0.31) * (0.09 + wobble * 1.55) + Math.cos(lurchClock * 1.67 - seedPhase * 0.48) * 0.025
                  )
                  * motionStrength
                  * TuskAct4VGoldenRectangleTuning.AIM_RING_ANGLE_STRENGTH;
               double rollRad = (
                     Math.cos(lurchClock * 0.88 - seedPhase * 0.27) * (0.082 + wobble * 1.45) + Math.sin(lurchClock * 1.51 + seedPhase * 0.42) * 0.022
                  )
                  * motionStrength
                  * TuskAct4VGoldenRectangleTuning.AIM_RING_ANGLE_STRENGTH;
               double yawRad = Math.sin(lurchClock * 0.72 + seedPhase * 0.46)
                  * (0.09 + wobble * 0.6)
                  * motionStrength
                  * TuskAct4VGoldenRectangleTuning.AIM_RING_ANGLE_STRENGTH;
               double widthScale = 1.0
                  + (Math.sin(lurchClock * 0.77 + seedPhase * 0.71) * (0.055 + wobble * 0.8) + Math.cos(lurchClock * 1.21 - seedPhase * 0.23) * 0.018)
                     * motionStrength
                     * TuskAct4VGoldenRectangleTuning.AIM_RING_SCALE_STRENGTH;
               double heightScale = 1.0
                  + (Math.cos(lurchClock * 0.83 - seedPhase * 0.38) * (0.05 + wobble * 0.74) + Math.sin(lurchClock * 1.17 + seedPhase * 0.33) * 0.017)
                     * motionStrength
                     * TuskAct4VGoldenRectangleTuning.AIM_RING_SCALE_STRENGTH;
               double positionStrength = motionStrength * TuskAct4VGoldenRectangleTuning.AIM_RING_POSITION_STRENGTH;
               double offsetX = Math.sin(lurchClock * 1.37 + seedPhase) * wobble * 0.55 * positionStrength;
               double offsetY = Math.cos(lurchClock * 1.19 - seedPhase * 0.5) * wobble * 0.34 * positionStrength;
               double offsetZ = Math.sin(lurchClock * 1.29 - seedPhase) * wobble * 0.46 * positionStrength;
               return new TuskAct4VGoldenRectangleVfx.BreathMotion(
                  offsetX,
                  offsetY,
                  offsetZ,
                  yawRad / 0.01745329238474369,
                  pitchRad / 0.01745329238474369,
                  rollRad / 0.01745329238474369 + continuousRollDeg,
                  Math.max(0.7, widthScale),
                  Math.max(0.7, heightScale)
               );
            }
         }
      }
   }

   private static TuskAct4VGoldenRectangleVfx.FrameBasis createFrameBasis(double yawDeg, double pitchDeg, double rollDeg) {
      Vec3 right = rotateEuler(new Vec3(1.0, 0.0, 0.0), yawDeg, pitchDeg, rollDeg);
      Vec3 upCandidate = rotateEuler(new Vec3(0.0, 1.0, 0.0), yawDeg, pitchDeg, rollDeg);
      right = safeNormalize(right, new Vec3(1.0, 0.0, 0.0));
      Vec3 up = upCandidate.subtract(right.scale(upCandidate.dot(right)));
      up = safeNormalize(up, new Vec3(0.0, 1.0, 0.0));
      return new TuskAct4VGoldenRectangleVfx.FrameBasis(right, up);
   }

   private static Vec3 rotateEuler(Vec3 vector, double yawDeg, double pitchDeg, double rollDeg) {
      double yaw = yawDeg * 0.01745329238474369;
      double pitch = pitchDeg * 0.01745329238474369;
      double roll = rollDeg * 0.01745329238474369;
      double cosYaw = Math.cos(yaw);
      double sinYaw = Math.sin(yaw);
      double x1 = vector.x * cosYaw + vector.z * sinYaw;
      double y1 = vector.y;
      double z1 = -vector.x * sinYaw + vector.z * cosYaw;
      double cosPitch = Math.cos(pitch);
      double sinPitch = Math.sin(pitch);
      double y2 = y1 * cosPitch - z1 * sinPitch;
      double z2 = y1 * sinPitch + z1 * cosPitch;
      double cosRoll = Math.cos(roll);
      double sinRoll = Math.sin(roll);
      double x3 = x1 * cosRoll - y2 * sinRoll;
      double y3 = x1 * sinRoll + y2 * cosRoll;
      return new Vec3(x3, y3, z2);
   }

   private static void renderGoldenFrame(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 horizontal, Vec3 vertical, float width, float height, float progress, float alpha
   ) {
      Vec3 right = safeNormalize(horizontal, new Vec3(1.0, 0.0, 0.0));
      Vec3 upCandidate = safeNormalize(vertical, new Vec3(0.0, 1.0, 0.0));
      Vec3 up = upCandidate.subtract(right.scale(upCandidate.dot(right)));
      up = safeNormalize(up, new Vec3(0.0, 1.0, 0.0));
      Vec3 normal = safeNormalize(right.cross(up), new Vec3(0.0, 0.0, 1.0));
      Vec3 topLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)height * 0.5);
      Vec3 topRight = planePoint(center, right, up, (double)width * 0.5, (double)height * 0.5);
      Vec3 bottomRight = planePoint(center, right, up, (double)width * 0.5, (double)(-height) * 0.5);
      Vec3 bottomLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)(-height) * 0.5);
      Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
      Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};
      float scaled = Mth.clamp(progress, 0.0F, 1.0F) * 4.0F;

      for (int edge = 0; edge < 4; edge++) {
         float edgeProgress = Mth.clamp(scaled - (float)edge, 0.0F, 1.0F);
         if (!(edgeProgress <= 0.0F)) {
            Vec3 end = starts[edge].lerp(ends[edge], (double)edgeProgress);
            drawGoldenRibbon(pose, consumer, starts[edge], end, normal, alpha);
         }
      }
   }

   private static void drawGoldenRibbon(Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float alpha) {
      if (!TuskAct4VGoldenRectangleTuning.USE_GLOW_RENDER) {
         drawPlanarRibbon(pose, consumer, start, end, planeNormal, TuskAct4VGoldenRectangleTuning.CORE_HALF_WIDTH, 1.0F, 0.8F, 0.16F, alpha);
      } else {
         drawPlanarRibbon(pose, consumer, start, end, planeNormal, TuskAct4VGoldenRectangleTuning.OUTLINE_HALF_WIDTH, 1.0F, 0.29F, 0.035F, alpha);
         drawPlanarRibbon(pose, consumer, start, end, planeNormal, TuskAct4VGoldenRectangleTuning.CORE_HALF_WIDTH, 1.0F, 0.8F, 0.16F, alpha);
      }
   }

   private static void drawPlanarRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-9)) {
         tangent = tangent.normalize();
         Vec3 side = planeNormal.cross(tangent);
         if (!(side.lengthSqr() < 1.0E-9)) {
            side = side.normalize().scale((double)halfWidth);
            quadDoubleSided(pose, consumer, start.add(side), end.add(side), end.subtract(side), start.subtract(side), red, green, blue, alpha);
         }
      }
   }

   private static TuskAct4VGoldenRectangleVfx.Basis getRenderedCameraBasis(Object levelIdentity) {
      return renderedCameraSampleValid && renderedCameraLevelIdentity == levelIdentity
         ? basisFromAngles(renderedCameraYaw, renderedCameraPitch, renderedCameraRoll)
         : null;
   }

   private static TuskAct4VGoldenRectangleVfx.Basis basisFromAngles(float yawDeg, float pitchDeg, float rollDeg) {
      Vec3 forward = safeNormalize(Vec3.directionFromRotation(pitchDeg, yawDeg), new Vec3(0.0, 0.0, 1.0));
      Vec3 horizontalForward = safeNormalize(Vec3.directionFromRotation(0.0F, yawDeg), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = safeNormalize(new Vec3(0.0, 1.0, 0.0).cross(horizontalForward), new Vec3(1.0, 0.0, 0.0));
      Vec3 up = safeNormalize(forward.cross(right), new Vec3(0.0, 1.0, 0.0));
      if (Math.abs(rollDeg) > 1.0E-5F) {
         double roll = (double)(rollDeg * 0.017453292F);
         double cos = Math.cos(roll);
         double sin = Math.sin(roll);
         Vec3 rolledRight = right.scale(cos).subtract(up.scale(sin));
         Vec3 rolledUp = right.scale(sin).add(up.scale(cos));
         right = safeNormalize(rolledRight, right);
         up = safeNormalize(rolledUp, up);
      }

      right = right.subtract(forward.scale(right.dot(forward)));
      right = safeNormalize(right, new Vec3(1.0, 0.0, 0.0));
      up = safeNormalize(forward.cross(right), up);
      right = safeNormalize(up.cross(forward), right);
      return new TuskAct4VGoldenRectangleVfx.Basis(right, up, forward);
   }

   private static Vec3 interpolatedPosition(Player player, float partialTick) {
      float t = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)t, player.xo, player.getX()),
         Mth.lerp((double)t, player.yo, player.getY()),
         Mth.lerp((double)t, player.zo, player.getZ())
      );
   }

   private static Vec3 centerPosition(Player player, float partialTick) {
      return interpolatedPosition(player, partialTick).add(0.0, resolveCenterYOffset(player), 0.0);
   }

   private static double resolveCenterYOffset(Player player) {
      return player == null ? 0.9 : Math.max(0.9, (double)player.getBbHeight() * 0.5);
   }

   private static Vec3 planePoint(Vec3 center, Vec3 horizontal, Vec3 vertical, double x, double y) {
      return center.add(horizontal.scale(x)).add(vertical.scale(y));
   }

   private static Vec3 safeNormalize(Vec3 vector, Vec3 fallback) {
      return vector.lengthSqr() < 1.0E-9 ? fallback.normalize() : vector.normalize();
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float smootherStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
   }

   private static float settleMotion(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      float base = smootherStep(t);
      if (TuskAct4VGoldenRectangleTuning.SETTLE_REBOUND_ENABLED && !(t >= 1.0F)) {
         float reboundStart = Mth.clamp(TuskAct4VGoldenRectangleTuning.SETTLE_REBOUND_START, 0.0F, 0.95F);
         if (t <= reboundStart) {
            return base;
         } else {
            float reboundT = (t - reboundStart) / Math.max(0.001F, 1.0F - reboundStart);
            float envelope = 1.0F - reboundT;
            envelope *= envelope;
            float rebound = (float)Math.sin((double)reboundT * 3.141592653589793 * 2.0)
               * Math.max(0.0F, TuskAct4VGoldenRectangleTuning.SETTLE_REBOUND_AMPLITUDE)
               * envelope;
            return base + rebound;
         }
      } else {
         return base;
      }
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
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

   private static final class Basis {
      private final Vec3 right;
      private final Vec3 up;
      private final Vec3 forward;

      private Basis(Vec3 right, Vec3 up, Vec3 forward) {
         this.right = right;
         this.up = up;
         this.forward = forward;
      }
   }

   private static final class BreathMotion {
      private static final TuskAct4VGoldenRectangleVfx.BreathMotion NONE = new TuskAct4VGoldenRectangleVfx.BreathMotion(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 1.0);
      private final double offsetX;
      private final double offsetY;
      private final double offsetZ;
      private final double yawDeg;
      private final double pitchDeg;
      private final double rollDeg;
      private final double widthScale;
      private final double heightScale;

      private BreathMotion(
         double offsetX, double offsetY, double offsetZ, double yawDeg, double pitchDeg, double rollDeg, double widthScale, double heightScale
      ) {
         this.offsetX = offsetX;
         this.offsetY = offsetY;
         this.offsetZ = offsetZ;
         this.yawDeg = yawDeg;
         this.pitchDeg = pitchDeg;
         this.rollDeg = rollDeg;
         this.widthScale = widthScale;
         this.heightScale = heightScale;
      }

      private static TuskAct4VGoldenRectangleVfx.BreathMotion rotationOnly(double rollDeg) {
         return Math.abs(rollDeg) <= 1.0E-9 ? NONE : new TuskAct4VGoldenRectangleVfx.BreathMotion(0.0, 0.0, 0.0, 0.0, 0.0, rollDeg, 1.0, 1.0);
      }
   }

   private static final class FrameBasis {
      private final Vec3 right;
      private final Vec3 up;

      private FrameBasis(Vec3 right, Vec3 up) {
         this.right = right;
         this.up = up;
      }
   }

   private static final class GoldenFrameAnchor {
      private final UUID ownerUuid;
      private final Object levelIdentity;
      private Vec3 originPosition;
      private Vec3 right;
      private Vec3 up;
      private Vec3 forward;
      private double centerYOffset;
      private boolean basisCaptured;
      private float lastSeenAge;

      private GoldenFrameAnchor(UUID ownerUuid, Object levelIdentity, float lastSeenAge) {
         this.ownerUuid = ownerUuid;
         this.levelIdentity = levelIdentity;
         this.lastSeenAge = lastSeenAge;
         this.up = new Vec3(0.0, 1.0, 0.0);
         this.right = new Vec3(1.0, 0.0, 0.0);
         this.forward = new Vec3(0.0, 0.0, 1.0);
         this.originPosition = Vec3.ZERO;
         this.centerYOffset = 0.9;
         this.basisCaptured = false;
      }

      private static TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor capture(Player owner, Camera camera, float partialTick, float age) {
         TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor anchor = new TuskAct4VGoldenRectangleVfx.GoldenFrameAnchor(owner.getUUID(), owner.level(), age);
         anchor.update(owner, camera, partialTick, age);
         return anchor;
      }

      private void update(Player owner, Camera camera, float partialTick, float age) {
         this.lastSeenAge = age;
         this.centerYOffset = TuskAct4VGoldenRectangleVfx.resolveCenterYOffset(owner);
         this.originPosition = TuskAct4VGoldenRectangleVfx.centerPosition(owner, partialTick);
         if (!this.basisCaptured || TuskAct4VGoldenRectangleTuning.FOLLOW_CAMERA_DURING_V) {
            TuskAct4VGoldenRectangleVfx.Basis target = this.resolveTargetBasis(owner, camera, partialTick);
            this.applyTargetBasis(target);
            this.basisCaptured = true;
         }
      }

      private TuskAct4VGoldenRectangleVfx.Basis resolveTargetBasis(Player owner, Camera camera, float partialTick) {
         boolean localOwner = Minecraft.getInstance().player != null && owner == Minecraft.getInstance().player && TuskAct4VTimeStopClientData.isLocalOwner();
         if (localOwner) {
            TuskAct4VGoldenRectangleVfx.Basis rendered = TuskAct4VGoldenRectangleVfx.getRenderedCameraBasis(owner.level());
            if (rendered != null) {
               return rendered;
            }

            if (camera != null && camera.isInitialized()) {
               Vector3f lookVector = camera.getLookVector();
               Vec3 fallbackForward = TuskAct4VGoldenRectangleVfx.safeNormalize(
                  new Vec3((double)lookVector.x(), (double)lookVector.y(), (double)lookVector.z()), this.forward
               );
               Vec3 horizontalForward = new Vec3(fallbackForward.x, 0.0, fallbackForward.z);
               horizontalForward = TuskAct4VGoldenRectangleVfx.safeNormalize(horizontalForward, this.forward);
               Vec3 fallbackRight = TuskAct4VGoldenRectangleVfx.safeNormalize(new Vec3(0.0, 1.0, 0.0).cross(horizontalForward), this.right);
               Vec3 fallbackUp = TuskAct4VGoldenRectangleVfx.safeNormalize(fallbackForward.cross(fallbackRight), this.up);
               return new TuskAct4VGoldenRectangleVfx.Basis(fallbackRight, fallbackUp, fallbackForward);
            }
         }

         float bodyYaw = Mth.rotLerp(partialTick, owner.yBodyRotO, owner.yBodyRot);
         float yawRadians = bodyYaw * 0.017453292F;
         Vec3 targetForward = TuskAct4VGoldenRectangleVfx.safeNormalize(
            new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians)), this.forward
         );
         Vec3 targetRight = TuskAct4VGoldenRectangleVfx.safeNormalize(
            new Vec3((double)(-Mth.cos(yawRadians)), 0.0, (double)(-Mth.sin(yawRadians))), this.right
         );
         Vec3 targetUp = new Vec3(0.0, 1.0, 0.0);
         return new TuskAct4VGoldenRectangleVfx.Basis(targetRight, targetUp, targetForward);
      }

      private void applyTargetBasis(TuskAct4VGoldenRectangleVfx.Basis target) {
         Vec3 targetForward = TuskAct4VGoldenRectangleVfx.safeNormalize(target.forward, this.forward);
         Vec3 targetRight = target.right.subtract(targetForward.scale(target.right.dot(targetForward)));
         targetRight = TuskAct4VGoldenRectangleVfx.safeNormalize(targetRight, this.right);
         Vec3 targetUp = TuskAct4VGoldenRectangleVfx.safeNormalize(targetForward.cross(targetRight), this.up);
         targetRight = TuskAct4VGoldenRectangleVfx.safeNormalize(targetUp.cross(targetForward), targetRight);
         this.forward = targetForward;
         this.right = targetRight;
         this.up = targetUp;
      }

      private Vec3 localPoint(Vec3 local) {
         return this.originPosition
            .add(this.right.scale(local.x))
            .add(this.up.scale(local.y))
            .add(this.forward.scale(local.z));
      }

      private Vec3 localDirection(Vec3 local) {
         return TuskAct4VGoldenRectangleVfx.safeNormalize(
            this.right.scale(local.x).add(this.up.scale(local.y)).add(this.forward.scale(local.z)), this.up
         );
      }
   }
}
