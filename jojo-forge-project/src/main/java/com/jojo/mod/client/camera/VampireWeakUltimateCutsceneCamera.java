package com.jojo.mod.client.camera;

import com.jojo.mod.client.effect.VampireWeakUltimateClientEffects;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import com.jojo.mod.vampire.config.VampireWeakUltimateTuning;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireWeakUltimateCutsceneCamera {
   private static CameraType previousCameraType;
   private static Vec3 introPosition;
   private static float introYaw;
   private static float introPitch;
   private static Vec3 lastAppliedPosition;
   private static boolean active;

   private VampireWeakUltimateCutsceneCamera() {
   }

   public static boolean isActive() {
      return active;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onCameraAnglesEarly(ComputeCameraAngles event) {
      if (active) {
         VampireWeakUltimateClientEffects.CinematicView view = VampireWeakUltimateClientEffects.getLocalCinematicView((float)event.getPartialTick());
         if (view == null || view.age() >= 420.0F) {
            stop(Minecraft.getInstance());
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         VampireWeakUltimateClientEffects.CinematicView view = VampireWeakUltimateClientEffects.getLocalCinematicView((float)event.getPartialTick());
         if (view != null && !(view.age() >= 420.0F)) {
            if (!active) {
               start(minecraft, event);
            }

            keepRealPlayerCamera(minecraft);
            updateCamera(minecraft, event, view);
         } else {
            stop(minecraft);
         }
      } else {
         stop(minecraft);
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
   }

   private static void start(Minecraft minecraft, ComputeCameraAngles event) {
      previousCameraType = minecraft.options.getCameraType();
      introPosition = event.getCamera().getPosition();
      introYaw = event.getYaw();
      introPitch = event.getPitch();
      lastAppliedPosition = introPosition;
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

   private static void updateCamera(Minecraft minecraft, ComputeCameraAngles event, VampireWeakUltimateClientEffects.CinematicView view) {
      float age = view.age();
      float partialTick = (float)event.getPartialTick();
      float liveYaw = event.getYaw();
      float livePitch = event.getPitch();
      Vec3 livePosition = CombatShoulderCamera.computeCameraTargetForView(minecraft, liveYaw, livePitch, partialTick);
      if (livePosition == null) {
         livePosition = event.getCamera().getPosition();
      }

      VampireWeakUltimateCutsceneCamera.CameraTransform cinematic = buildPhaseShot(minecraft, view, partialTick);
      double introBlendTicks = VampireWeakUltimateCameraConfig.values().introBlendTicks();
      if (introBlendTicks > 0.0 && (double)age < introBlendTicks && introPosition != null) {
         float progress = smoothStep((float)((double)age / introBlendTicks));
         cinematic = new VampireWeakUltimateCutsceneCamera.CameraTransform(
            introPosition.lerp(cinematic.position, (double)progress),
            Mth.rotLerp(progress, introYaw, cinematic.yaw),
            Mth.lerp(progress, introPitch, cinematic.pitch)
         );
      }

      if (age >= 400.0F) {
         float progress = smoothStep((age - 400.0F) / Math.max(1.0F, 20.0F));
         cinematic = new VampireWeakUltimateCutsceneCamera.CameraTransform(
            cinematic.position.lerp(livePosition, (double)progress),
            Mth.rotLerp(progress, cinematic.yaw, liveYaw),
            Mth.lerp(progress, cinematic.pitch, livePitch)
         );
      } else {
         cinematic = withImpactShake(cinematic, view);
      }

      applyCameraTransform(event, cinematic);
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform buildPhaseShot(
      Minecraft minecraft, VampireWeakUltimateClientEffects.CinematicView view, float partialTick
   ) {
      float age = view.age();
      VampireWeakUltimateCameraConfig.Values config = VampireWeakUltimateCameraConfig.values();
      if (age < 25.0F) {
         return buildHeadShot(minecraft, view, partialTick, config.cut1(), config.cut1().orbitDegrees());
      } else if (age < 30.0F) {
         float p = phaseProgress(age, 25.0F, 30.0F);
         return blend(
            buildHeadShot(minecraft, view, partialTick, config.cut1(), config.cut1().orbitDegrees()),
            buildBodyShot(minecraft, view, partialTick, config.cut2(), config.cut2().orbitDegrees()),
            p
         );
      } else if (age < 153.4F) {
         return buildBodyShot(minecraft, view, partialTick, config.cut2(), config.cut2().orbitDegrees());
      } else if (age < 160.0F) {
         float p = phaseProgress(age, 153.4F, 160.0F);
         return buildBodyTransition(minecraft, view, partialTick, config.cut2(), config.cut3(), p, false);
      } else if (age < 220.0F) {
         return buildBodyShot(minecraft, view, partialTick, config.cut3(), config.cut3().orbitDegrees());
      } else if (age < 241.6F) {
         float p = phaseProgress(age, 220.0F, 241.6F);
         return buildBodyTransition(minecraft, view, partialTick, config.cut3(), config.cut4(), p, true);
      } else if (age < 280.0F) {
         return buildBodyShot(minecraft, view, partialTick, config.cut4(), config.cut4().orbitDegrees());
      } else if (age < 284.0F) {
         float p = phaseProgress(age, 280.0F, 284.0F);
         return blend(
            buildBodyShot(minecraft, view, partialTick, config.cut4(), config.cut4().orbitDegrees()),
            buildHeadShot(minecraft, view, partialTick, config.cut5(), config.cut5().orbitDegrees()),
            p
         );
      } else if (age < 303.4F) {
         return buildHeadShot(minecraft, view, partialTick, config.cut5(), config.cut5().orbitDegrees());
      } else if (age < 307.6F) {
         float p = phaseProgress(age, 303.4F, 307.6F);
         double orbit = lerpDouble(p, config.cut5().orbitDegrees(), config.cut6().orbitDegrees() + 360.0);
         VampireWeakUltimateCameraConfig.HeadShot blended = new VampireWeakUltimateCameraConfig.HeadShot(
            orbit,
            lerpDouble(p, config.cut5().distance(), config.cut6().distance()),
            lerpDouble(p, config.cut5().height(), config.cut6().height()),
            lerpDouble(p, config.cut5().lookAhead(), config.cut6().lookAhead()),
            lerpDouble(p, config.cut5().lookHeightOffset(), config.cut6().lookHeightOffset())
         );
         return buildHeadShot(minecraft, view, partialTick, blended, orbit);
      } else if (age < 320.0F) {
         return buildHeadShot(minecraft, view, partialTick, config.cut6(), config.cut6().orbitDegrees());
      } else if (age < 335.0F) {
         float p = phaseProgress(age, 320.0F, 335.0F);
         return blend(
            buildHeadShot(minecraft, view, partialTick, config.cut6(), config.cut6().orbitDegrees()),
            buildCut7TorsoPositionShot(minecraft, view, partialTick, config.cut7()),
            p
         );
      } else {
         return buildCut7TorsoPositionShot(minecraft, view, partialTick, config.cut7());
      }
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform buildHeadShot(
      Minecraft minecraft,
      VampireWeakUltimateClientEffects.CinematicView view,
      float partialTick,
      VampireWeakUltimateCameraConfig.HeadShot config,
      double orbitDegrees
   ) {
      Entity caster = view.caster();
      Entity target = view.target();
      Vec3 casterFeet = interpolatedPosition(caster, partialTick);
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 forward = horizontalDirection(casterFeet, targetFeet);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 head = casterFeet.add(up.scale(Math.max(1.45, (double)caster.getBbHeight() * 0.91)));
      Vec3 headForward = forward;
      Vec3 headRight = right;
      Vec3 headUp = up;
      if (caster instanceof Player player) {
         VampireLaserHeadAnchor.HeadAnchor anchor = VampireLaserHeadAnchor.getFresh(player);
         if (anchor != null && anchor.center() != null && anchor.forward() != null && anchor.right() != null && anchor.up() != null) {
            head = anchor.center();
            headForward = anchor.forward().normalize();
            headRight = anchor.right().normalize();
            headUp = anchor.up().normalize();
         }
      }

      Vec3 desired = head.add(orbitOffset(headForward, headRight, orbitDegrees, config.distance())).add(headUp.scale(config.height()));
      Vec3 lookTarget = head.add(headForward.scale(config.lookAhead())).add(headUp.scale(config.lookHeightOffset()));
      return clippedLookAt(minecraft, caster, desired, lookTarget, caster.getYRot());
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform buildBodyShot(
      Minecraft minecraft,
      VampireWeakUltimateClientEffects.CinematicView view,
      float partialTick,
      VampireWeakUltimateCameraConfig.BodyShot config,
      double orbitDegrees
   ) {
      Entity caster = view.caster();
      Entity target = view.target();
      Vec3 casterFeet = interpolatedPosition(caster, partialTick);
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 forward = horizontalDirection(casterFeet, targetFeet);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 center = casterFeet.lerp(targetFeet, config.focusCasterTargetBlend());
      Vec3 lookTarget = center.add(up.scale(config.focusHeight()));
      Vec3 desired = center.add(orbitOffset(forward, right, orbitDegrees, config.distance())).add(up.scale(config.cameraHeight()));
      return clippedLookAt(minecraft, caster, desired, lookTarget, caster.getYRot());
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform buildCut7TorsoPositionShot(
      Minecraft minecraft, VampireWeakUltimateClientEffects.CinematicView view, float partialTick, VampireWeakUltimateCameraConfig.TorsoPositionShot config
   ) {
      Entity caster = view.caster();
      Entity target = view.target();
      Vec3 casterFeet = interpolatedPosition(caster, partialTick);
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 forward = horizontalDirection(casterFeet, targetFeet);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 bodyCenter = casterFeet.add(0.0, 0.92, 0.0);
      if (caster instanceof Player player) {
         VampireFreezerHandAnchor.BodyTransform animatedBody = VampireFreezerHandAnchor.getFreshBodyTransform(player);
         if (animatedBody != null && animatedBody.surfaceCenter() != null) {
            bodyCenter = animatedBody.surfaceCenter();
         }
      }

      Vec3 desired = bodyCenter.add(orbitOffset(forward, right, config.orbitDegrees(), config.distance()))
         .add(worldUp.scale(config.cameraHeight()));
      Vec3 lookTarget = bodyCenter.add(worldUp.scale(config.focusHeight()));
      return clippedLookAt(minecraft, caster, desired, lookTarget, caster.getYRot());
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform buildBodyTransition(
      Minecraft minecraft,
      VampireWeakUltimateClientEffects.CinematicView view,
      float partialTick,
      VampireWeakUltimateCameraConfig.BodyShot from,
      VampireWeakUltimateCameraConfig.BodyShot to,
      float progress,
      boolean preserveUnwrappedOrbit
   ) {
      float p = smoothStep(progress);
      double startOrbit = from.orbitDegrees();
      double endOrbit = to.orbitDegrees();
      if (!preserveUnwrappedOrbit) {
         endOrbit = startOrbit + (double)Mth.wrapDegrees((float)(endOrbit - startOrbit));
      }

      double orbit = lerpDouble(p, startOrbit, endOrbit);
      VampireWeakUltimateCameraConfig.BodyShot blended = new VampireWeakUltimateCameraConfig.BodyShot(
         orbit,
         lerpDouble(p, from.distance(), to.distance()),
         lerpDouble(p, from.cameraHeight(), to.cameraHeight()),
         lerpDouble(p, from.focusCasterTargetBlend(), to.focusCasterTargetBlend()),
         lerpDouble(p, from.focusHeight(), to.focusHeight())
      );
      return buildBodyShot(minecraft, view, partialTick, blended, orbit);
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform withImpactShake(
      VampireWeakUltimateCutsceneCamera.CameraTransform base, VampireWeakUltimateClientEffects.CinematicView view
   ) {
      float age = view.age();
      VampireWeakUltimateCameraConfig.Shake config = VampireWeakUltimateCameraConfig.values().shake();
      float strength = 0.0F;

      for (int tick : view.punchSchedule()) {
         strength = Math.max(strength, impactEnvelope(age, (float)tick, 2.6F) * (float)config.barrageHit());
      }

      for (int tick : VampireWeakUltimateTuning.majorHitTicks()) {
         strength = Math.max(strength, impactEnvelope(age, (float)tick, 4.0F) * (float)config.majorHit());
      }

      strength = Math.max(strength, impactEnvelope(age, 53.0F, 5.0F) * (float)config.iceShatter());
      strength = Math.max(strength, impactEnvelope(age, 345.0F, 7.0F) * (float)config.iceShatter());
      if (strength <= 0.001F) {
         return base;
      } else {
         float phase = age * 4.18F + (float)(view.seed() & 255L) * 0.031F;
         return new VampireWeakUltimateCutsceneCamera.CameraTransform(
            base.position, base.yaw + Mth.sin(phase) * strength, base.pitch + Mth.cos(phase * 1.31F) * strength * 0.62F
         );
      }
   }

   private static float impactEnvelope(float age, float hitTick, float duration) {
      float since = age - hitTick;
      return !(since < -0.35F) && !(since > duration) ? 1.0F - smoothStep((since + 0.35F) / (duration + 0.35F)) : 0.0F;
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform clippedLookAt(
      Minecraft minecraft, Entity focusEntity, Vec3 desired, Vec3 lookTarget, float fallbackYaw
   ) {
      Vec3 safe = clipCamera(minecraft, focusEntity, lookTarget, desired);
      float[] rotation = lookAt(safe, lookTarget, fallbackYaw);
      return new VampireWeakUltimateCutsceneCamera.CameraTransform(safe, rotation[0], rotation[1]);
   }

   private static Vec3 clipCamera(Minecraft minecraft, Entity focusEntity, Vec3 lookTarget, Vec3 desiredPosition) {
      if (minecraft.level == null) {
         return desiredPosition;
      } else {
         BlockHitResult result = minecraft.level.clip(new ClipContext(lookTarget, desiredPosition, Block.VISUAL, Fluid.NONE, focusEntity));
         if (result.getType() == Type.MISS) {
            return desiredPosition;
         } else {
            Vec3 hit = result.getLocation();
            Vec3 towardActors = lookTarget.subtract(hit);
            return towardActors.lengthSqr() < 1.0E-7
               ? hit
               : hit.add(towardActors.normalize().scale(VampireWeakUltimateCameraConfig.values().wallPadding()));
         }
      }
   }

   private static VampireWeakUltimateCutsceneCamera.CameraTransform blend(
      VampireWeakUltimateCutsceneCamera.CameraTransform from, VampireWeakUltimateCutsceneCamera.CameraTransform to, float progress
   ) {
      float p = smoothStep(progress);
      return new VampireWeakUltimateCutsceneCamera.CameraTransform(
         from.position.lerp(to.position, (double)p), Mth.rotLerp(p, from.yaw, to.yaw), Mth.lerp(p, from.pitch, to.pitch)
      );
   }

   private static void applyCameraTransform(ComputeCameraAngles event, VampireWeakUltimateCutsceneCamera.CameraTransform transform) {
      lastAppliedPosition = transform.position;
      setCameraPosition(event.getCamera(), transform.position);
      event.setYaw(transform.yaw);
      event.setPitch(transform.pitch);
      event.setRoll(0.0F);
   }

   private static void setCameraPosition(Camera camera, Vec3 position) {
      if (camera != null && position != null && camera instanceof CameraPositionInvoker invoker) {
         invoker.jojo$setPosition(position);
      }
   }

   private static float[] lookAt(Vec3 cameraPosition, Vec3 targetPosition, float fallbackYaw) {
      Vec3 direction = targetPosition.subtract(cameraPosition);
      if (direction.lengthSqr() < 1.0E-8) {
         return new float[]{fallbackYaw, 0.0F};
      } else {
         direction = direction.normalize();
         double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
         float yaw = (float)(Mth.atan2(-direction.x, direction.z) * 57.2957763671875);
         float pitch = (float)(Mth.atan2(-direction.y, horizontal) * 57.2957763671875);
         return new float[]{yaw, pitch};
      }
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, entity.xo, entity.getX()),
         Mth.lerp((double)p, entity.yo, entity.getY()),
         Mth.lerp((double)p, entity.zo, entity.getZ())
      );
   }

   private static Vec3 horizontalDirection(Vec3 from, Vec3 to) {
      Vec3 direction = to.subtract(from).multiply(1.0, 0.0, 1.0);
      return direction.lengthSqr() < 1.0E-7 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
   }

   private static Vec3 orbitOffset(Vec3 forward, Vec3 right, double orbitDegrees, double distance) {
      double radians = orbitDegrees * 0.01745329238474369;
      return forward.scale(Math.cos(radians) * distance).add(right.scale(Math.sin(radians) * distance));
   }

   private static float phaseProgress(float age, float start, float end) {
      return Mth.clamp((age - start) / Math.max(0.001F, end - start), 0.0F, 1.0F);
   }

   private static double lerpDouble(float progress, double start, double end) {
      return start + (end - start) * (double)Mth.clamp(progress, 0.0F, 1.0F);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static record CameraTransform(Vec3 position, float yaw, float pitch) {
   }
}
