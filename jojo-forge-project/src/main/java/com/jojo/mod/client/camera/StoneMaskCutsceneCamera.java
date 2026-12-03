package com.jojo.mod.client.camera;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskCutsceneCamera {
   private static ClientCameraAnchorEntity cameraAnchor = null;
   private static Entity previousCameraEntity = null;
   private static CameraType previousCameraType = null;
   private static boolean active = false;
   private static StoneMaskUseSequence.Phase lastPhase = StoneMaskUseSequence.Phase.NONE;
   private static Vec3 stableHandPoint = null;
   private static Vec3 stableCameraPos = null;
   private static Vec3 stableLookTarget = null;

   private StoneMaskCutsceneCamera() {
   }

   @SubscribeEvent
   public static void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.START) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null || minecraft.player == null) {
            stop(minecraft);
         } else if (!StoneMaskUseSequence.isActive()) {
            stop(minecraft);
         } else {
            if (!active) {
               start(minecraft);
            }

            StoneMaskUseSequence.forceInputLock(minecraft);
            updateCamera(minecraft);
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
   }

   private static void start(Minecraft minecraft) {
      if (minecraft.level != null && minecraft.player != null) {
         previousCameraEntity = minecraft.getCameraEntity();
         previousCameraType = minecraft.options.getCameraType();
         cameraAnchor = new ClientCameraAnchorEntity(minecraft.level);
         StoneMaskHandMaskAnchor.clear();
         clearStableState();
         lastPhase = StoneMaskUseSequence.Phase.NONE;
         minecraft.options.setCameraType(CameraType.FIRST_PERSON);
         minecraft.setCameraEntity(cameraAnchor);
         active = true;
         JojoMod.LOGGER.info("[StoneMaskCutsceneCamera] Started true hand follow camera");
      }
   }

   private static void stop(Minecraft minecraft) {
      if (active) {
         if (minecraft != null) {
            if (previousCameraEntity != null) {
               minecraft.setCameraEntity(previousCameraEntity);
            } else if (minecraft.player != null) {
               minecraft.setCameraEntity(minecraft.player);
            }

            if (previousCameraType != null) {
               minecraft.options.setCameraType(previousCameraType);
            }
         }

         if (cameraAnchor != null) {
            cameraAnchor.discard();
            cameraAnchor = null;
         }

         StoneMaskHandMaskAnchor.clear();
         clearStableState();
         previousCameraEntity = null;
         previousCameraType = null;
         active = false;
         lastPhase = StoneMaskUseSequence.Phase.NONE;
         JojoMod.LOGGER.info("[StoneMaskCutsceneCamera] Stopped");
      }
   }

   private static void updateCamera(Minecraft minecraft) {
      if (cameraAnchor != null && minecraft.player != null) {
         Player player = minecraft.player;
         float partialTick = minecraft.getFrameTime();
         Vec3 feet = StoneMaskUseSequence.getLockedFeetPosition();
         float yawRad = StoneMaskUseSequence.getLockedYRot() * 0.017453292F;
         Vec3 forward = new Vec3((double)(-Mth.sin(yawRad)), 0.0, (double)Mth.cos(yawRad)).normalize();
         Vec3 right = new Vec3((double)Mth.cos(yawRad), 0.0, (double)Mth.sin(yawRad)).normalize();
         Vec3 up = new Vec3(0.0, 1.0, 0.0);
         Vec3 chest = feet.add(0.0, (double)player.getBbHeight() * 0.68, 0.0);
         Vec3 head = feet.add(0.0, (double)player.getEyeHeight() + 0.05, 0.0);
         StoneMaskUseSequence.Phase phase = StoneMaskUseSequence.getPhase();
         if (phase != lastPhase) {
            clearStableState();
            lastPhase = phase;
         }

         Vec3 cameraPos;
         Vec3 lookTarget;
         switch (phase) {
            case RIGHT_HAND_TRACK_CAMERA:
               float handProgress = StoneMaskUseSequence.getHandTrackProgress(partialTick);
               float animationSeconds = ((float)StoneMaskUseSequence.getTick() + partialTick) / 20.0F;
               Vec3 expectedMaskFocus = StoneMaskHandMaskAnchor.computeExpectedTrackedMaskFocus(feet, StoneMaskUseSequence.getLockedYRot(), animationSeconds);
               Vec3 actualMaskFocus = getSafeActualTrackedMaskFocus(player, expectedMaskFocus, head, feet);
               Vec3 focusPoint = stabilizeHandPoint(actualMaskFocus == null ? expectedMaskFocus : actualMaskFocus, expectedMaskFocus);
               double frontOffset = Mth.lerp((double)handProgress, 0.84, 0.62);
               double upOffset = Mth.lerp((double)handProgress, 0.12, 0.06);
               cameraPos = focusPoint.add(forward.scale(frontOffset)).add(up.scale(upOffset));
               lookTarget = focusPoint.add(up.scale(0.012));
               break;
            case FACE_SIDE_MASK_ANIMATION: {
               float p = StoneMaskUseSequence.getFaceSideProgress(partialTick);
               Vec3 from = head.add(right.scale(0.95)).add(forward.scale(1.15)).add(up.scale(0.05));
               Vec3 to = head.add(right.scale(0.78)).add(forward.scale(1.05)).add(up.scale(0.02));
               cameraPos = lerp(from, to, p);
               lookTarget = head.add(right.scale(0.06)).add(up.scale(-0.03));
               break;
            }
            case FRONT_SLOW_ZOOM_OUT: {
               float p = StoneMaskUseSequence.getFrontZoomProgress(partialTick);
               Vec3 close = head.add(forward.scale(1.02)).add(up.scale(0.03));
               Vec3 far = head.add(forward.scale(1.36)).add(up.scale(0.07));
               cameraPos = lerp(close, far, smoothStep(p));
               lookTarget = head.add(up.scale(-0.04));
               break;
            }
            case FLASH:
               cameraPos = head.add(forward.scale(1.36)).add(up.scale(0.07));
               lookTarget = head.add(up.scale(-0.04));
               break;
            case BODY_EFFECT: {
               float p = StoneMaskUseSequence.getBodyEffectProgress(partialTick);
               double distance;
               if (p < 0.16F) {
                  float fast = p / 0.16F;
                  distance = Mth.lerp((double)easeOutCubic(fast), 1.36, 3.25);
               } else {
                  float slow = (p - 0.16F) / 0.84F;
                  distance = Mth.lerp((double)smoothStep(slow), 3.25, 4.15);
               }

               double height = Mth.lerp((double)smoothStep(p), 0.1, 0.42);
               cameraPos = chest.add(forward.scale(distance)).add(up.scale(height));
               lookTarget = chest.add(up.scale(0.34));
               break;
            }
            case GROUND_ANT_CAMERA_MASK_FALL: {
               float p = StoneMaskUseSequence.getGroundCameraProgress(partialTick);
               float fall = smoothStep(p);
               cameraPos = feet.add(forward.scale(1.08)).add(right.scale(0.2)).add(up.scale(0.16));
               lookTarget = feet.add(forward.scale(Mth.lerp((double)fall, 0.6, 0.78)))
                  .add(right.scale(0.03))
                  .add(up.scale(Mth.lerp((double)fall, 0.82, 0.24)));
               break;
            }
            case RESTORE_CAMERA:
               cameraPos = feet.add(forward.scale(1.08)).add(right.scale(0.2)).add(up.scale(0.16));
               lookTarget = feet.add(forward.scale(0.45)).add(up.scale(0.34));
               break;
            default:
               cameraPos = head.add(forward.scale(1.4)).add(up.scale(0.1));
               lookTarget = head;
         }

         cameraPos = stabilizeCameraPosition(cameraPos);
         lookTarget = stabilizeLookTarget(lookTarget);
         float[] rotation = lookAt(cameraPos, lookTarget);
         cameraAnchor.setCameraTransform(cameraPos, rotation[0], rotation[1]);
      }
   }

   private static Vec3 getSafeActualTrackedMaskFocus(Player player, Vec3 expectedMaskFocus, Vec3 head, Vec3 feet) {
      Vec3 actual = StoneMaskHandMaskAnchor.getFreshTrackedMaskFocus(player);
      if (!isFinite(actual)) {
         return null;
      } else if (!(actual.y < feet.y - 0.35) && !(actual.y > head.y + 1.35)) {
         double maxDistanceFromHead = 3.25;
         if (actual.distanceToSqr(head) > maxDistanceFromHead * maxDistanceFromHead) {
            return null;
         } else {
            double maxDifferenceFromExpected = 1.45;
            return actual.distanceToSqr(expectedMaskFocus) > maxDifferenceFromExpected * maxDifferenceFromExpected ? null : actual;
         }
      } else {
         return null;
      }
   }

   private static Vec3 stabilizeHandPoint(Vec3 target, Vec3 expected) {
      if (!isFinite(target)) {
         target = expected;
      }

      if (stableHandPoint == null) {
         stableHandPoint = target;
         return stableHandPoint;
      } else {
         Vec3 delta = target.subtract(stableHandPoint);
         double distance = delta.length();
         double maxFrameMove = 0.65;
         if (distance > maxFrameMove && distance > 1.0E-5) {
            target = expected;
            delta = expected.subtract(stableHandPoint);
            distance = delta.length();
            if (distance > maxFrameMove) {
               target = stableHandPoint.add(delta.scale(maxFrameMove / distance));
            }
         }

         stableHandPoint = stableHandPoint.lerp(target, 0.92);
         return stableHandPoint;
      }
   }

   private static Vec3 stabilizeCameraPosition(Vec3 target) {
      if (!isFinite(target)) {
         return stableCameraPos == null ? Vec3.ZERO : stableCameraPos;
      } else if (stableCameraPos == null) {
         stableCameraPos = target;
         return stableCameraPos;
      } else {
         Vec3 delta = target.subtract(stableCameraPos);
         double distance = delta.length();
         double maxFrameMove = 0.72;
         if (distance > maxFrameMove && distance > 1.0E-5) {
            target = stableCameraPos.add(delta.scale(maxFrameMove / distance));
         }

         stableCameraPos = stableCameraPos.lerp(target, 0.95);
         return stableCameraPos;
      }
   }

   private static Vec3 stabilizeLookTarget(Vec3 target) {
      if (!isFinite(target)) {
         return stableLookTarget == null ? Vec3.ZERO : stableLookTarget;
      } else if (stableLookTarget == null) {
         stableLookTarget = target;
         return stableLookTarget;
      } else {
         stableLookTarget = stableLookTarget.lerp(target, 0.95);
         return stableLookTarget;
      }
   }

   private static void clearStableState() {
      stableHandPoint = null;
      stableCameraPos = null;
      stableLookTarget = null;
   }

   private static Vec3 lerp(Vec3 from, Vec3 to, float progress) {
      float p = Mth.clamp(progress, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, from.x, to.x),
         Mth.lerp((double)p, from.y, to.y),
         Mth.lerp((double)p, from.z, to.z)
      );
   }

   private static float[] lookAt(Vec3 cameraPos, Vec3 targetPos) {
      Vec3 direction = targetPos.subtract(cameraPos);
      if (direction.lengthSqr() < 1.0E-8) {
         return new float[]{StoneMaskUseSequence.getLockedYRot(), StoneMaskUseSequence.getLockedXRot()};
      } else {
         direction = direction.normalize();
         double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
         float yaw = (float)(Mth.atan2(-direction.x, direction.z) * 57.2957763671875);
         float pitch = (float)(Mth.atan2(-direction.y, horizontal) * 57.2957763671875);
         return new float[]{yaw, pitch};
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static float smoothStep(float value) {
      float v = Mth.clamp(value, 0.0F, 1.0F);
      return v * v * (3.0F - 2.0F * v);
   }

   private static float easeOutCubic(float value) {
      float v = Mth.clamp(value, 0.0F, 1.0F);
      return 1.0F - (float)Math.pow((double)(1.0F - v), 3.0);
   }
}
