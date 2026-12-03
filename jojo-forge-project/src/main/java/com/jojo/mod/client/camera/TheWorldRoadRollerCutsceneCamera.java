package com.jojo.mod.client.camera;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import com.jojo.mod.stand.theworld.RoadRollerRigTransform;
import com.jojo.mod.stand.theworld.TheWorldRoadRollerMotion;
import com.jojo.mod.stand.theworld.TheWorldRoadRollerTuning;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldRoadRollerCutsceneCamera {
   private static final Vec3 MODEL_CENTER_LOCAL = new Vec3(0.0, 2.015625, 0.28125);
   private static CameraType previousCameraType;
   private static Vec3 introPosition;
   private static float introYaw;
   private static float introPitch;
   private static Vec3 lastAppliedPosition;
   private static Vec3 closeupSmoothedHeadOffset;
   private static Vec3 closeupSmoothedForward;
   private static boolean closeupAnchorActive;
   private static Vec3 combatSmoothedFaceOffset;
   private static double groundTrackBaseY = 0.0 / 0.0;
   private static float lockedMachineYaw = 0.0F / 0.0F;
   private static boolean active;

   private TheWorldRoadRollerCutsceneCamera() {
   }

   public static boolean isActive() {
      return active;
   }

   public static float getLockedMachineYaw(float fallback) {
      return active && !Float.isNaN(lockedMachineYaw) ? lockedMachineYaw : fallback;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderOverlayPre(Pre event) {
      if (RoadRollerClientMovement.isLocalSequenceActive()
         && event.getOverlay() != null
         && event.getOverlay().id() != null
         && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onCameraAnglesEarly(ComputeCameraAngles event) {
      if (active && RoadRollerClientMovement.getLocalVisualFrame((float)event.getPartialTick()) == null) {
         stop(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getLocalVisualFrame((float)event.getPartialTick());
      if (frame != null && !(frame.age() >= 460.0F)) {
         if (!active) {
            start(minecraft, event, frame);
         }

         keepRealPlayerCamera(minecraft);
         Vec3 livePosition = liveReturnPosition(minecraft, event);
         float liveYaw = event.getYaw();
         float livePitch = event.getPitch();
         TheWorldRoadRollerCutsceneCamera.CameraTransform shot = buildShot(frame);
         float age = frame.age();
         if (introPosition != null && age < 6.0F) {
            float p = smoothStep(age / Math.max(1.0F, 6.0F));
            shot = new TheWorldRoadRollerCutsceneCamera.CameraTransform(
               introPosition.lerp(shot.position(), (double)p),
               Mth.rotLerp(p, introYaw, shot.yaw()),
               Mth.lerp(p, introPitch, shot.pitch()),
               Mth.lerp(p, 0.0F, shot.roll())
            );
         }

         float restoreStart = 452.0F;
         if (age > restoreStart) {
            float p = smoothStep((age - restoreStart) / Math.max(1.0F, 8.0F));
            shot = new TheWorldRoadRollerCutsceneCamera.CameraTransform(
               shot.position().lerp(livePosition, (double)p),
               Mth.rotLerp(p, shot.yaw(), liveYaw),
               Mth.lerp(p, shot.pitch(), livePitch),
               Mth.lerp(p, shot.roll(), 0.0F)
            );
         }

         apply(event, shot);
      } else {
         stop(minecraft);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      if (event.usedConfiguredFov()) {
         RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getLocalVisualFrame((float)event.getPartialTick());
         if (frame != null && !(frame.age() >= 460.0F)) {
            double authored = cinematicFov(frame.age());
            double liveFov = event.getFOV();
            if (frame.age() < 6.0F) {
               float p = smoothStep(frame.age() / Math.max(1.0F, 6.0F));
               authored = Mth.lerp((double)p, liveFov, authored);
            }

            float restoreStart = 452.0F;
            if (frame.age() > restoreStart) {
               float p = smoothStep((frame.age() - restoreStart) / Math.max(1.0F, 8.0F));
               authored = Mth.lerp((double)p, authored, liveFov);
            }

            event.setFOV(Math.max(1.0, authored));
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
   }

   private static void start(Minecraft minecraft, ComputeCameraAngles event, RoadRollerClientMovement.VisualFrame frame) {
      previousCameraType = minecraft.options.getCameraType();
      introPosition = event.getCamera().getPosition();
      introYaw = event.getYaw();
      introPitch = event.getPitch();
      lastAppliedPosition = introPosition;
      lockedMachineYaw = frame.visualYaw();
      Vec3 authoredStart = RoadRollerClientMovement.getLocalAuthoredPlayerPosition(0.0F);
      groundTrackBaseY = authoredStart != null ? authoredStart.y : frame.playerFeet().y;
      active = true;
      keepRealPlayerCamera(minecraft);
   }

   private static void stop(Minecraft minecraft) {
      if (active) {
         if (minecraft != null) {
            if (minecraft.player != null && minecraft.getCameraEntity() != minecraft.player) {
               minecraft.setCameraEntity(minecraft.player);
            }

            if (CombatShoulderCamera.shouldUseShoulderCamera(minecraft) && lastAppliedPosition != null) {
               CombatShoulderCamera.acceptCinematicHandoff(lastAppliedPosition, previousCameraType);
            } else if (previousCameraType != null) {
               minecraft.options.setCameraType(previousCameraType);
            }
         }

         previousCameraType = null;
         introPosition = null;
         lastAppliedPosition = null;
         closeupSmoothedHeadOffset = null;
         closeupSmoothedForward = null;
         closeupAnchorActive = false;
         combatSmoothedFaceOffset = null;
         groundTrackBaseY = 0.0 / 0.0;
         lockedMachineYaw = 0.0F / 0.0F;
         active = false;
      }
   }

   private static void keepRealPlayerCamera(Minecraft minecraft) {
      if (minecraft != null && minecraft.player != null) {
         if (minecraft.getCameraEntity() != minecraft.player) {
            minecraft.setCameraEntity(minecraft.player);
         }

         if (minecraft.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      }
   }

   private static TheWorldRoadRollerCutsceneCamera.CameraTransform buildShot(RoadRollerClientMovement.VisualFrame frame) {
      float age = frame.age();
      float machineYaw = getLockedMachineYaw(frame.visualYaw());
      float playerYaw = TheWorldRoadRollerMotion.playerBodyYaw(machineYaw);
      TheWorldRoadRollerCutsceneCamera.Basis basis = basis(playerYaw);
      Vec3 feet = frame.playerFeet();
      Vec3 rollerCenter = TheWorldRoadRollerTuning.renderedModelPointToWorld(frame.roadRollerPosition(), machineYaw, MODEL_CENTER_LOCAL, age);
      Vec3 position;
      Vec3 focus;
      float authoredRoll;
      if (age < 120.0F) {
         position = groundTrackPosition(feet, basis);
         focus = groundTrackFocus(feet, basis);
         authoredRoll = 0.0F;
      } else if (age < 180.0F) {
         float p = smoothStep(progress(age, 120.0F, 180.0F));
         Vec3 fromPosition = groundTrackPosition(feet, basis);
         Vec3 fromFocus = groundTrackFocus(feet, basis);
         Vec3 targetPosition = rollerCenter.add(basis.forward().scale(1.05)).add(basis.right().scale(0.08)).add(0.0, -5.15, 0.0);
         Vec3 playerFocus = feet.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 1.0, 0.0);
         Vec3 targetFocus = rollerCenter.lerp(playerFocus, Mth.clamp(0.28, 0.0, 1.0));
         position = fromPosition.lerp(targetPosition, (double)p);
         focus = fromFocus.lerp(targetFocus, (double)p);
         authoredRoll = Mth.lerp(p, 0.0F, 0.0F);
      } else if (age < 230.0F) {
         float closeupProgress = smoothStep(progress(age, 180.0F, 230.0F));
         float playerOuterPitch = RoadRollerRigTransform.playerOuterPitchDegrees(age);
         Vec3 fallbackRight = basis.right().normalize();
         Vec3 fallbackUp = rotateAroundAxis(new Vec3(0.0, 1.0, 0.0), fallbackRight, playerOuterPitch).normalize();
         Vec3 fallbackForward = rotateAroundAxis(basis.forward(), fallbackRight, playerOuterPitch).normalize();
         RoadRollerFaceAnchor.Anchor faceAnchor = Minecraft.getInstance().player == null ? null : RoadRollerFaceAnchor.getFresh(Minecraft.getInstance().player);
         Vec3 fallbackHeadOffset = fallbackUp.scale(1.62);
         Vec3 targetHeadOffset = fallbackHeadOffset;
         if (faceAnchor != null && faceAnchor.centerOffset() != null) {
            Vec3 candidate = faceAnchor.centerOffset();
            double maxDistance = Math.max(0.1, 2.6);
            if (Double.isFinite(candidate.x)
               && Double.isFinite(candidate.y)
               && Double.isFinite(candidate.z)
               && candidate.lengthSqr() <= maxDistance * maxDistance) {
               targetHeadOffset = candidate;
            }
         }

         if (closeupAnchorActive && closeupSmoothedHeadOffset != null) {
            Vec3 localDelta = targetHeadOffset.subtract(closeupSmoothedHeadOffset);
            double deadzone = Math.max(0.0, 0.008);
            if (localDelta.lengthSqr() > deadzone * deadzone) {
               double smoothing = Mth.clamp(0.18, 0.0, 1.0);
               Vec3 step = localDelta.scale(smoothing);
               double maxStep = Math.max(0.0, 0.07);
               if (maxStep > 0.0 && step.lengthSqr() > maxStep * maxStep) {
                  step = step.normalize().scale(maxStep);
               }

               closeupSmoothedHeadOffset = closeupSmoothedHeadOffset.add(step);
            }
         } else {
            closeupSmoothedHeadOffset = targetHeadOffset;
            closeupAnchorActive = true;
         }

         Vec3 closeupCenter = feet.add(closeupSmoothedHeadOffset);
         Vec3 targetForward = faceAnchor != null ? safeDirection(faceAnchor.forward(), fallbackForward) : fallbackForward;
         if (closeupSmoothedForward == null) {
            closeupSmoothedForward = targetForward;
         } else {
            double dot = closeupSmoothedForward.dot(targetForward);
            if (Double.isFinite(dot) && dot >= 0.35) {
               double directionSmoothing = Mth.clamp(0.028, 0.0, 1.0);
               Vec3 blendedForward = closeupSmoothedForward.scale(1.0 - directionSmoothing).add(targetForward.scale(directionSmoothing));
               if (blendedForward.lengthSqr() > 1.0E-8) {
                  closeupSmoothedForward = blendedForward.normalize();
               }
            }
         }

         Vec3 closeupForward = safeDirection(closeupSmoothedForward, fallbackForward);
         Vec3 projectedRight = fallbackRight.subtract(closeupForward.scale(fallbackRight.dot(closeupForward)));
         Vec3 closeupRight;
         if (projectedRight.lengthSqr() > 1.0E-8) {
            closeupRight = projectedRight.normalize();
         } else if (faceAnchor != null) {
            closeupRight = safeDirection(faceAnchor.right(), fallbackRight);
         } else {
            closeupRight = fallbackRight;
         }

         Vec3 closeupUp = closeupForward.cross(closeupRight);
         if (closeupUp.lengthSqr() > 1.0E-8) {
            closeupUp = closeupUp.normalize();
         } else {
            closeupUp = fallbackUp;
         }

         if (closeupUp.dot(fallbackUp) < 0.0) {
            closeupRight = closeupRight.scale(-1.0);
            closeupUp = closeupUp.scale(-1.0);
         }

         double cameraForward = lerp(2.08, 1.8, (double)closeupProgress);
         double cameraRight = lerp(-0.64, -0.46, (double)closeupProgress);
         double cameraUp = lerp(0.16, 0.08, (double)closeupProgress);
         position = closeupCenter.add(closeupForward.scale(cameraForward))
            .add(closeupRight.scale(cameraRight))
            .add(closeupUp.scale(cameraUp));
         focus = closeupCenter.add(closeupForward.scale(-0.04)).add(closeupRight.scale(0.04)).add(closeupUp.scale(-0.34));
         authoredRoll = Mth.lerp(closeupProgress, -4.8F, -3.2F);
      } else if (age < 260.0F) {
         position = rollerCenter.add(basis.forward().scale(-0.35)).add(basis.right().scale(0.4)).add(0.0, 9.6, 0.0);
         focus = rollerCenter.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 0.15, 0.0);
         authoredRoll = 0.0F;
      } else if (age < 350.0F) {
         Vec3 faceCenter = combatFaceCenter(feet);
         if (age < 310.0F) {
            float p = smoothStep(progress(age, 260.0F, 310.0F));
            double cameraForward = lerp(1.08, 0.86, (double)p);
            double cameraRight = lerp(0.28, 0.1, (double)p);
            double cameraUp = lerp(-0.1, -0.18, (double)p);
            position = faceCenter.add(basis.forward().scale(cameraForward)).add(basis.right().scale(cameraRight)).add(0.0, cameraUp, 0.0);
            focus = faceCenter.add(basis.forward().scale(lerp(0.0, 0.0, (double)p)))
               .add(basis.right().scale(lerp(-0.02, 0.0, (double)p)))
               .add(0.0, lerp(-0.07, -0.1, (double)p), 0.0);
            authoredRoll = Mth.lerp(p, -1.2F, -2.2F);
         } else {
            float rawP = progress(age, 310.0F, 350.0F);
            float mid = Mth.clamp(0.42F, 0.1F, 0.9F);
            double cameraForward;
            double cameraRight;
            double cameraUp;
            double focusForward;
            double focusRight;
            double focusUp;
            if (rawP < mid) {
               float q = smoothStep(Mth.clamp(rawP / mid, 0.0F, 1.0F));
               cameraForward = lerp(0.86, 1.02, (double)q);
               cameraRight = lerp(0.1, -0.96, (double)q);
               cameraUp = lerp(-0.18, -0.68, (double)q);
               focusForward = lerp(0.0, 0.02, (double)q);
               focusRight = lerp(0.0, 0.1, (double)q);
               focusUp = lerp(-0.1, -0.04, (double)q);
               authoredRoll = Mth.lerp(q, -2.2F, -7.5F);
            } else {
               float q = smoothStep(Mth.clamp((rawP - mid) / (1.0F - mid), 0.0F, 1.0F));
               cameraForward = lerp(1.02, 0.72, (double)q);
               cameraRight = lerp(-0.96, -0.86, (double)q);
               cameraUp = lerp(-0.68, -1.02, (double)q);
               focusForward = lerp(0.02, 0.02, (double)q);
               focusRight = lerp(0.1, 0.16, (double)q);
               focusUp = lerp(-0.04, -0.02, (double)q);
               authoredRoll = Mth.lerp(q, -7.5F, -4.5F);
            }

            position = faceCenter.add(basis.forward().scale(cameraForward)).add(basis.right().scale(cameraRight)).add(0.0, cameraUp, 0.0);
            focus = faceCenter.add(basis.forward().scale(focusForward)).add(basis.right().scale(focusRight)).add(0.0, focusUp, 0.0);
         }
      } else if (age < 360.0F) {
         float p = smoothStep(progress(age, 350.0F, 360.0F));
         position = rollerCenter.add(basis.forward().scale(lerp(0.35, 0.35, (double)p)))
            .add(basis.right().scale(lerp(-0.25, -0.25, (double)p)))
            .add(0.0, lerp(9.8, 11.3, (double)p), 0.0);
         focus = rollerCenter.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 0.1, 0.0);
         authoredRoll = 0.0F;
      } else if (age < 380.0F) {
         position = rollerCenter.add(basis.forward().scale(0.35)).add(basis.right().scale(-0.25)).add(0.0, 11.3, 0.0);
         focus = rollerCenter.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 0.1, 0.0);
         authoredRoll = 0.0F;
      } else if (age < 420.0F) {
         float p = smoothStep(progress(age, 380.0F, 420.0F));
         Vec3 rollerFocus = rollerCenter.add(0.0, 0.0, 0.0);
         Vec3 playerFocus = feet.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 1.52, 0.0);
         focus = rollerFocus.lerp(playerFocus, Mth.clamp(0.18, 0.0, 1.0));
         position = focus.add(basis.forward().scale(lerp(7.2, 9.2, (double)p)))
            .add(basis.right().scale(4.4))
            .add(0.0, lerp(3.8, 4.8, (double)p), 0.0);
         authoredRoll = 0.0F;
      } else {
         float p = smoothStep(progress(age, 420.0F, 460.0F));
         focus = rollerCenter.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 0.55, 0.0);
         position = focus.add(basis.forward().scale(lerp(20.0, 24.0, (double)p)))
            .add(basis.right().scale(8.0))
            .add(0.0, lerp(10.0, 12.0, (double)p), 0.0);
         authoredRoll = 0.0F;
      }

      if (!(age >= 180.0F) || !(age < 230.0F)) {
         closeupSmoothedHeadOffset = null;
         closeupSmoothedForward = null;
         closeupAnchorActive = false;
      }

      if (!(age >= 260.0F) || !(age < 350.0F)) {
         combatSmoothedFaceOffset = null;
      }

      float[] angles = lookAt(position, focus, playerYaw);
      TheWorldRoadRollerCutsceneCamera.CameraTransform transform = new TheWorldRoadRollerCutsceneCamera.CameraTransform(
         position, angles[0], angles[1], authoredRoll
      );
      return withImpactShake(transform, age, basis);
   }

   private static Vec3 groundTrackPosition(Vec3 feet, TheWorldRoadRollerCutsceneCamera.Basis basis) {
      double baseY = Double.isNaN(groundTrackBaseY) ? feet.y : groundTrackBaseY;
      return new Vec3(feet.x, baseY, feet.z)
         .add(basis.forward().scale(3.1))
         .add(basis.right().scale(1.7))
         .add(0.0, 1.25, 0.0);
   }

   private static Vec3 groundTrackFocus(Vec3 feet, TheWorldRoadRollerCutsceneCamera.Basis basis) {
      return feet.add(basis.forward().scale(0.0)).add(basis.right().scale(0.0)).add(0.0, 1.15, 0.0);
   }

   private static Vec3 combatFaceCenter(Vec3 feet) {
      Vec3 fallback = new Vec3(0.0, 1.52, 0.0);
      Vec3 targetOffset = fallback;
      if (Minecraft.getInstance().player != null) {
         RoadRollerFaceAnchor.Anchor anchor = RoadRollerFaceAnchor.getFresh(Minecraft.getInstance().player);
         if (anchor != null && anchor.centerOffset() != null) {
            Vec3 candidate = anchor.centerOffset();
            double maxDistance = Math.max(0.1, 2.8);
            if (Double.isFinite(candidate.x)
               && Double.isFinite(candidate.y)
               && Double.isFinite(candidate.z)
               && candidate.lengthSqr() <= maxDistance * maxDistance) {
               targetOffset = candidate;
            }
         }
      }

      if (combatSmoothedFaceOffset == null) {
         combatSmoothedFaceOffset = targetOffset;
      } else {
         Vec3 delta = targetOffset.subtract(combatSmoothedFaceOffset);
         double smoothing = Mth.clamp(0.48, 0.0, 1.0);
         Vec3 step = delta.scale(smoothing);
         double maxStep = Math.max(0.0, 0.18);
         if (maxStep > 0.0 && step.lengthSqr() > maxStep * maxStep) {
            step = step.normalize().scale(maxStep);
         }

         combatSmoothedFaceOffset = combatSmoothedFaceOffset.add(step);
      }

      return feet.add(combatSmoothedFaceOffset);
   }

   private static TheWorldRoadRollerCutsceneCamera.CameraTransform withImpactShake(
      TheWorldRoadRollerCutsceneCamera.CameraTransform base, float age, TheWorldRoadRollerCutsceneCamera.Basis basis
   ) {
      double positionStrength = 0.0;
      float angleStrength = 0.0F;
      if (age >= 250.0F && age < 260.0F) {
         float p = 1.0F - smoothStep(progress(age, 250.0F, 260.0F));
         positionStrength = Math.max(positionStrength, 0.21 * (double)p);
         angleStrength = Math.max(angleStrength, 2.8F * p);
      }

      if (age >= 260.0F && age < 310.0F) {
         float fadeTicks = Math.max(1.0F, 4.0F);
         float fadeIn = smoothStep(progress(age, 260.0F, 260.0F + fadeTicks));
         float fadeOut = 1.0F - smoothStep(progress(age, 310.0F - fadeTicks, 310.0F));
         float p = Mth.clamp(Math.min(fadeIn, fadeOut), 0.0F, 1.0F);
         positionStrength = Math.max(positionStrength, 0.018 * (double)p);
         angleStrength = Math.max(angleStrength, 0.24F * p);
      }

      float finalStart = 342.0F;
      if (age >= finalStart && age < 350.0F) {
         float p = smoothStep(progress(age, finalStart, 350.0F));
         positionStrength = 0.12 * (double)p;
         angleStrength = 1.85F * p;
      }

      if (age >= 360.0F && age < 380.0F) {
         float p = 1.0F - smoothStep(progress(age, 360.0F, 380.0F));
         positionStrength = Math.max(positionStrength, 0.1 * (double)p);
         angleStrength = Math.max(angleStrength, 1.55F * p);
      }

      if (age >= 420.0F && age < 434.0F) {
         float p = 1.0F - smoothStep(progress(age, 420.0F, 434.0F));
         positionStrength = Math.max(positionStrength, 0.18 * (double)p);
         angleStrength = Math.max(angleStrength, 2.35F * p);
      }

      if (positionStrength <= 1.0E-6 && angleStrength <= 1.0E-6F) {
         return base;
      } else {
         double t = (double)age;
         Vec3 offset = basis.right()
            .scale(Math.sin(t * 1.87) * positionStrength)
            .add(0.0, Math.sin(t * 2.23 + 0.55) * positionStrength, 0.0)
            .add(basis.forward().scale(Math.sin(t * 1.43 + 1.15) * positionStrength * 0.55));
         return new TheWorldRoadRollerCutsceneCamera.CameraTransform(
            base.position().add(offset),
            base.yaw() + (float)Math.sin(t * 1.71) * angleStrength,
            base.pitch() + (float)Math.sin(t * 2.09 + 0.4) * angleStrength * 0.7F,
            base.roll() + (float)Math.sin(t * 1.31 + 1.0) * angleStrength * 0.55F
         );
      }
   }

   private static double cinematicFov(float age) {
      if (age < 120.0F) {
         float p = smoothStep(progress(age, 0.0F, 120.0F));
         return lerp(72.0, 64.0, (double)p);
      } else if (age < 180.0F) {
         float p = smoothStep(progress(age, 120.0F, 180.0F));
         return lerp(64.0, 52.0, (double)p);
      } else if (age < 230.0F) {
         float p = smoothStep(progress(age, 180.0F, 230.0F));
         return lerp(48.0, 44.0, (double)p);
      } else if (age < 260.0F) {
         return 76.0;
      } else if (age < 310.0F) {
         float p = smoothStep(progress(age, 260.0F, 310.0F));
         return lerp(74.0, 70.0, (double)p);
      } else if (age < 350.0F) {
         float rawP = progress(age, 310.0F, 350.0F);
         float mid = Mth.clamp(0.42F, 0.1F, 0.9F);
         if (rawP < mid) {
            float q = smoothStep(Mth.clamp(rawP / mid, 0.0F, 1.0F));
            return lerp(70.0, 82.0, (double)q);
         } else {
            float q = smoothStep(Mth.clamp((rawP - mid) / (1.0F - mid), 0.0F, 1.0F));
            return lerp(82.0, 90.0, (double)q);
         }
      } else if (age < 360.0F) {
         float p = smoothStep(progress(age, 350.0F, 360.0F));
         return lerp(79.0, 79.0, (double)p);
      } else if (age < 380.0F) {
         return 79.0;
      } else if (age < 420.0F) {
         return 82.0;
      } else {
         float p = smoothStep(progress(age, 420.0F, 460.0F));
         return lerp(108.0, 102.0, (double)p);
      }
   }

   private static Vec3 liveReturnPosition(Minecraft minecraft, ComputeCameraAngles event) {
      Vec3 live = event.getCamera().getPosition();
      if (minecraft != null && minecraft.player != null) {
         if (CombatShoulderCamera.shouldUseShoulderCamera(minecraft)) {
            Vec3 shoulder = CombatShoulderCamera.computeCameraTargetForView(minecraft, event.getYaw(), event.getPitch(), (float)event.getPartialTick());
            if (shoulder != null) {
               return shoulder;
            }
         }

         return live;
      } else {
         return live;
      }
   }

   private static TheWorldRoadRollerCutsceneCamera.Basis basis(float yawDegrees) {
      Vec3 forward = TheWorldRoadRollerMotion.forwardFromYaw(yawDegrees);
      if (forward.lengthSqr() < 1.0E-8) {
         forward = new Vec3(0.0, 0.0, 1.0);
      } else {
         forward = forward.normalize();
      }

      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      return new TheWorldRoadRollerCutsceneCamera.Basis(forward, right);
   }

   private static Vec3 rotateAroundAxis(Vec3 value, Vec3 axis, float degrees) {
      if (value == null) {
         return Vec3.ZERO;
      } else if (axis != null && !(axis.lengthSqr() < 1.0E-8) && !(Math.abs(degrees) < 1.0E-5F)) {
         Vec3 n = axis.normalize();
         double radians = (double)(degrees * 0.017453292F);
         double cos = Math.cos(radians);
         double sin = Math.sin(radians);
         return value.scale(cos).add(n.cross(value).scale(sin)).add(n.scale(n.dot(value) * (1.0 - cos)));
      } else {
         return value;
      }
   }

   private static Vec3 safeDirection(Vec3 value, Vec3 fallback) {
      if (value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z) && value.lengthSqr() > 1.0E-8) {
         return value.normalize();
      } else {
         return fallback != null && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(0.0, 0.0, 1.0);
      }
   }

   private static float[] lookAt(Vec3 from, Vec3 to, float fallbackYaw) {
      Vec3 direction = to.subtract(from);
      if (direction.lengthSqr() < 1.0E-8) {
         return new float[]{fallbackYaw, 0.0F};
      } else {
         direction = direction.normalize();
         double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
         return new float[]{
            (float)(Mth.atan2(-direction.x, direction.z) * 57.2957763671875),
            (float)(Mth.atan2(-direction.y, horizontal) * 57.2957763671875)
         };
      }
   }

   private static void apply(ComputeCameraAngles event, TheWorldRoadRollerCutsceneCamera.CameraTransform transform) {
      lastAppliedPosition = transform.position();
      setCameraPosition(event.getCamera(), transform.position());
      event.setYaw(transform.yaw());
      event.setPitch(transform.pitch());
      event.setRoll(transform.roll());
   }

   private static void setCameraPosition(Camera camera, Vec3 position) {
      if (camera != null && position != null && camera instanceof CameraPositionInvoker invoker) {
         invoker.jojo$setPosition(position);
      }
   }

   private static float progress(float value, float start, float end) {
      return end <= start ? 1.0F : Mth.clamp((value - start) / (end - start), 0.0F, 1.0F);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static double lerp(double start, double end, double t) {
      return start + (end - start) * t;
   }

   private static record Basis(Vec3 forward, Vec3 right) {
   }

   private static record CameraTransform(Vec3 position, float yaw, float pitch, float roll) {
   }
}
