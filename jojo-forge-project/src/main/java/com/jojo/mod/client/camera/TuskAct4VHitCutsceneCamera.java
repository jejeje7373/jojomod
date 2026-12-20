package com.jojo.mod.client.camera;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskLoveTrainRaysVfx;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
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
public final class TuskAct4VHitCutsceneCamera {
   public static double EMERGENCE_FRONT = 4.0;
   public static double EMERGENCE_LEFT = 3.0;
   public static double EMERGENCE_UP = 2.25;
   public static double ORBIT_START_DISTANCE = 3.25;
   public static double ORBIT_END_DISTANCE = 3.85;
   public static double ORBIT_START_HEIGHT = 1.1;
   public static double ORBIT_END_HEIGHT = 1.65;
   public static double ORBIT_TOTAL_DEGREES = 360.0;
   public static double PLAYER_SHOT_FORWARD = -0.85;
   public static double PLAYER_SHOT_RIGHT = 0.52;
   public static double PLAYER_SHOT_UP = 1.52;
   public static double PLAYER_SHOT_FOCUS_UP = 1.38;
   public static double SKY_HEIGHT = 1.65;
   public static double SKY_LOOK_FORWARD = 0.85;
   public static double SKY_LOOK_UP = 2.25;
   public static double EMERGENCE_FOV = 56.0;
   public static double ORBIT_START_FOV = 80.0;
   public static double ORBIT_END_FOV = 80.0;
   public static double PLAYER_SHOT_FOV = 52.0;
   public static double SKY_FOV = 38.0;
   public static double PRE_VFX_POSITION_SHAKE = 0.0;
   public static double FULL_POSITION_SHAKE = 0.11;
   public static float PRE_VFX_ANGLE_SHAKE = 0.0F;
   public static float FULL_ANGLE_SHAKE = 2.3F;
   public static float ORBIT_END_SHAKE_MULTIPLIER = 0.1F;
   private static CameraType previousCameraType;
   private static Vec3 lastAppliedPosition;
   private static boolean active;

   private TuskAct4VHitCutsceneCamera() {
   }

   public static boolean isActive() {
      return active;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onCameraAnglesEarly(ComputeCameraAngles event) {
      if (active && TuskAct4VHitClientState.getLocalCinematicView((float)event.getPartialTick()) == null) {
         stop(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      TuskAct4VHitClientState.CinematicView view = TuskAct4VHitClientState.getLocalCinematicView((float)event.getPartialTick());
      Minecraft minecraft = Minecraft.getInstance();
      if (view == null) {
         stop(minecraft);
      } else {
         if (!active) {
            start(minecraft);
         }

         keepRealPlayerCamera(minecraft);
         TuskAct4VHitCutsceneCamera.CameraTransform transform = buildShot(minecraft, view, (float)event.getPartialTick());
         apply(event, transform);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      if (event.usedConfiguredFov()) {
         TuskAct4VHitClientState.CinematicView view = TuskAct4VHitClientState.getLocalCinematicView((float)event.getPartialTick());
         if (view != null) {
            event.setFOV(Math.max(1.0, cinematicFov(view.age())));
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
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

   private static float orbitDistanceShakeMultiplier(float age, double focusDistance) {
      if (!(age < (float)TuskAct4VHitClientState.VFX_START_TICK) && !(age >= (float)TuskAct4VHitClientState.PLAYER_SHOT_START_TICK)) {
         double startDistance = Math.hypot(ORBIT_START_DISTANCE, ORBIT_START_HEIGHT);
         double endDistance = Math.hypot(ORBIT_END_DISTANCE, ORBIT_END_HEIGHT);
         double span = endDistance - startDistance;
         if (Math.abs(span) <= 1.0E-6) {
            return 1.0F;
         } else {
            float distanceProgress = Mth.clamp((float)((focusDistance - startDistance) / span), 0.0F, 1.0F);
            float eased = smoothStep(distanceProgress);
            return Mth.lerp(eased, 1.0F, Mth.clamp(ORBIT_END_SHAKE_MULTIPLIER, 0.0F, 1.0F));
         }
      } else {
         return 1.0F;
      }
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, entity.xOld, entity.getX()),
         Mth.lerp((double)p, entity.yOld, entity.getY()),
         Mth.lerp((double)p, entity.zOld, entity.getZ())
      );
   }

   private static Vec3 horizontalForward(LivingEntity entity) {
      return horizontalForward(entity.getYRot());
   }

   private static Vec3 horizontalForward(float yaw) {
      float radians = yaw * 0.017453292F;
      return new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
   }

   private static Vec3 horizontalUnit(Vec3 value, Vec3 fallback) {
      Vec3 horizontal = value.multiply(1.0, 0.0, 1.0);
      if (horizontal.lengthSqr() <= 1.0E-8) {
         horizontal = fallback.multiply(1.0, 0.0, 1.0);
      }

      return horizontal.lengthSqr() <= 1.0E-8 ? new Vec3(0.0, 0.0, 1.0) : horizontal.normalize();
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

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void apply(ComputeCameraAngles event, TuskAct4VHitCutsceneCamera.CameraTransform transform) {
      lastAppliedPosition = transform.position;
      setCameraPosition(event.getCamera(), transform.position);
      event.setYaw(transform.yaw);
      event.setPitch(transform.pitch);
      event.setRoll(transform.roll);
   }

   private static void setCameraPosition(Camera camera, Vec3 position) {
      if (camera != null && position != null && camera instanceof CameraPositionInvoker invoker) {
         invoker.jojo$setPosition(position);
      }
   }

   private static TuskAct4VHitCutsceneCamera.CameraTransform buildShot(Minecraft var0, TuskAct4VHitClientState.CinematicView var1, float var2) {
      float var3 = var1.age();
      LivingEntity var4 = var1.owner();
      LivingEntity var5 = var1.victim();
      Vec3 var6 = interpolatedPosition(var4, var2);
      Vec3 var7 = interpolatedPosition(var5, var2);
      Vec3 var8 = var1.stand() == null ? var7.add(horizontalForward(var5).scale(2.0)) : interpolatedPosition(var1.stand(), var2);
      Vec3 var9 = var3 < (float)TuskAct4VHitClientState.VFX_START_TICK && var1.hole() != null
         ? interpolatedPosition(var1.hole(), var2)
         : (var3 < (float)TuskAct4VHitClientState.EMERGENCE_START_TICK
            ? var7.add(horizontalForward(var5).scale(TuskCombatHandler.ACT4_V_HIT_HOLE_FORWARD))
            : var8);
      Vec3 var10 = horizontalUnit(var7.subtract(var9), horizontalForward(var5).scale(-1.0));
      Vec3 var11 = new Vec3(var10.z, 0.0, -var10.x);
      Object var12 = var0 != null && var0.level != null ? var0.level : (var4 != null ? var4.level() : (var5 != null ? var5.level() : null));
      Object var13 = var4 != null ? var4 : (var5 != null ? var5 : var1.stand());
      Vec3 var14;
      Vec3 var15;
      float customRoll = 0.0F;
      float shatterTick = (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK;
      float snapTick = (float)TuskAct4VHitClientState.ENEMY_SNAP_TICK;
      double enemyEyeH = Math.max(0.95, (double)var5.getEyeHeight());
      Vec3 enemyFront = horizontalForward(var5);
      Vec3 enemyRight = new Vec3(-enemyFront.z, 0.0, enemyFront.x);
      Vec3 enemyCamEnd = var7.add(enemyFront.scale(3.35)).add(enemyRight.scale(-0.55)).add(0.0, enemyEyeH * 0.82, 0.0);
      Vec3 enemyFocus = var7.add(0.0, enemyEyeH * 0.86, 0.0);
      if (var3 < (float)TuskAct4VHitClientState.ENEMY_INTRO_TICKS) {
         // Shot -1 (0..20..48..74): Low-angle dolly zoom synced to DIO raising arms (0..19), snapping down + negative shockwave (19..27), frozen hold (27..48), and 3D golden glass dome shatter in front of camera (48..74)
         double camDist;
         double camHeightMul;
         double rightShift;
         if (var3 < snapTick - 1.0F) {
            float pRaise = smoothStep(var3 / Math.max(1.0F, snapTick - 1.0F));
            camDist = Mth.lerp((double)pRaise, 2.75, 2.32);
            camHeightMul = Mth.lerp((double)pRaise, 0.50, 0.56);
            rightShift = Mth.lerp((double)pRaise, -0.58, -0.46);
            customRoll = -1.6F * (1.0F - pRaise);
         } else if (var3 < snapTick + 7.0F) {
            // Exact arm-snap dolly zoom: camera pulls physically backward while FOV zooms tight!
            float pSnap = smoothStep((var3 - (snapTick - 1.0F)) / 8.0F);
            camDist = Mth.lerp((double)pSnap, 2.32, 3.05);
            camHeightMul = Mth.lerp((double)pSnap, 0.56, 0.64);
            rightShift = -0.46;
            customRoll = 1.1F * Mth.sin(pSnap * 3.1415927F);
         } else if (var3 < shatterTick) {
            float pHold = smoothStep((var3 - (snapTick + 7.0F)) / Math.max(1.0F, shatterTick - (snapTick + 7.0F)));
            camDist = Mth.lerp((double)pHold, 3.05, 2.45);
            camHeightMul = Mth.lerp((double)pHold, 0.64, 0.78);
            rightShift = Mth.lerp((double)pHold, -0.46, -0.44);
            customRoll = 0.0F;
         } else {
            float pShat = smoothStep((var3 - shatterTick) / Math.max(1.0F, (float)TuskAct4VHitClientState.ENEMY_INTRO_TICKS - shatterTick));
            camDist = Mth.lerp((double)pShat, 2.45, 3.35);
            camHeightMul = Mth.lerp((double)pShat, 0.78, 0.82);
            rightShift = Mth.lerp((double)pShat, -0.44, -0.55);
            customRoll = 0.0F;
         }
         Vec3 desired = var7.add(enemyFront.scale(camDist)).add(enemyRight.scale(rightShift)).add(0.0, enemyEyeH * camHeightMul, 0.0);
         var15 = enemyFocus;
         var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, desired, 0.72, null, 0.0);
      } else if (var3 < (float)TuskAct4VHitClientState.EMERGENCE_START_TICK) {
         Vec3 nailStart = TuskLoveTrainRaysVfx.computePrologueNailStart(var4, var9, var10, var2);
         Vec3 barrierPos = TuskLoveTrainRaysVfx.computePrologueBarrierTarget(var9, var10);
         Vec3 aimHoriz = horizontalUnit(barrierPos.subtract(var6), var10);
         Vec3 playerLeft = new Vec3(aimHoriz.z, 0.0, -aimHoriz.x);
         float playerIntroStart = (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK;
         float closeupArrive = (float)TuskAct4VHitClientState.PLAYER_CLOSEUP_ARRIVE_TICK;
         float fireTick = (float)TuskAct4VHitClientState.INTRO_FIRE_TICK;
         float impactTick = (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK;
         if (var3 < fireTick) {
            Vec3 camCloseStart = var6.add(aimHoriz.scale(1.92)).add(playerLeft.scale(0.48)).add(0.0, 1.00, 0.0);
            Vec3 camCloseEnd = var6.add(aimHoriz.scale(1.24)).add(playerLeft.scale(0.24)).add(0.0, 0.96, 0.0);
            Vec3 focusCloseStart = var6.add(0.0, 1.05, 0.0).lerp(nailStart, 0.24);
            Vec3 focusCloseEnd = var6.add(0.0, 1.01, 0.0).lerp(nailStart, 0.30);
            if (var3 < closeupArrive) {
               // Shot 0A-1 (74..92): Smooth sweeping camera glide across the battlefield from DIO into Johnny's dramatic front close-up
               float pTravel = smoothStep((var3 - playerIntroStart) / Math.max(1.0F, closeupArrive - playerIntroStart));
               double arcSin = Math.sin((double)pTravel * Math.PI);
               Vec3 desired = enemyCamEnd.lerp(camCloseStart, (double)pTravel).add(playerLeft.scale(arcSin * 1.15)).add(0.0, arcSin * 0.38, 0.0);
               float pFocus = smoothStep(Mth.clamp((pTravel - 0.06F) / 0.86F, 0.0F, 1.0F));
               var15 = enemyFocus.lerp(focusCloseStart, (double)pFocus);
               var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, desired, 0.72, null, 0.0);
               customRoll = Mth.lerp(pTravel, 0.0F, 2.2F) + (float)arcSin * 3.4F;
            } else {
               // Shot 0A-2 (92..136): Slow dramatic JoJo close-up zoom onto seated Johnny tilting his head down with fierce glowing eyes
               float pZoom = smoothStep((var3 - closeupArrive) / Math.max(1.0F, fireTick - closeupArrive));
               Vec3 desired = camCloseStart.lerp(camCloseEnd, (double)pZoom);
               var15 = focusCloseStart.lerp(focusCloseEnd, (double)pZoom);
               var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, desired, 0.65, null, 0.0);
               customRoll = Mth.lerp(pZoom, 2.2F, 0.35F);
            }
         } else if (var3 < impactTick) {
            // Shot 0B (18..36): Dynamic tracking shot gliding alongside the flying Golden Nail until it strikes the Golden Prison
            float p1 = smoothStep((var3 - fireTick) / Math.max(1.0F, impactTick - fireTick));
            Vec3 nailPos = TuskLoveTrainRaysVfx.computePrologueNailPos(nailStart, var9, var10, var3);
            Vec3 desired = nailPos.subtract(aimHoriz.scale(1.38)).add(playerLeft.scale(1.08 - 0.24 * (double)p1)).add(0.0, 0.34, 0.0);
            var15 = nailPos.lerp(barrierPos, 0.42);
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, desired, 0.72, null, 0.0);
            customRoll = -2.2F * smoothStep(Mth.clamp((var3 - fireTick) / 4.0F, 0.0F, 1.0F));
         } else {
            // Shot 0C (36..48): Low-angle frame watching the ground rotation hole expand in front of the Golden Prison
            float p2 = smoothStep((var3 - impactTick) / Math.max(1.0F, (float)TuskAct4VHitClientState.EMERGENCE_START_TICK - impactTick));
            Vec3 holeSide = var11;
            Vec3 camCStart = var9.subtract(var10.scale(2.15)).subtract(holeSide.scale(0.92)).add(0.0, 1.05, 0.0);
            Vec3 camCEnd = var9.subtract(var10.scale(1.92)).subtract(holeSide.scale(0.68)).add(0.0, 1.18, 0.0);
            Vec3 desired = camCStart.lerp(camCEnd, (double)p2);
            var15 = var9.add(var10.scale(0.22)).add(0.0, 0.34 + 0.14 * (double)p2, 0.0);
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, desired, 0.85, null, 0.0);
            customRoll = -1.6F * (1.0F - p2);
         }
      } else if (var3 < (float)TuskAct4VHitClientState.VFX_START_TICK) {
         float seqAge = var3 - (float)TuskAct4VHitClientState.EMERGENCE_START_TICK;
         double victimEyeHeight = Math.max(0.55, (double)var5.getEyeHeight());
         double victimWidth = Math.max(0.6, (double)var5.getBbWidth());
         var15 = TuskTimeStopHitClientSupport.computeEmergenceFocus(var8, var7, var9, seqAge, victimEyeHeight);
         if (seqAge < (float)(TuskAct4VHitClientState.STEP_IN_START_TICK - TuskAct4VHitClientState.EMERGENCE_START_TICK) && var15.y < var9.y + 0.25) {
            var15 = new Vec3(var15.x, var9.y + 0.25, var15.z);
         }

         Vec3 var16 = TuskTimeStopHitClientSupport.computeEmergenceCamPos(var8, var7, var9, var10, var11, seqAge, victimEyeHeight, victimWidth);
         if (seqAge < (float)(TuskAct4VHitClientState.STEP_IN_START_TICK - TuskAct4VHitClientState.EMERGENCE_START_TICK)) {
            double var17 = seqAge < 24.0F ? 0.72 : 1.05;
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, var16, var17, null, 0.0);
         } else if (seqAge < (float)(TuskAct4VHitClientState.NANI_START_TICK - TuskAct4VHitClientState.EMERGENCE_START_TICK)) {
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, var16, 0.95, null, 0.0);
         } else {
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, var16, 0.75, null, 0.0);
         }
         customRoll = TuskTimeStopHitClientSupport.computeEmergenceRoll(seqAge);
      } else if (var3 < (float)TuskAct4VHitClientState.PLAYER_SHOT_START_TICK) {
         float var27 = Mth.clamp(
            (var3 - (float)TuskAct4VHitClientState.VFX_START_TICK)
               / (float)(TuskAct4VHitClientState.PLAYER_SHOT_START_TICK - TuskAct4VHitClientState.VFX_START_TICK),
            0.0F,
            1.0F
         );
         float var30 = smoothStep(var27);
         double var18 = Math.toRadians(-90.0 - ORBIT_TOTAL_DEGREES * (double)var27 * (double)var27);
         double var20 = Mth.lerp((double)var30, ORBIT_START_DISTANCE, ORBIT_END_DISTANCE);
         double var22 = Mth.lerp((double)var30, ORBIT_START_HEIGHT, ORBIT_END_HEIGHT);
         var15 = var8.lerp(var7, 0.42).add(0.0, 1.05, 0.0);
         Vec3 var24 = var15.add(var10.scale(Math.cos(var18) * var20)).add(var11.scale(Math.sin(var18) * var20)).add(0.0, var22, 0.0);
         var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, var24, 1.35, null, 0.0);
         customRoll = TuskTimeStopHitClientSupport.computeEmergenceRoll(var3 - (float)TuskAct4VHitClientState.EMERGENCE_START_TICK);
      } else {
         customRoll = TuskTimeStopHitClientSupport.computeEmergenceRoll(var3 - (float)TuskAct4VHitClientState.EMERGENCE_START_TICK);
         float var28 = Mth.rotLerp(Mth.clamp(var2, 0.0F, 1.0F), var4.yRotO, var4.getYRot());
         Vec3 var31 = horizontalForward(var28);
         Vec3 var33 = new Vec3(var31.z, 0.0, -var31.x);
         Vec3 var35 = var6.add(var31.scale(PLAYER_SHOT_FORWARD)).add(var33.scale(PLAYER_SHOT_RIGHT)).add(0.0, PLAYER_SHOT_UP, 0.0);
         Vec3 var37 = var6.add(0.0, PLAYER_SHOT_FOCUS_UP, 0.0);
         if (var3 < (float)TuskAct4VHitClientState.SKY_START_TICK) {
            var15 = var37;
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var37, var35, 0.65, null, 0.0);
         } else {
            float var21 = smoothStep(
               (var3 - (float)TuskAct4VHitClientState.SKY_START_TICK) / (float)(TuskAct4VHitClientState.END_TICK - TuskAct4VHitClientState.SKY_START_TICK)
            );
            Vec3 var38 = var6.lerp(var7, 0.5).subtract(var31.scale(2.0)).add(0.0, SKY_HEIGHT, 0.0);
            Vec3 var23 = var38.add(var31.scale(SKY_LOOK_FORWARD)).add(0.0, SKY_LOOK_UP, 0.0);
            Vec3 var39 = var35.lerp(var38, (double)var21);
            var15 = var37.lerp(var23, (double)var21);
            Vec3 var25 = new Vec3(var15.x, Math.max(var6.y + 1.2, var39.y - 0.5), var15.z);
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var25, var39, 0.75, null, 0.0);
            var14 = resolveUnobstructedCamera((Level)var12, (Entity)var13, var15, var14, 0.75, null, 0.0);
         }
      }

      float[] var29 = lookAt(var14, var15, var5.getYRot());
      TuskAct4VHitCutsceneCamera.CameraTransform var32 = new TuskAct4VHitCutsceneCamera.CameraTransform(
         var14, var29[0], var29[1], customRoll
      );
      TuskAct4VHitCutsceneCamera.CameraTransform var34 = addHeavyShake(var32, var3, var10, var11, var14.distanceTo(var15));
      Vec3 var36 = clampShakenCameraPosition((Level)var12, (Entity)var13, var15, var34.position());
      return var36 != var34.position() ? new TuskAct4VHitCutsceneCamera.CameraTransform(var36, var34.yaw(), var34.pitch(), var34.roll()) : var34;
   }

   public static Vec3 resolveUnobstructedCamera(Level var0, Entity var1, Vec3 var2, Vec3 var3, double var4) {
      return resolveUnobstructedCamera(var0, var1, var2, var3, var4, null, 0.0);
   }

   public static Vec3 resolveUnobstructedCamera(Level var0, Entity var1, Vec3 var2, Vec3 var3, double var4, Vec3 var6, double var7) {
      if (var0 != null && var1 != null) {
         Vec3 var9 = var3.subtract(var2);
         double var10 = Math.sqrt(var9.lengthSqr());
         if (var10 < 1.0E-4) {
            return var3;
         } else {
            TuskAct4VHitCutsceneCamera$ClipResult var12 = clipCandidate(var0, var1, var2, var3);
            boolean var13 = var6 != null && isBlockedByEntityColumn(var12.pos, var2, var6, var7);
            double var14 = Math.min(var10 * 0.92, Math.max(var4, var10 * 0.72));
            if ((!var12.hitBlock || var12.dist >= var14) && !var13) {
               return var12.pos;
            } else {
               double[] var16 = new double[]{0.0, 28.0, -28.0, 56.0, -56.0, 90.0, -90.0, 130.0, -130.0, 180.0};
               double[] var17 = new double[]{0.0, 1.15, 2.25, 3.6};
               Vec3 var18 = var12.pos;
               double var19 = scoreCandidate(var12, var10, var4, 0.0, 0.0, var13);

               for (double var24 : var17) {
                  for (double var29 : var16) {
                     if (var24 != 0.0 || var29 != 0.0) {
                        Vec3 var31 = rotateOffsetYaw(var9, Math.toRadians(var29)).add(0.0, var24, 0.0);
                        Vec3 var32 = var2.add(var31);
                        TuskAct4VHitCutsceneCamera$ClipResult var33 = clipCandidate(var0, var1, var2, var32);
                        boolean var34 = var6 != null && isBlockedByEntityColumn(var33.pos, var2, var6, var7);
                        double var35 = scoreCandidate(var33, var10, var4, var29, var24, var34);
                        if (var35 > var19) {
                           var19 = var35;
                           var18 = var33.pos;
                        }
                     }
                  }
               }

               return var18;
            }
         }
      } else {
         return var3;
      }
   }

   private static TuskAct4VHitCutsceneCamera$ClipResult clipCandidate(Level var0, Entity var1, Vec3 var2, Vec3 var3) {
      Vec3 var4 = var3.subtract(var2);
      double var5 = Math.sqrt(var4.lengthSqr());
      if (var5 < 1.0E-4) {
         return new TuskAct4VHitCutsceneCamera$ClipResult(var3, false, 0.0);
      } else {
         BlockHitResult var7 = var0.clip(new ClipContext(var2, var3, Block.VISUAL, Fluid.NONE, var1));
         if (var7 != null && var7.getType() == Type.BLOCK) {
            double var8 = var2.distanceTo(var7.getLocation());
            double var10 = Math.max(0.25, Math.min(var5, var8 - 0.55));
            Vec3 var12 = var2.add(var4.scale(var10 / var5));
            return new TuskAct4VHitCutsceneCamera$ClipResult(var12, true, var10);
         } else {
            return new TuskAct4VHitCutsceneCamera$ClipResult(var3, false, var5);
         }
      }
   }

   private static double scoreCandidate(TuskAct4VHitCutsceneCamera$ClipResult var0, double var1, double var3, double var5, double var7, boolean var9) {
      double var10 = Math.min(var0.dist, var1 * 1.15);
      if (var0.dist >= var3) {
         var10 += 2.0;
      }

      if (!var0.hitBlock) {
         var10++;
      }

      if (var9) {
         var10 -= 3.5;
      }

      double var12 = Math.abs(var5) * 0.006 + var7 * 0.06;
      return var10 - var12;
   }

   private static Vec3 rotateOffsetYaw(Vec3 var0, double var1) {
      double var3 = Math.cos(var1);
      double var5 = Math.sin(var1);
      return new Vec3(var0.x * var3 - var0.z * var5, var0.y, var0.x * var5 + var0.z * var3);
   }

   private static boolean isBlockedByEntityColumn(Vec3 var0, Vec3 var1, Vec3 var2, double var3) {
      double var5 = var0.x;
      double var7 = var0.z;
      double var9 = var1.x;
      double var11 = var1.z;
      double var13 = var9 - var5;
      double var15 = var11 - var7;
      double var17 = var13 * var13 + var15 * var15;
      if (var17 < 1.0E-4) {
         return false;
      } else {
         double var19 = ((var2.x - var5) * var13 + (var2.z - var7) * var15) / var17;
         if (!(var19 <= 0.05) && !(var19 >= 0.92)) {
            double var21 = var5 + var19 * var13;
            double var23 = var7 + var19 * var15;
            double var25 = Math.hypot(var2.x - var21, var2.z - var23);
            if (var25 > var3) {
               return false;
            } else {
               double var27 = var0.y + var19 * (var1.y - var0.y);
               return var27 >= var2.y - 0.15 && var27 <= var2.y + 2.05;
            }
         } else {
            return false;
         }
      }
   }

   private static Vec3 clampShakenCameraPosition(Level var0, Entity var1, Vec3 var2, Vec3 var3) {
      if (var0 != null && var1 != null) {
         TuskAct4VHitCutsceneCamera$ClipResult var4 = clipCandidate(var0, var1, var2, var3);
         return var4.hitBlock ? var4.pos : var3;
      } else {
         return var3;
      }
   }

   private static TuskAct4VHitCutsceneCamera.CameraTransform addHeavyShake(
      TuskAct4VHitCutsceneCamera.CameraTransform var0, float var1, Vec3 var2, Vec3 var3, double var4
   ) {
      float snapTick = (float)TuskAct4VHitClientState.ENEMY_SNAP_TICK;
      float shatterStart = (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK;
      float playerIntroStart = (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK;
      if (var1 >= snapTick && var1 < snapTick + 4.5F) {
         float snapT = 1.0F - smoothStep(Mth.clamp((var1 - snapTick) / 4.5F, 0.0F, 1.0F));
         double posAmp = 0.055 * (double)snapT;
         float angAmp = 2.4F * snapT;
         Vec3 offset = var3.scale(Math.sin((double)var1 * 6.8) * posAmp).add(0.0, Math.cos((double)var1 * 8.1) * posAmp * 0.85, 0.0);
         return new TuskAct4VHitCutsceneCamera.CameraTransform(
            var0.position().add(offset),
            var0.yaw() + (float)Math.sin((double)var1 * 6.2) * angAmp,
            var0.pitch() + (float)Math.cos((double)var1 * 7.4) * angAmp * 0.75F,
            var0.roll() + (float)Math.sin((double)var1 * 5.6) * angAmp * 0.85F
         );
      } else if (var1 >= shatterStart && var1 < playerIntroStart + 2.2F) {
         double posAmp;
         float angAmp;
         float rollAmp;
         if (var1 < shatterStart + 4.5F) {
            float t1 = smoothStep(Mth.clamp((var1 - shatterStart) / 4.5F, 0.0F, 1.0F));
            float ringPulse = (var1 >= shatterStart + 3.6F && var1 < shatterStart + 4.5F) ? 0.032F : 0.0F;
            posAmp = Mth.lerp(t1, 0.14F, 0.045F) + (double)ringPulse;
            angAmp = Mth.lerp(t1, 5.8F, 1.9F);
            rollAmp = Mth.lerp(t1, 4.8F, 1.4F);
         } else if (var1 < playerIntroStart - 3.8F) {
            float midP = Mth.clamp((var1 - (shatterStart + 4.5F)) / Math.max(1.0F, (playerIntroStart - 3.8F) - (shatterStart + 4.5F)), 0.0F, 1.0F);
            posAmp = Mth.lerp(midP, 0.042F, 0.082F);
            angAmp = Mth.lerp(midP, 1.9F, 3.6F);
            rollAmp = Mth.lerp(midP, 1.4F, 2.8F);
         } else if (var1 < playerIntroStart) {
            float endP = smoothStep(Mth.clamp((var1 - (playerIntroStart - 3.8F)) / 2.2F, 0.0F, 1.0F));
            posAmp = Mth.lerp(endP, 0.095F, 0.16F);
            angAmp = Mth.lerp(endP, 4.2F, 6.5F);
            rollAmp = Mth.lerp(endP, 3.4F, 5.5F);
         } else {
            float landT = 1.0F - smoothStep(Mth.clamp((var1 - playerIntroStart) / 2.2F, 0.0F, 1.0F));
            posAmp = 0.045 * (double)landT;
            angAmp = 1.9F * landT;
            rollAmp = 1.5F * landT;
         }

         double wX = Math.sin((double)var1 * 7.3) * 0.65 + Math.cos((double)var1 * 11.9) * 0.35;
         double wY = Math.cos((double)var1 * 8.7) * 0.62 + Math.sin((double)var1 * 13.1) * 0.38;
         double wZ = Math.sin((double)var1 * 6.4 + 0.8) * 0.55;
         Vec3 offset = var3.scale(wX * posAmp).add(0.0, wY * posAmp * 0.88, 0.0).add(var2.scale(wZ * posAmp * 0.45));
         float dYaw = (float)(Math.sin((double)var1 * 7.1) * 0.66 + Math.cos((double)var1 * 12.3) * 0.34) * angAmp;
         float dPitch = (float)(Math.cos((double)var1 * 8.3) * 0.64 + Math.sin((double)var1 * 13.7) * 0.36) * angAmp * 0.82F;
         float dRoll = (float)(Math.sin((double)var1 * 6.9 + 0.5) * 0.70 + Math.cos((double)var1 * 11.5) * 0.30) * rollAmp;
         return new TuskAct4VHitCutsceneCamera.CameraTransform(
            var0.position().add(offset),
            var0.yaw() + dYaw,
            var0.pitch() + dPitch,
            var0.roll() + dRoll
         );
      } else if (var1 >= (float)TuskAct4VHitClientState.INTRO_FIRE_TICK && var1 < (float)TuskAct4VHitClientState.INTRO_FIRE_TICK + 4.5F) {
         float fireT = 1.0F - smoothStep(Mth.clamp((var1 - (float)TuskAct4VHitClientState.INTRO_FIRE_TICK) / 4.5F, 0.0F, 1.0F));
         double posAmp = 0.018 * (double)fireT;
         float angAmp = 0.75F * fireT;
         Vec3 offset = var3.scale(Math.sin((double)var1 * 3.9) * posAmp).add(0.0, Math.cos((double)var1 * 4.7) * posAmp * 0.75, 0.0);
         return new TuskAct4VHitCutsceneCamera.CameraTransform(
            var0.position().add(offset),
            var0.yaw() + (float)Math.sin((double)var1 * 3.3) * angAmp,
            var0.pitch() + (float)Math.cos((double)var1 * 4.1) * angAmp * 0.7F,
            var0.roll()
         );
      } else if (var1 >= (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK && var1 < (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK + 5.0F) {
         float impT = 1.0F - smoothStep(Mth.clamp((var1 - (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK) / 5.0F, 0.0F, 1.0F));
         double posAmp = 0.022 * (double)impT;
         float angAmp = 0.85F * impT;
         Vec3 offset = var3.scale(Math.sin((double)var1 * 4.2) * posAmp).add(0.0, Math.cos((double)var1 * 5.0) * posAmp * 0.85, 0.0);
         return new TuskAct4VHitCutsceneCamera.CameraTransform(
            var0.position().add(offset),
            var0.yaw() + (float)Math.sin((double)var1 * 3.8) * angAmp,
            var0.pitch() + (float)Math.cos((double)var1 * 4.4) * angAmp * 0.75F,
            var0.roll()
         );
      } else if (var1 >= (float)TuskAct4VHitClientState.NANI_START_TICK && var1 < (float)TuskAct4VHitClientState.VFX_START_TICK) {
         float shockElapsed = var1 - (float)TuskAct4VHitClientState.NANI_START_TICK;
         float cutBurst = 1.0F + 1.35F * (1.0F - smoothStep(Mth.clamp(shockElapsed / 5.0F, 0.0F, 1.0F)));
         double posAmp = 0.016 * (double)cutBurst;
         float angAmp = 0.55F * cutBurst;
         Vec3 offset = var3.scale(Math.sin((double)shockElapsed * 3.4) * posAmp)
            .add(0.0, Math.cos((double)shockElapsed * 4.1) * posAmp * 0.85, 0.0);
         float dYaw = (float)Math.sin((double)shockElapsed * 3.1) * angAmp;
         float dPitch = (float)Math.cos((double)shockElapsed * 3.7) * angAmp * 0.75F;
         float dRoll = (float)Math.sin((double)shockElapsed * 2.7 + 0.6) * angAmp;
         return new TuskAct4VHitCutsceneCamera.CameraTransform(var0.position().add(offset), var0.yaw() + dYaw, var0.pitch() + dPitch, var0.roll() + dRoll);
      } else if (!(var1 < 0.0F) && !(var1 < (float)TuskAct4VHitClientState.VFX_START_TICK) && !(var1 >= (float)TuskAct4VHitClientState.PLAYER_SHOT_START_TICK)) {
         float var6 = orbitDistanceShakeMultiplier(var1, var4);
         double var7 = FULL_POSITION_SHAKE * (double)var6;
         float var9 = FULL_ANGLE_SHAKE * var6;
         float var10 = 1.0F;
         float var11 = var1 * var10;
         Vec3 var12 = var3.scale(Math.sin((double)var11 * 1.73) * var7)
            .add(0.0, Math.sin((double)var11 * 2.11 + 0.7) * var7, 0.0)
            .add(var2.scale(Math.sin((double)var11 * 1.29 + 1.4) * var7 * 0.65));
         float var13 = (float)Math.sin((double)var11 * 1.47) * var9;
         float var14 = (float)Math.sin((double)var11 * 1.91 + 0.5) * var9 * 0.72F;
         float var15 = (float)Math.sin((double)var11 * 1.17 + 1.2) * var9;
         return new TuskAct4VHitCutsceneCamera.CameraTransform(var0.position().add(var12), var0.yaw() + var13, var0.pitch() + var14, var0.roll() + var15);
      } else {
         return var0;
      }
   }

   private static double cinematicFov(float var0) {
      if (var0 < (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK) {
         float snapTick = (float)TuskAct4VHitClientState.ENEMY_SNAP_TICK;
         if (var0 < snapTick - 1.0F) {
            float p = smoothStep(var0 / Math.max(1.0F, snapTick - 1.0F));
            return Mth.lerp((double)p, 47.0, 53.0);
         } else if (var0 < snapTick + 7.0F) {
            float pSnap = smoothStep((var0 - (snapTick - 1.0F)) / 8.0F);
            return Mth.lerp((double)pSnap, 53.0, 37.5);
         } else if (var0 < (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK) {
            float pHold = smoothStep((var0 - (snapTick + 7.0F)) / Math.max(1.0F, (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK - (snapTick + 7.0F)));
            return Mth.lerp((double)pHold, 37.5, 47.0);
         } else if (var0 >= (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK - 3.8F) {
            float endP = smoothStep((var0 - ((float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK - 3.8F)) / 3.8F);
            return Mth.lerp((double)endP, 51.0, 63.0);
         } else {
            float p = smoothStep((var0 - (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK)
               / (float)Math.max(1, TuskAct4VHitClientState.PLAYER_INTRO_START_TICK - 3.8F - TuskAct4VHitClientState.ENEMY_SHATTER_TICK));
            return Mth.lerp((double)p, 60.5, 51.0);
         }
      } else if (var0 < (float)TuskAct4VHitClientState.EMERGENCE_START_TICK) {
         if (var0 < (float)TuskAct4VHitClientState.PLAYER_CLOSEUP_ARRIVE_TICK) {
            float p = smoothStep((var0 - (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK)
               / Math.max(1.0F, (float)(TuskAct4VHitClientState.PLAYER_CLOSEUP_ARRIVE_TICK - TuskAct4VHitClientState.PLAYER_INTRO_START_TICK)));
            return Mth.lerp((double)p, 63.0, 49.0);
         } else if (var0 < (float)TuskAct4VHitClientState.INTRO_FIRE_TICK) {
            float p = smoothStep((var0 - (float)TuskAct4VHitClientState.PLAYER_CLOSEUP_ARRIVE_TICK)
               / Math.max(1.0F, (float)(TuskAct4VHitClientState.INTRO_FIRE_TICK - TuskAct4VHitClientState.PLAYER_CLOSEUP_ARRIVE_TICK)));
            return Mth.lerp((double)p, 49.0, 35.0);
         } else if (var0 < (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK) {
            float p = smoothStep((var0 - (float)TuskAct4VHitClientState.INTRO_FIRE_TICK) / (float)Math.max(1, TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK - TuskAct4VHitClientState.INTRO_FIRE_TICK));
            return Mth.lerp((double)p, 58.0, 51.0);
         } else {
            float p = smoothStep((var0 - (float)TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK) / (float)Math.max(1, TuskAct4VHitClientState.EMERGENCE_START_TICK - TuskAct4VHitClientState.INTRO_NAIL_IMPACT_TICK));
            return Mth.lerp((double)p, 52.0, 47.0);
         }
      } else if (var0 < (float)TuskAct4VHitClientState.VFX_START_TICK) {
         return TuskTimeStopHitClientSupport.computeEmergenceFov(var0 - (float)TuskAct4VHitClientState.EMERGENCE_START_TICK);
      } else if (var0 < (float)TuskAct4VHitClientState.PLAYER_SHOT_START_TICK) {
         float var3 = var0 - (float)TuskAct4VHitClientState.VFX_START_TICK;
         if (var3 < 10.0F) {
            float var4 = smoothStep(var3 / 10.0F);
            return Mth.lerp((double)var4, 88.0, ORBIT_START_FOV);
         } else {
            float var2 = smoothStep(
               (var3 - 10.0F) / Math.max(1.0F, (float)(TuskAct4VHitClientState.PLAYER_SHOT_START_TICK - TuskAct4VHitClientState.VFX_START_TICK - 10))
            );
            return Mth.lerp((double)var2, ORBIT_START_FOV, ORBIT_END_FOV);
         }
      } else if (var0 < (float)TuskAct4VHitClientState.SKY_START_TICK) {
         return PLAYER_SHOT_FOV;
      } else {
         float var1 = smoothStep(
            (var0 - (float)TuskAct4VHitClientState.SKY_START_TICK) / (float)(TuskAct4VHitClientState.END_TICK - TuskAct4VHitClientState.SKY_START_TICK)
         );
         return Mth.lerp((double)var1, PLAYER_SHOT_FOV, SKY_FOV);
      }
   }

   private static record CameraTransform(Vec3 position, float yaw, float pitch, float roll) {
   }
}
