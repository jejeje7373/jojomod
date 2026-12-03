package com.jojo.mod.client.camera;

import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct4VIntroCutsceneCamera {
   public static double CAMERA_FORWARD_OFFSET = 1.45;
   public static double CAMERA_RIGHT_OFFSET = 1.0;
   public static double CAMERA_UP_OFFSET = 1.62;
   public static double LOOK_FORWARD_OFFSET = 0.0;
   public static double LOOK_RIGHT_OFFSET = 0.2;
   public static double LOOK_UP_OFFSET = 1.42;
   public static double CAMERA_FOV = 100.0;
   public static int CAMERA_BLEND_OUT_TICKS = 6;
   public static double CAMERA_WALL_PADDING = 0.15;
   private static CameraType previousCameraType;
   private static Vec3 lastAppliedPosition;
   private static boolean active;

   private TuskAct4VIntroCutsceneCamera() {
   }

   public static boolean isActive() {
      return active;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onCameraAnglesEarly(ComputeCameraAngles event) {
      if (active && !shouldRun(Minecraft.getInstance(), (float)event.getPartialTick())) {
         stop(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      float partialTick = (float)event.getPartialTick();
      if (!shouldRun(minecraft, partialTick)) {
         stop(minecraft);
      } else {
         if (!active) {
            start(minecraft);
         }

         keepRealPlayerCamera(minecraft);
         LocalPlayer player = minecraft.player;
         float age = TuskAct4VTimeStopClientData.getActiveAge(partialTick);
         TuskAct4VIntroCutsceneCamera.CameraTransform shot = buildShot(minecraft, player, partialTick);
         int introTicks = Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS);
         int blendOutTicks = Math.max(1, Math.min(CAMERA_BLEND_OUT_TICKS, introTicks));
         float blendOutStart = (float)(introTicks - blendOutTicks);
         if (age > blendOutStart) {
            float progress = smoothStep((age - blendOutStart) / (float)blendOutTicks);
            float liveYaw = event.getYaw();
            float livePitch = event.getPitch();
            Vec3 livePosition = CombatShoulderCamera.computeCameraTargetForView(minecraft, liveYaw, livePitch, partialTick);
            if (livePosition == null) {
               livePosition = event.getCamera().getPosition();
            }

            shot = new TuskAct4VIntroCutsceneCamera.CameraTransform(
               shot.position.lerp(livePosition, (double)progress),
               Mth.rotLerp(progress, shot.yaw, liveYaw),
               Mth.lerp(progress, shot.pitch, livePitch)
            );
         }

         apply(event, shot);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      if (event.usedConfiguredFov()) {
         Minecraft minecraft = Minecraft.getInstance();
         float partialTick = (float)event.getPartialTick();
         if (shouldRun(minecraft, partialTick)) {
            double cutsceneFov = Math.max(1.0, CAMERA_FOV);
            float age = TuskAct4VTimeStopClientData.getActiveAge(partialTick);
            int introTicks = Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS);
            int blendOutTicks = Math.max(1, Math.min(CAMERA_BLEND_OUT_TICKS, introTicks));
            float blendOutStart = (float)(introTicks - blendOutTicks);
            if (age > blendOutStart) {
               float progress = smoothStep((age - blendOutStart) / (float)blendOutTicks);
               cutsceneFov = Mth.lerp((double)progress, cutsceneFov, event.getFOV());
            }

            event.setFOV(cutsceneFov);
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
   }

   private static boolean shouldRun(Minecraft minecraft, float partialTick) {
      return minecraft != null
         && minecraft.level != null
         && minecraft.player != null
         && TuskAct4VTimeStopClientData.isLocalOwner()
         && TuskAct4VTimeStopClientData.getActiveAge(partialTick) < (float)Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS);
   }

   private static void start(Minecraft minecraft) {
      previousCameraType = minecraft.options.getCameraType();
      lastAppliedPosition = null;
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

   private static TuskAct4VIntroCutsceneCamera.CameraTransform buildShot(Minecraft minecraft, LocalPlayer player, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      Vec3 feet = new Vec3(
         Mth.lerp((double)p, player.xOld, player.getX()),
         Mth.lerp((double)p, player.yOld, player.getY()),
         Mth.lerp((double)p, player.zOld, player.getZ())
      );
      float bodyYaw = Mth.rotLerp(p, player.yBodyRotO, player.yBodyRot);
      float yawRadians = bodyYaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      if (forward.lengthSqr() < 1.0E-8) {
         forward = new Vec3(0.0, 0.0, 1.0);
      } else {
         forward = forward.normalize();
      }

      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      Vec3 desiredPosition = feet.add(forward.scale(CAMERA_FORWARD_OFFSET))
         .add(right.scale(CAMERA_RIGHT_OFFSET))
         .add(0.0, CAMERA_UP_OFFSET, 0.0);
      Vec3 lookTarget = feet.add(forward.scale(LOOK_FORWARD_OFFSET)).add(right.scale(LOOK_RIGHT_OFFSET)).add(0.0, LOOK_UP_OFFSET, 0.0);
      Vec3 safePosition = clipCamera(minecraft, player, lookTarget, desiredPosition);
      float[] angles = lookAt(safePosition, lookTarget, bodyYaw);
      return new TuskAct4VIntroCutsceneCamera.CameraTransform(safePosition, angles[0], angles[1]);
   }

   private static Vec3 clipCamera(Minecraft minecraft, LocalPlayer player, Vec3 lookTarget, Vec3 desiredPosition) {
      BlockHitResult result = minecraft.level.clip(new ClipContext(lookTarget, desiredPosition, Block.VISUAL, Fluid.NONE, player));
      if (result.getType() == Type.MISS) {
         return desiredPosition;
      } else {
         Vec3 hit = result.getLocation();
         Vec3 inward = lookTarget.subtract(hit);
         return inward.lengthSqr() < 1.0E-8 ? hit : hit.add(inward.normalize().scale(Math.max(0.0, CAMERA_WALL_PADDING)));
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

   private static void apply(ComputeCameraAngles event, TuskAct4VIntroCutsceneCamera.CameraTransform transform) {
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

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static record CameraTransform(Vec3 position, float yaw, float pitch) {
   }
}
