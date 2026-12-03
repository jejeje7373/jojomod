package com.jojo.mod.client.camera;

import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.effect.VampireFreezerPoseLockClientEffects;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
public final class VampireBloodsuckingCutsceneCamera {
   private static CameraType previousCameraType;
   private static Vec3 introReturnPosition;
   private static float introReturnYaw;
   private static float introReturnPitch;
   private static Vec3 fixedShotPosition;
   private static float fixedShotYaw;
   private static float fixedShotPitch;
   private static Vec3 lastAppliedPosition;
   private static boolean active;

   private VampireBloodsuckingCutsceneCamera() {
   }

   public static boolean isActive() {
      return active;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onCameraAnglesEarly(ComputeCameraAngles event) {
      if (active) {
         VampireBloodsuckingClientEffects.CinematicView view = VampireBloodsuckingClientEffects.getLocalCinematicView((float)event.getPartialTick());
         if (view == null || view.age() < 40.0F || view.age() >= 170.0F) {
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
         VampireBloodsuckingClientEffects.CinematicView view = VampireBloodsuckingClientEffects.getLocalCinematicView((float)event.getPartialTick());
         if (view != null && !(view.age() < 40.0F) && !(view.age() >= 170.0F)) {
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
      introReturnPosition = event.getCamera().getPosition();
      introReturnYaw = event.getYaw();
      introReturnPitch = event.getPitch();
      fixedShotPosition = null;
      fixedShotYaw = 0.0F;
      fixedShotPitch = 0.0F;
      lastAppliedPosition = introReturnPosition;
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
         introReturnPosition = null;
         fixedShotPosition = null;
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

   private static void updateCamera(Minecraft minecraft, ComputeCameraAngles event, VampireBloodsuckingClientEffects.CinematicView view) {
      Camera camera = event.getCamera();
      float age = view.age();
      float partialTick = (float)event.getPartialTick();
      float liveReturnYaw = event.getYaw();
      float liveReturnPitch = event.getPitch();
      Vec3 liveReturnPosition = CombatShoulderCamera.computeCameraTargetForView(minecraft, liveReturnYaw, liveReturnPitch, partialTick);
      if (liveReturnPosition == null) {
         liveReturnPosition = camera.getPosition();
      }

      if (fixedShotPosition == null || age < 50.0F) {
         VampireBloodsuckingCutsceneCamera.CameraTransform shot = buildFixedShot(minecraft, view, partialTick);
         fixedShotPosition = shot.position;
         fixedShotYaw = shot.yaw;
         fixedShotPitch = shot.pitch;
      }

      VampireBloodsuckingCutsceneCamera.CameraTransform fixed = new VampireBloodsuckingCutsceneCamera.CameraTransform(
         fixedShotPosition, fixedShotYaw, fixedShotPitch
      );
      if (age < 50.0F && introReturnPosition != null) {
         float raw = (age - 40.0F) / (float)Math.max(1, 10);
         float progress = smoothStep(raw);
         VampireBloodsuckingCutsceneCamera.CameraTransform transition = new VampireBloodsuckingCutsceneCamera.CameraTransform(
            introReturnPosition.lerp(fixed.position, (double)progress),
            Mth.rotLerp(progress, introReturnYaw, fixed.yaw),
            Mth.lerp(progress, introReturnPitch, fixed.pitch)
         );
         applyCameraTransform(event, withDamagePulseShake(transition, age));
      } else if (age < (float)VampireBloodsuckingClientEffects.CAMERA_RESTORE_START_TICK) {
         applyCameraTransform(event, withDamagePulseShake(fixed, age));
      } else {
         float raw = (age - (float)VampireBloodsuckingClientEffects.CAMERA_RESTORE_START_TICK)
            / (float)Math.max(1, 170 - VampireBloodsuckingClientEffects.CAMERA_RESTORE_START_TICK);
         float progress = smoothStep(raw);
         VampireBloodsuckingCutsceneCamera.CameraTransform freeCameraReturn = new VampireBloodsuckingCutsceneCamera.CameraTransform(
            fixed.position.lerp(liveReturnPosition, (double)progress),
            Mth.rotLerp(progress, fixed.yaw, liveReturnYaw),
            Mth.lerp(progress, fixed.pitch, liveReturnPitch)
         );
         applyCameraTransform(event, freeCameraReturn);
      }
   }

   private static VampireBloodsuckingCutsceneCamera.CameraTransform withDamagePulseShake(VampireBloodsuckingCutsceneCamera.CameraTransform base, float age) {
      float bestEnvelope = 0.0F;
      int pulseIndex = -1;

      for (int i = 0; i < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; i++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + i * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float since = age - pulseTick;
         if (!(since < -1.0F) && !(since > 6.0F)) {
            float normalized = Mth.clamp((since + 1.0F) / 7.0F, 0.0F, 1.0F);
            float envelope = 1.0F - smoothStep(normalized);
            if (envelope > bestEnvelope) {
               bestEnvelope = envelope;
               pulseIndex = i;
            }
         }
      }

      if (pulseIndex >= 0 && !(bestEnvelope <= 0.001F)) {
         float phase = (age - (float)BloodsuckingSkill.ABSORB_DAMAGE_START_TICK) * 3.65F + (float)pulseIndex * 1.87F;
         float yawOffset = Mth.sin(phase) * 0.68F * bestEnvelope;
         float pitchOffset = Mth.cos(phase * 1.31F) * 0.42F * bestEnvelope;
         return new VampireBloodsuckingCutsceneCamera.CameraTransform(base.position, base.yaw + yawOffset, base.pitch + pitchOffset);
      } else {
         return base;
      }
   }

   private static VampireBloodsuckingCutsceneCamera.CameraTransform buildFixedShot(
      Minecraft minecraft, VampireBloodsuckingClientEffects.CinematicView view, float partialTick
   ) {
      Entity caster = view.caster();
      Entity target = view.target();
      Vec3 casterFeet = interpolatedPosition(caster, partialTick);
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 targetBodyUp = new Vec3(0.0, 1.0, 0.0);
      float bodyYaw = caster instanceof LivingEntity living
         ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
         : Mth.rotLerp(partialTick, caster.yRotO, caster.getYRot());
      if (caster instanceof Player casterPlayer) {
         bodyYaw = VampireFreezerPoseLockClientEffects.getRenderYaw(casterPlayer, bodyYaw);
         VampireFreezerHandAnchor.HandTransform hand = VampireFreezerHandAnchor.getFreshRightHandTransform(casterPlayer);
         if (hand != null && hand.position() != null && hand.forward() != null && hand.right() != null && hand.up() != null) {
            Vec3 handForward = hand.forward().normalize();
            Vec3 handRight = hand.right().normalize();
            Vec3 handUp = hand.up().normalize();
            Vec3 targetForward = hand.targetForward().normalize();
            Vec3 targetUp = hand.targetUp().normalize();
            targetBodyUp = targetUp;
            double attachmentHeight = Math.max(0.38, (double)target.getBbHeight() * 0.7);
            Vec3 grip = hand.position().add(handForward.scale(0.0)).add(handRight.scale(0.0)).add(handUp.scale(0.0));
            double frontDepth = Math.max(0.1, (double)target.getBbWidth() * 0.48);
            targetFeet = grip.subtract(targetForward.scale(frontDepth)).subtract(targetUp.scale(attachmentHeight));
         }
      }

      Vec3 forward = horizontalDirection(bodyYaw);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 casterChest = casterFeet.add(up.scale(Math.max(1.05, (double)caster.getBbHeight() * 0.64)));
      Vec3 targetCenter = targetFeet.add(targetBodyUp.scale(Math.max(0.45, (double)target.getBbHeight() * 0.52)));
      double targetHeightExtra = Math.max(0.0, (double)target.getBbHeight() - 1.9);
      Vec3 desiredPosition = casterFeet.add(forward.scale(0.45 + targetHeightExtra * 0.45))
         .add(right.scale(-1.55 + targetHeightExtra * 0.15))
         .add(up.scale(0.25 + targetHeightExtra * 0.08));
      Vec3 lookTarget = casterChest.lerp(targetCenter, 0.48).add(right.scale(0.08)).add(up.scale(0.22));
      Vec3 safePosition = clipCamera(minecraft, caster, lookTarget, desiredPosition);
      float[] rotation = lookAt(safePosition, lookTarget, bodyYaw);
      return new VampireBloodsuckingCutsceneCamera.CameraTransform(safePosition, rotation[0], rotation[1]);
   }

   private static Vec3 clipCamera(Minecraft minecraft, Entity caster, Vec3 lookTarget, Vec3 desiredPosition) {
      if (minecraft.level == null) {
         return desiredPosition;
      } else {
         BlockHitResult result = minecraft.level.clip(new ClipContext(lookTarget, desiredPosition, Block.VISUAL, Fluid.NONE, caster));
         if (result.getType() == Type.MISS) {
            return desiredPosition;
         } else {
            Vec3 hit = result.getLocation();
            Vec3 towardActors = lookTarget.subtract(hit);
            return towardActors.lengthSqr() < 1.0E-6 ? hit : hit.add(towardActors.normalize().scale(0.12));
         }
      }
   }

   private static void applyCameraTransform(ComputeCameraAngles event, VampireBloodsuckingCutsceneCamera.CameraTransform transform) {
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

   private static Vec3 horizontalDirection(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 direction = new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      return direction.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static record CameraTransform(Vec3 position, float yaw, float pitch) {
   }
}
