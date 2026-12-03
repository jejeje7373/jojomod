package com.jojo.mod.client.camera;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Motor nativo de camara cinematica para las escenas de la carrera Steel Ball Run.
 *
 * <ul>
 *   <li>Escena 1 ({@code sceneId == 1}): Plano aereo nocturno sobre la aldea, descenso
 *       con spline Catmull-Rom hacia la entrada y zoom suave ({@code 70 -> 32}) siguiendo
 *       en vivo a los 3 jinetes.</li>
 *   <li>Escena 2 ({@code sceneId == 2}): Modo tercera persona sobre el jugador sentado
 *       en la hoguera, plano inicial cerrado de espaldas al spawn de Yefri, paneo
 *       over-the-shoulder y zoom dramatico ({@code 70 -> 30}) revelando al jefe.</li>
 * </ul>
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RaceCutsceneCamera {
   private static final double CAMERA_WALL_PADDING = 0.2;
   private static final int BLEND_OUT_TICKS = 18;
   private static CameraType previousCameraType = null;
   private static Vec3 introPosition = null;
   private static float introYaw = 0.0F;
   private static float introPitch = 0.0F;
   private static Vec3 lastAppliedPosition = null;
   private static boolean active = false;

   private RaceCutsceneCamera() {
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
      priority = EventPriority.LOWEST
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      float partialTick = (float)event.getPartialTick();
      if (!shouldRun(minecraft, partialTick)) {
         stop(minecraft);
         return;
      }

      if (!active) {
         start(minecraft, event);
      }

      keepRealPlayerCamera(minecraft);
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      LocalPlayer player = minecraft.player;
      float age = RaceCinematicClientState.getAge(partialTick);
      float duration = Math.max(1.0F, (float)view.durationTicks());
      float progress = Mth.clamp(age / duration, 0.0F, 1.0F);

      CameraTransform shot = view.sceneId() == 1
         ? buildScene1Shot(minecraft.level, view, partialTick, progress)
         : buildScene2Shot(minecraft.level, player, view, partialTick, progress);

      int introTicks = view.sceneId() == 1 ? 10 : 3;
      if (age < (float)introTicks && introPosition != null) {
         float introBlend = smoothStep(age / (float)introTicks);
         shot = new CameraTransform(
            introPosition.lerp(shot.position, (double)introBlend),
            Mth.rotLerp(introBlend, introYaw, shot.yaw),
            Mth.lerp(introBlend, introPitch, shot.pitch)
         );
      }

      float blendOutWindow = Math.min((float)BLEND_OUT_TICKS, duration * 0.2F);
      float blendOutStart = duration - blendOutWindow;
      if (age > blendOutStart) {
         float outBlend = smoothStep((age - blendOutStart) / Math.max(1.0F, blendOutWindow));
         float liveYaw = event.getYaw();
         float livePitch = event.getPitch();
         Vec3 livePos = CombatShoulderCamera.shouldUseShoulderCamera(minecraft)
            ? CombatShoulderCamera.computeCameraTargetForView(minecraft, liveYaw, livePitch, partialTick)
            : null;
         if (livePos == null) {
            livePos = event.getCamera().getPosition();
         }
         shot = new CameraTransform(
            shot.position.lerp(livePos, (double)outBlend),
            Mth.rotLerp(outBlend, shot.yaw, liveYaw),
            Mth.lerp(outBlend, shot.pitch, livePitch)
         );
      }

      apply(event, shot);
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      if (!event.usedConfiguredFov()) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      float partialTick = (float)event.getPartialTick();
      if (!shouldRun(minecraft, partialTick)) {
         return;
      }

      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      float age = RaceCinematicClientState.getAge(partialTick);
      float duration = Math.max(1.0F, (float)view.durationTicks());
      float progress = Mth.clamp(age / duration, 0.0F, 1.0F);

      double baseFov = 70.0;
      double zoomFov = view.sceneId() == 1 ? 32.0 : 30.0;
      double targetFov = baseFov;
      if (progress > 0.56F) {
         float zoomT = smoothStep((progress - 0.56F) / 0.32F);
         targetFov = Mth.lerp((double)zoomT, baseFov, zoomFov);
      }

      float blendOutWindow = Math.min((float)BLEND_OUT_TICKS, duration * 0.2F);
      float blendOutStart = duration - blendOutWindow;
      if (age > blendOutStart) {
         float outBlend = smoothStep((age - blendOutStart) / Math.max(1.0F, blendOutWindow));
         targetFov = Mth.lerp((double)outBlend, targetFov, event.getFOV());
      }

      event.setFOV(Math.max(10.0, targetFov));
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop(Minecraft.getInstance());
   }

   private static boolean shouldRun(Minecraft minecraft, float partialTick) {
      if (minecraft == null || minecraft.level == null || minecraft.player == null) {
         return false;
      }
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view == null) {
         return false;
      }
      return RaceCinematicClientState.getAge(partialTick) < (float)view.durationTicks();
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
      if (!active) {
         return;
      }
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

   // =========================================================================
   // ESCENA 1: EMBOSCADA NOCTURNA EN LA ALDEA
   // =========================================================================

   private static CameraTransform buildScene1Shot(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, float progress
   ) {
      Vec3 village = view.anchorA();
      Vec3 dest = view.anchorB();
      Vec3 spawn = view.anchorC();

      Vec3 dirToSpawn = normalizeXZ(spawn.subtract(village), new Vec3(1.0, 0.0, 0.0));
      Vec3 right = new Vec3(-dirToSpawn.z, 0.0, dirToSpawn.x);

      Vec3 k0 = village.subtract(dirToSpawn.scale(10.0)).add(right.scale(12.0)).add(0.0, 19.0, 0.0);
      Vec3 k1 = village.add(dirToSpawn.scale(4.0)).add(right.scale(10.0)).add(0.0, 11.0, 0.0);
      Vec3 k2 = dest.subtract(dirToSpawn.scale(4.5)).add(right.scale(4.2)).add(0.0, 3.0, 0.0);
      Vec3 k3 = dest.subtract(dirToSpawn.scale(5.8)).add(right.scale(2.0)).add(0.0, 2.4, 0.0);

      double camU = smoothStep(progress);
      Vec3 camPos = evalPolylineSpline(new Vec3[]{k0, k1, k2, k3}, camU);
      camPos = ensureAboveGround(level, camPos, 1.8);

      Vec3 ridersLivePos = computeLiveRidersCenter(level, view, partialTick, progress, spawn, dest);
      Vec3 villageLook = village.add(0.0, 1.5, 0.0);
      Vec3 destLook = dest.add(0.0, 1.5, 0.0);
      Vec3 ridersLook = ridersLivePos.add(0.0, 1.85, 0.0);

      Vec3 lookTarget;
      if (progress < 0.32F) {
         float t = smoothStep(progress / 0.32F);
         lookTarget = villageLook.lerp(destLook, (double)t);
      } else if (progress < 0.62F) {
         float t = smoothStep((progress - 0.32F) / 0.30F);
         lookTarget = destLook.lerp(ridersLook, (double)t);
      } else {
         lookTarget = ridersLook;
      }

      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   private static Vec3 computeLiveRidersCenter(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, float progress, Vec3 spawn, Vec3 dest
   ) {
      int[] ids = new int[]{view.entityId0(), view.entityId1(), view.entityId2()};
      double sumX = 0.0;
      double sumY = 0.0;
      double sumZ = 0.0;
      int count = 0;

      for (int id : ids) {
         if (id >= 0) {
            Entity entity = level.getEntity(id);
            if (entity != null && entity.isAlive()) {
               Vec3 pos = entity.getPosition(partialTick);
               sumX += pos.x;
               sumY += pos.y;
               sumZ += pos.z;
               count++;
            }
         }
      }

      if (count > 0) {
         return new Vec3(sumX / count, sumY / count, sumZ / count);
      }
      return spawn.lerp(dest, (double)Mth.clamp(progress * 1.15F, 0.0F, 1.0F));
   }

   // =========================================================================
   // ESCENA 2: APARICION DEL BOSS YEFRI EN LA HOGUERA
   // =========================================================================

   private static CameraTransform buildScene2Shot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float progress
   ) {
      Vec3 campfire = view.anchorA();
      Vec3 playerPos = player.getPosition(partialTick);
      Vec3 yefriPos = view.anchorC();

      Vec3 dirToYefri = normalizeXZ(yefriPos.subtract(playerPos), new Vec3(1.0, 0.0, 0.0));
      Vec3 right = new Vec3(-dirToYefri.z, 0.0, dirToYefri.x);

      // K0: Plano cerrado frontal al jugador sentado (camara completamente de espaldas a Yefri)
      Vec3 k0 = playerPos.add(dirToYefri.scale(2.8)).add(right.scale(1.15)).add(0.0, 1.35, 0.0);
      // K1: Giro alrededor del jugador hacia la hoguera
      Vec3 k1 = playerPos.add(right.scale(2.6)).add(0.0, 1.65, 0.0);
      // K2: Plano over-the-shoulder pasando detras del jugador hacia Yefri
      Vec3 k2 = playerPos.subtract(dirToYefri.scale(2.1)).add(right.scale(1.25)).add(0.0, 1.95, 0.0);
      // K3: Acercamiento directo revelando a Yefri en la oscuridad
      Vec3 k3 = playerPos.add(dirToYefri.scale(1.2)).add(right.scale(0.65)).add(0.0, 1.75, 0.0);

      double camU = smoothStep(progress);
      Vec3 desiredPos = evalPolylineSpline(new Vec3[]{k0, k1, k2, k3}, camU);
      Vec3 pivot = playerPos.add(0.0, 1.35, 0.0);
      Vec3 camPos = clipCamera(level, player, pivot, desiredPos);

      Vec3 fireBias = campfire.subtract(playerPos).multiply(0.18, 0.0, 0.18);
      Vec3 playerLook = playerPos.add(fireBias).add(0.0, 1.05, 0.0);
      Vec3 yefriLook = yefriPos.add(0.0, 1.45, 0.0);

      Vec3 lookTarget;
      if (progress < 0.34F) {
         lookTarget = playerLook;
      } else if (progress < 0.64F) {
         float t = smoothStep((progress - 0.34F) / 0.30F);
         lookTarget = playerLook.lerp(yefriLook, (double)t);
      } else {
         lookTarget = yefriLook;
      }

      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   // =========================================================================
   // UTILIDADES MATEMATICAS DE SPLINE Y COLISION
   // =========================================================================

   private static Vec3 evalPolylineSpline(Vec3[] keys, double u) {
      if (keys.length == 0) {
         return Vec3.ZERO;
      }
      if (keys.length == 1) {
         return keys[0];
      }

      double clamped = Mth.clamp(u, 0.0, 1.0) * (keys.length - 1);
      int seg = Math.min(keys.length - 2, (int)Math.floor(clamped));
      double t = clamped - seg;

      Vec3 p1 = keys[seg];
      Vec3 p2 = keys[seg + 1];
      Vec3 p0 = seg > 0 ? keys[seg - 1] : p1.add(p1.subtract(p2));
      Vec3 p3 = seg + 2 < keys.length ? keys[seg + 2] : p2.add(p2.subtract(p1));
      return evalCatmullRom(p0, p1, p2, p3, t);
   }

   private static Vec3 evalCatmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double t2 = t * t;
      double t3 = t2 * t;
      double x = 0.5
         * (2.0 * p1.x + (-p0.x + p2.x) * t + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2 + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
      double y = 0.5
         * (2.0 * p1.y + (-p0.y + p2.y) * t + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2 + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
      double z = 0.5
         * (2.0 * p1.z + (-p0.z + p2.z) * t + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2 + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
      return new Vec3(x, y, z);
   }

   private static Vec3 ensureAboveGround(Level level, Vec3 pos, double minClearance) {
      BlockPos ground = level.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(pos));
      double minY = (double)ground.getY() + minClearance;
      return pos.y < minY ? new Vec3(pos.x, minY, pos.z) : pos;
   }

   private static Vec3 clipCamera(Level level, LocalPlayer player, Vec3 pivot, Vec3 desiredPos) {
      BlockHitResult result = level.clip(new ClipContext(pivot, desiredPos, Block.VISUAL, Fluid.NONE, player));
      if (result.getType() == Type.MISS) {
         return desiredPos;
      }
      Vec3 hit = result.getLocation();
      Vec3 inward = pivot.subtract(hit);
      return inward.lengthSqr() < 1.0E-8 ? hit : hit.add(inward.normalize().scale(CAMERA_WALL_PADDING));
   }

   private static Vec3 normalizeXZ(Vec3 vec, Vec3 fallback) {
      Vec3 horiz = new Vec3(vec.x, 0.0, vec.z);
      return horiz.lengthSqr() < 1.0E-6 ? fallback : horiz.normalize();
   }

   private static float[] lookAt(Vec3 from, Vec3 to, float fallbackYaw) {
      Vec3 direction = to.subtract(from);
      if (direction.lengthSqr() < 1.0E-8) {
         return new float[]{fallbackYaw, 0.0F};
      }
      direction = direction.normalize();
      double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
      return new float[]{
         (float)(Mth.atan2(-direction.x, direction.z) * 57.2957763671875),
         (float)(Mth.atan2(-direction.y, horizontal) * 57.2957763671875)
      };
   }

   private static void apply(ComputeCameraAngles event, CameraTransform transform) {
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

   private record CameraTransform(Vec3 position, float yaw, float pitch) {
   }
}
