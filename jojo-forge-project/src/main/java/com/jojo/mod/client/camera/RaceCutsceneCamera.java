package com.jojo.mod.client.camera;

import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.finale.RaceFinaleCamera;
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
      if (RaceFinaleCamera.handleCameraAngles(event, minecraft, partialTick)) {
         return;
      }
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

      CameraTransform shot = switch (view.sceneId()) {
         case 1 -> buildScene1Shot(minecraft.level, view, partialTick, progress);
         case 2 -> buildScene2Shot(minecraft.level, player, view, partialTick, progress);
         case 3 -> buildScene3RaceStartShot(minecraft.level, view, partialTick, age, progress);
         case 4 -> buildScene4VillageArrivalShot(minecraft.level, view, partialTick, progress);
         case 5 -> buildScene5GyroMeetShot(minecraft.level, player, view, partialTick, progress);
         case 6 -> buildScene6SilasBetrayalShot(minecraft.level, player, view, partialTick, age, progress);
         case 7 -> buildScene7StartVillageDiscoveryShot(minecraft.level, view, progress);
         case 8 -> buildScene8TuskAct2Shot(minecraft.level, player, view, partialTick, age);
         case 9 -> buildScene9TuskAct3Shot(minecraft.level, player, view, partialTick, age);
         case 11 -> buildScene11RaceFinishShot(minecraft.level, player, view, partialTick, age);
         default -> buildScene10TuskAct1Shot(minecraft.level, player, view, partialTick, age, progress);
      };

      int introTicks = (view.sceneId() == 1 || view.sceneId() == 4) ? 10 : 5;
      if (age < (float)introTicks && introPosition != null) {
         float introBlend = smoothStep(age / (float)introTicks);
         shot = new CameraTransform(
            introPosition.lerp(shot.position, (double)introBlend),
            Mth.rotLerp(introBlend, introYaw, shot.yaw),
            Mth.lerp(introBlend, introPitch, shot.pitch)
         );
      }

      float blendOutWindow = view.sceneId() == 8 ? (TuskAct2CinematicTiming.FADE_OUT_SECONDS * 20.0F) : Math.min((float)BLEND_OUT_TICKS, duration * 0.2F);
      float blendOutStart = duration - blendOutWindow;
      float outBlend = 0.0F;
      if (age > blendOutStart) {
         outBlend = smoothStep((age - blendOutStart) / Math.max(1.0F, blendOutWindow));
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
      if (view.sceneId() == 3 && age >= 30.0F && age < 354.0F) {
         int slot = Mth.clamp((int)((age - 30.0F) / 54.0F), 0, 5);
         float localAge = (age - 30.0F) - (float)slot * 54.0F;
         float env = smoothStep(localAge / 7.0F) * (1.0F - smoothStep((localAge - 44.0F) / 10.0F));
         float sign = (slot % 2 == 0) ? 2.5F : -2.5F;
         event.setRoll(sign * env * (1.0F - outBlend));
      } else if (view.sceneId() == 6 && age >= 74.0F && age < 145.0F) {
         float up = smoothStep((age - 74.0F) / 8.0F);
         float holdDown = 1.0F - smoothStep((age - 115.0F) / 30.0F);
         event.setRoll(6.5F * up * holdDown * (1.0F - outBlend));
      } else if (view.sceneId() == 8) {
         float sec = age / 20.0F;
         float r8;
         if (sec < TuskAct2CinematicTiming.PHASE2_END) {
            // Fases 1 y 2: calma total sin angulo holandes
            r8 = 0.0F;
         } else if (sec < TuskAct2CinematicTiming.PHASE3_END) {
            // Fase 3: perfil lateral limpio estilo manga (inclinacion minima)
            float u = smoothStep((sec - TuskAct2CinematicTiming.PHASE2_END) / Math.max(0.1F, TuskAct2CinematicTiming.AIM_HOLD_SECONDS));
            r8 = Mth.lerp(u, 0.0F, -1.8F);
         } else {
            // Fase 4: impacto + estabilizacion heroica
            float localSec = sec - TuskAct2CinematicTiming.PHASE3_END;
            float kick = localSec < 0.65F ? (float)(2.6 * Math.exp((double)(-localSec * 5.0F))) : 0.0F;
            r8 = Mth.lerp(smoothStep(localSec / 1.50F), -4.5F, -2.0F) + kick;
         }
         event.setRoll(r8 * (1.0F - outBlend));
      } else if (view.sceneId() == 9) {
         float rollDeg = computeScene9DutchRoll(age);
         event.setRoll(rollDeg * (1.0F - outBlend));
      } else if (view.sceneId() == 11) {
         float finRoll = 0.0F;
         if (age >= 545.0F && age < 665.0F) {
            finRoll = -2.2F * smoothStep((age - 545.0F) / 14.0F);
         } else if (age >= 1055.0F && age < 1180.0F) {
            finRoll = Mth.sin((age - 1055.0F) * 0.055F) * 2.4F;
         } else if (age >= 1180.0F && age < 1245.0F) {
            finRoll = 4.5F * smoothStep((age - 1180.0F) / 8.0F);
         } else if (age >= 1245.0F && age < 1310.0F) {
            finRoll = -4.2F;
         } else if (age >= 1310.0F && age < 1375.0F) {
            finRoll = 4.2F;
         } else if (age >= 1375.0F && age < 1440.0F) {
            finRoll = Mth.lerp(smoothStep((age - 1375.0F) / 65.0F), -2.4F, 0.0F);
         } else if (age >= 1440.0F && age < 1575.0F) {
            finRoll = Mth.lerp(smoothStep((age - 1440.0F) / 55.0F), -3.5F, 0.0F);
         }
         event.setRoll(finRoll * (1.0F - outBlend));
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (RaceFinaleCamera.handleComputeFov(event, minecraft)) {
         return;
      }
      if (!event.usedConfiguredFov()) {
         return;
      }
      float partialTick = (float)event.getPartialTick();
      if (!shouldRun(minecraft, partialTick)) {
         return;
      }

      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      float age = RaceCinematicClientState.getAge(partialTick);
      float duration = Math.max(1.0F, (float)view.durationTicks());
      float progress = Mth.clamp(age / duration, 0.0F, 1.0F);

      double baseFov = 70.0;
      double targetFov = baseFov;
      if (view.sceneId() == 1) {
         if (progress > 0.56F) {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.56F) / 0.32F), baseFov, 32.0);
         }
      } else if (view.sceneId() == 2) {
         if (progress > 0.56F) {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.56F) / 0.32F), baseFov, 30.0);
         }
      } else if (view.sceneId() == 3) {
         if (age < 30.0F) {
            targetFov = Mth.lerp((double)smoothStep(age / 30.0F), 62.0, 48.0);
         } else if (age < 354.0F) {
            int slot = Mth.clamp((int)((age - 30.0F) / 54.0F), 0, 5);
            float localAge = (age - 30.0F) - (float)slot * 54.0F;
            targetFov = Mth.lerp((double)smoothStep(localAge / 54.0F), 40.0, 34.0);
         } else if (age < 414.0F) {
            targetFov = 48.0;
         } else {
            targetFov = Mth.lerp((double)smoothStep((age - 414.0F) / 36.0F), 50.0, 74.0);
         }
      } else if (view.sceneId() == 4) {
         if (progress > 0.67F) {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.67F) / 0.25F), baseFov, 30.0);
         }
      } else if (view.sceneId() == 5) {
         if (progress > 0.25F) {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.25F) / 0.55F), baseFov, 38.0);
         }
      } else if (view.sceneId() == 6) {
         if (progress < 0.305F) {
            targetFov = 64.0;
         } else if (progress < 0.65F) {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.305F) / 0.28F), 56.0, 38.0);
         } else {
            targetFov = Mth.lerp((double)smoothStep((progress - 0.65F) / 0.25F), 38.0, 52.0);
         }
      } else if (view.sceneId() == 7) {
         targetFov = Mth.lerp((double)smoothStep(progress), 70.0, 44.0);
      } else if (view.sceneId() == 8) {
         float sec = age / 20.0F;
         float p1 = TuskAct2CinematicTiming.PHASE1_END;
         float p2 = TuskAct2CinematicTiming.PHASE2_END;
         float p3 = TuskAct2CinematicTiming.PHASE3_END;
         float hitEnd = p3 + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
         float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;
         if (sec < p1) {
            // Fase 1: slow push-in constante 38° -> 32°
            targetFov = Mth.lerp((double)smoothStep(sec / Math.max(0.1F, TuskAct2CinematicTiming.FACE_HOLD_SECONDS)), 38.0, 32.0);
         } else if (sec < p2) {
            // Fase 2: paneo a la mano + hold dramatico ~0.6s
            float panDur = Math.max(0.35F, TuskAct2CinematicTiming.STAND_ACTIVATE_SECONDS - TuskAct2CinematicTiming.STAND_HAND_HOLD_SECONDS);
            float u = smoothStep((sec - p1) / panDur);
            targetFov = Mth.lerp((double)u, 34.0, 31.0);
         } else if (sec < p3) {
            // Fase 3: plano lateral completo en costado izquierdo -> acercamiento previo al disparo
            float localRatio = Mth.clamp((sec - p2) / Math.max(0.1F, TuskAct2CinematicTiming.AIM_HOLD_SECONDS), 0.0F, 1.0F);
            if (localRatio < 0.55F) {
               targetFov = 48.0;
            } else {
               targetFov = Mth.lerp((double)smoothStep((localRatio - 0.55F) / 0.45F), 48.0, 38.0);
            }
         } else if (sec < hitEnd) {
            targetFov = 36.0;
         } else if (sec < fadeStart) {
            targetFov = Mth.lerp((double)smoothStep((sec - hitEnd) / Math.max(0.2F, fadeStart - hitEnd)), 36.0, 48.0);
         } else {
            targetFov = Mth.lerp((double)smoothStep((sec - fadeStart) / Math.max(0.1F, TuskAct2CinematicTiming.FADE_OUT_SECONDS)), 48.0, baseFov);
         }
      } else if (view.sceneId() == 9) {
         if (age < 44.0F) {
            targetFov = Mth.lerp((double)smoothStep(age / 44.0F), 46.0, 38.0);
         } else if (age < 80.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 44.0F) / 36.0F), 38.0, 34.0);
         } else if (age < 116.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 80.0F) / 36.0F), 34.0, 27.0);
         } else if (age < 140.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 116.0F) / 24.0F), 27.0, 42.0);
         } else if (age < 158.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 140.0F) / 18.0F), 42.0, 38.0);
         } else if (age < 174.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 158.0F) / 16.0F), 38.0, 48.0);
         } else if (age < 200.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 174.0F) / 26.0F), 48.0, 46.0);
         } else {
            targetFov = Mth.lerp((double)smoothStep((age - 200.0F) / 60.0F), 38.0, 56.0);
         }
      } else if (view.sceneId() == 10) {
         targetFov = Mth.lerp((double)smoothStep(progress), 50.0, 62.0);
      } else if (view.sceneId() == 11) {
         if (age < 150.0F) {
            targetFov = 38.0;
         } else if (age < 270.0F) {
            targetFov = 42.0;
         } else if (age < 455.0F) {
            targetFov = 32.0;
         } else if (age < 545.0F) {
            targetFov = 31.0;
         } else if (age < 665.0F) {
            targetFov = 46.0;
         } else if (age < 825.0F) {
            targetFov = 32.0;
         } else if (age < 905.0F) {
            targetFov = 31.0;
         } else if (age < 1055.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 905.0F) / 150.0F), 44.0, 38.0);
         } else if (age < 1180.0F) {
            targetFov = 36.0;
         } else if (age < 1245.0F) {
            targetFov = 35.0;
         } else if (age < 1375.0F) {
            targetFov = 28.0;
         } else if (age < 1440.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 1375.0F) / 65.0F), 30.0, 25.0);
         } else if (age < 1505.0F) {
            targetFov = Mth.lerp((double)smoothStep((age - 1440.0F) / 65.0F), 42.0, 38.0);
         } else if (age < 1575.0F) {
            targetFov = 35.0;
         } else if (age < 1645.0F) {
            targetFov = 36.0;
         } else {
            targetFov = Mth.lerp((double)smoothStep((age - 1645.0F) / 105.0F), 40.0, 44.0);
         }
      }

      float blendOutWindow = view.sceneId() == 8 ? (TuskAct2CinematicTiming.FADE_OUT_SECONDS * 20.0F) : Math.min((float)BLEND_OUT_TICKS, duration * 0.2F);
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
   // ESCENA 3: INICIO DE LA CARRERA STEEL BALL RUN
   // =========================================================================

   private static CameraTransform buildScene3RaceStartShot(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, float age, float progress
   ) {
      Vec3 lineCenter = view.anchorA();
      Vec3 goalCenter = view.anchorB();
      Vec3 stevenPos = view.anchorC();

      Vec3 dir = normalizeXZ(goalCenter.subtract(lineCenter), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
      Vec3 packCenter = computeRaceStartPackCenter(level, view, partialTick, lineCenter);

      Vec3 camPos;
      Vec3 lookTarget;
      if (age < 30.0F) {
         float u = smoothStep(age / 30.0F);
         Vec3 p0 = lineCenter.add(dir.scale(7.8)).add(right.scale(4.5)).add(0.0, 4.2, 0.0);
         Vec3 p1 = lineCenter.add(dir.scale(5.2)).subtract(right.scale(2.2)).add(0.0, 2.8, 0.0);
         camPos = ensureAboveGround(level, p0.lerp(p1, (double)u), 1.3);
         lookTarget = lineCenter.add(0.0, 1.4, 0.0);
      } else if (age < 354.0F) {
         int slot = Mth.clamp((int)((age - 30.0F) / 54.0F), 0, 5);
         float localAge = (age - 30.0F) - (float)slot * 54.0F;
         float u = smoothStep(localAge / 54.0F);
         double[] lanes = new double[]{-5.0, -3.0, -1.0, 1.0, 3.0, 5.0};
         Vec3 riderPos = liveEntityPos(level, view.entityIdForSlot(slot), partialTick, lineCenter.add(right.scale(lanes[slot])));
         boolean panelRight = (slot % 2 == 0);
         float sign = panelRight ? 1.0F : -1.0F;
         float orbitAngle = Mth.lerp(u, 22.0F * sign, 36.0F * sign);
         double dist = Mth.lerp((double)u, 3.65, 2.85);
         double camH = Mth.lerp((double)u, 1.55, 1.85);
         camPos = ensureAboveGround(level, orbitPos(riderPos, dir, right, orbitAngle, dist, camH), 1.1);
         Vec3 camFwd = normalizeXZ(riderPos.subtract(camPos), dir.scale(-1.0));
         Vec3 screenRight = new Vec3(-camFwd.z, 0.0, camFwd.x);
         lookTarget = riderPos.add(0.0, 1.32, 0.0).add(screenRight.scale(panelRight ? 0.62 : -0.62));
      } else if (age < 414.0F) {
         float u = smoothStep((age - 354.0F) / 60.0F);
         Vec3 stevenLive = liveEntityPos(level, view.entityId6(), partialTick, stevenPos);
         Vec3 p0 = lineCenter.add(dir.scale(8.5)).add(right.scale(4.2)).add(0.0, 3.0, 0.0);
         Vec3 p1 = lineCenter.add(dir.scale(10.0)).subtract(right.scale(3.5)).add(0.0, 3.6, 0.0);
         camPos = ensureAboveGround(level, p0.lerp(p1, (double)u), 1.3);
         lookTarget = stevenLive.add(0.0, 1.55, 0.0).lerp(packCenter.add(0.0, 1.5, 0.0), (double)u);
      } else {
         float u = smoothStep((age - 414.0F) / 36.0F);
         Vec3 p0 = packCenter.add(dir.scale(9.5)).add(right.scale(5.2)).add(0.0, 2.2, 0.0);
         Vec3 p1 = packCenter.add(dir.scale(14.0)).add(right.scale(3.0)).add(0.0, 3.0, 0.0);
         camPos = ensureAboveGround(level, p0.lerp(p1, (double)u), 1.3);
         lookTarget = packCenter.add(dir.scale(3.0)).add(0.0, 1.4, 0.0);
      }

      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   private static Vec3 computeRaceStartPackCenter(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, Vec3 fallback
   ) {
      double sx = 0.0;
      double sy = 0.0;
      double sz = 0.0;
      int count = 0;
      for (int slot = 0; slot < 6; slot++) {
         int id = view.entityIdForSlot(slot);
         if (id >= 0) {
            Entity e = level.getEntity(id);
            if (e != null && e.isAlive()) {
               Vec3 p = e.getPosition(partialTick);
               sx += p.x;
               sy += p.y;
               sz += p.z;
               count++;
            }
         }
      }
      return count == 0 ? fallback : new Vec3(sx / (double)count, sy / (double)count, sz / (double)count);
   }

   private static Vec3 liveEntityPos(Level level, int entityId, float partialTick, Vec3 fallback) {
      if (entityId >= 0) {
         Entity e = level.getEntity(entityId);
         if (e != null && e.isAlive()) {
            return e.getPosition(partialTick);
         }
      }
      return fallback;
   }

   // =========================================================================
   // ESCENA 11: TRAMO FINAL DE LA CARRERA STEEL BALL RUN (MONTAJE ANIME 35MM)
   // =========================================================================

   private static Vec3 riderFacePos(Vec3 horsePos, Vec3 dir) {
      return horsePos.add(dir.scale(0.28)).add(0.0, 2.02, 0.0);
   }

   private static Vec3[] buildFaceCloseUp(
      Level level, Vec3 horsePos, Vec3 dir, Vec3 right, float sideSign, double distStart, double distEnd, float u, float age
   ) {
      Vec3 face = riderFacePos(horsePos, dir);
      float angleDeg = sideSign * Mth.lerp(u, 26.0F, 15.0F);
      double dist = Mth.lerp((double)u, distStart, distEnd);
      double rad = (double)angleDeg * 0.017453292519943295;
      double tremor = 0.032 * Math.sin((double)(age * 0.62F));
      Vec3 desired = face
         .add(dir.scale(Math.cos(rad) * dist))
         .add(right.scale(Math.sin(rad) * dist))
         .add(0.0, -0.14 + tremor, 0.0);
      Vec3 safeCam = ensureAboveGround(level, desired, 1.0);
      return new Vec3[]{safeCam, face};
   }

   private static CameraTransform buildScene11RaceFinishShot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float age
   ) {
      Vec3 trackStart = view.anchorA();
      Vec3 finishVec = view.anchorB();
      Vec3 dir = normalizeXZ(view.anchorC(), normalizeXZ(finishVec.subtract(trackStart), new Vec3(0.0, 0.0, 1.0)));
      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);

      int winnerSlot = Mth.clamp(view.extraFlags(), 0, 5);
      int rival1Slot = (winnerSlot + 1) % 6;
      int rival2Slot = (winnerSlot + 2) % 6;
      double fallbackS = Mth.clamp((double)(age / 1750.0F), 0.0, 1.0) * 810.0;
      Vec3 fallbackPos = trackStart.add(dir.scale(fallbackS));
      Vec3 winnerPos = liveEntityPos(level, view.entityIdForSlot(winnerSlot), partialTick, fallbackPos);
      Vec3 packPos = computeFinalePackCenter(level, view, partialTick, winnerSlot, age >= 1440.0F, fallbackPos);

      Vec3 camPos;
      Vec3 lookTarget;
      if (age < 150.0F) {
         // 1) Toma frontal 35mm abriendo hacia la estampida de 6 caballos
         float u = smoothStep(age / 150.0F);
         camPos = packPos
            .add(dir.scale(Mth.lerp((double)u, 19.0, 10.5)))
            .add(right.scale(Mth.lerp((double)u, -3.2, 4.4)))
            .add(0.0, Mth.lerp((double)u, 6.8, 2.05), 0.0);
         lookTarget = packPos.add(0.0, 1.75, 0.0);
      } else if (age < 270.0F) {
         // 2) Travelling lateral a ras de pista siguiendo cascos y costados
         float u = smoothStep((age - 150.0F) / 120.0F);
         double bob = 0.045 * Math.sin((double)(age * 0.55F));
         camPos = packPos
            .add(dir.scale(Mth.lerp((double)u, 3.8, -2.2)))
            .add(right.scale(7.2))
            .add(0.0, 1.45 + bob, 0.0);
         lookTarget = packPos.add(dir.scale(Mth.lerp((double)u, 0.4, 1.6))).add(0.0, 1.70, 0.0);
      } else if (age < 365.0F) {
         // 3) Primer plano rostro esforzandose — Jugador / Johnny (slot 0)
         Vec3 horse0 = liveEntityPos(level, view.entityIdForSlot(0), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse0, dir, right, 1.0F, 1.78, 1.48, smoothStep((age - 270.0F) / 95.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 455.0F) {
         // 4) Primer plano rostro esforzandose — Gyro Zeppeli (slot 1)
         Vec3 horse1 = liveEntityPos(level, view.entityIdForSlot(1), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse1, dir, right, -1.0F, 1.76, 1.48, smoothStep((age - 365.0F) / 90.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 545.0F) {
         // 5) Primer plano rostro esforzandose — Diego Brando (slot 2)
         Vec3 horse2 = liveEntityPos(level, view.entityIdForSlot(2), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse2, dir, right, 1.0F, 1.72, 1.44, smoothStep((age - 455.0F) / 90.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 665.0F) {
         // 6) Contrapicado dramatico a nivel de cascos mirando arriba al peloton
         float u = smoothStep((age - 545.0F) / 120.0F);
         camPos = packPos
            .add(dir.scale(Mth.lerp((double)u, 7.6, 5.2)))
            .subtract(right.scale(Mth.lerp((double)u, 3.8, 2.4)))
            .add(0.0, 0.88, 0.0);
         lookTarget = packPos.add(0.0, 1.95, 0.0);
      } else if (age < 745.0F) {
         // 7) Primer plano rostro esforzandose — Fuko (slot 3)
         Vec3 horse3 = liveEntityPos(level, view.entityIdForSlot(3), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse3, dir, right, -1.0F, 1.72, 1.46, smoothStep((age - 665.0F) / 80.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 825.0F) {
         // 8) Primer plano rostro esforzandose — Yefri (slot 4)
         Vec3 horse4 = liveEntityPos(level, view.entityIdForSlot(4), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse4, dir, right, 1.0F, 1.72, 1.46, smoothStep((age - 745.0F) / 80.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 905.0F) {
         // 9) Primer plano rostro esforzandose — Silas Vance (slot 5)
         Vec3 horse5 = liveEntityPos(level, view.entityIdForSlot(5), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, horse5, dir, right, -1.0F, 1.72, 1.44, smoothStep((age - 825.0F) / 80.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 1055.0F) {
         // 10) Persecucion trasera descendente entre el polvo hacia la recta final
         float u = smoothStep((age - 905.0F) / 150.0F);
         camPos = packPos
            .subtract(dir.scale(Mth.lerp((double)u, 8.6, 5.8)))
            .add(right.scale(Mth.lerp((double)u, 3.8, -2.0)))
            .add(0.0, Mth.lerp((double)u, 3.8, 2.2), 0.0);
         lookTarget = packPos.add(dir.scale(10.0)).add(0.0, 1.85, 0.0);
      } else if (age < 1180.0F) {
         // 11) Duelo lateral cabeza a cabeza antes del drop del minuto 1
         float u = smoothStep((age - 1055.0F) / 125.0F);
         Vec3 rPos = liveEntityPos(level, view.entityIdForSlot(rival1Slot), partialTick, packPos);
         Vec3 mid = winnerPos.lerp(rPos, 0.5);
         camPos = mid
            .add(dir.scale(Mth.lerp((double)u, 4.4, 5.2)))
            .add(right.scale(Mth.lerp((double)u, -4.6, 4.2)))
            .add(0.0, 1.65, 0.0);
         lookTarget = riderFacePos(winnerPos, dir).lerp(riderFacePos(rPos, dir), 0.45);
      } else if (age < 1245.0F) {
         // 12) MINUTO 1:00 CLIMAX JOJO — Barrido frontal rapido de todo el peloton
         float u = smoothStep((age - 1180.0F) / 65.0F);
         camPos = packPos
            .add(dir.scale(Mth.lerp((double)u, 6.2, 5.0)))
            .add(right.scale(Mth.lerp((double)u, -3.4, 3.2)))
            .add(0.0, 1.50, 0.0);
         lookTarget = packPos.add(0.0, 1.85, 0.0);
      } else if (age < 1310.0F) {
         // 13) Corte rapido al rostro del rival 1 presionando al maximo
         Vec3 r1 = liveEntityPos(level, view.entityIdForSlot(rival1Slot), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, r1, dir, right, -1.0F, 1.52, 1.32, smoothStep((age - 1245.0F) / 65.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 1375.0F) {
         // 14) Corte rapido al rostro del rival 2 sin ceder
         Vec3 r2 = liveEntityPos(level, view.entityIdForSlot(rival2Slot), partialTick, packPos);
         Vec3[] shotPair = buildFaceCloseUp(level, r2, dir, right, 1.0F, 1.52, 1.32, smoothStep((age - 1310.0F) / 65.0F), age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 1440.0F) {
         // 15) Corte extremo de determinacion en los ojos del #1 antes de romper el limite
         float u = smoothStep((age - 1375.0F) / 65.0F);
         Vec3[] shotPair = buildFaceCloseUp(level, winnerPos, dir, right, 1.0F, 1.58, 1.26, u, age);
         camPos = shotPair[0];
         lookTarget = shotPair[1];
      } else if (age < 1505.0F) {
         // 16) Explosion de rebase lateral: el #1 acelera dejando atras al grupo
         float u = smoothStep((age - 1440.0F) / 65.0F);
         camPos = winnerPos
            .add(dir.scale(Mth.lerp((double)u, 3.2, 4.4)))
            .add(right.scale(Mth.lerp((double)u, 3.6, -3.2)))
            .add(0.0, Mth.lerp((double)u, 1.45, 1.75), 0.0);
         lookTarget = winnerPos.add(0.0, 1.65, 0.0);
      } else if (age < 1575.0F) {
         // 17) Carga heroica frontal 3/4 viendo al #1 escaparse con el viento organico
         float u = smoothStep((age - 1505.0F) / 70.0F);
         camPos = winnerPos
            .add(dir.scale(Mth.lerp((double)u, 5.0, 4.2)))
            .subtract(right.scale(Mth.lerp((double)u, 2.6, 1.8)))
            .add(0.0, 1.35, 0.0);
         lookTarget = winnerPos.add(0.0, 1.78, 0.0);
      } else if (age < 1645.0F) {
         // 18) Foto finish junto al arco de la Meta cuando el #1 cruza en primer lugar
         float u = smoothStep((age - 1575.0F) / 70.0F);
         camPos = finishVec
            .subtract(dir.scale(Mth.lerp((double)u, 5.2, -3.8)))
            .add(right.scale(Mth.lerp((double)u, 4.0, 3.2)))
            .add(0.0, Mth.lerp((double)u, 1.45, 1.95), 0.0);
         lookTarget = winnerPos.add(0.0, 1.78, 0.0);
      } else {
         // 19) Orbita triunfal 35mm perfectamente encuadrada (cabeza y caballo completos dentro de barras)
         float u = smoothStep((age - 1645.0F) / 105.0F);
         camPos = orbitPos(
            winnerPos,
            dir,
            right,
            Mth.lerp(u, 24.0F, 92.0F),
            Mth.lerp((double)u, 5.4, 6.3),
            Mth.lerp((double)u, 2.35, 2.80)
         );
         lookTarget = winnerPos.add(0.0, 1.98, 0.0);
      }

      camPos = ensureAboveGround(level, camPos, 1.15);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   private static Vec3 computeFinalePackCenter(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, int winnerSlot, boolean excludeWinner, Vec3 fallback
   ) {
      double sx = 0.0;
      double sy = 0.0;
      double sz = 0.0;
      int count = 0;
      for (int slot = 0; slot < 6; slot++) {
         if (excludeWinner && slot == winnerSlot) {
            continue;
         }
         int id = view.entityIdForSlot(slot);
         if (id >= 0) {
            Entity e = level.getEntity(id);
            if (e != null && e.isAlive()) {
               Vec3 p = e.getPosition(partialTick);
               sx += p.x;
               sy += p.y;
               sz += p.z;
               count++;
            }
         }
      }
      return count == 0 ? fallback : new Vec3(sx / (double)count, sy / (double)count, sz / (double)count);
   }

   // =========================================================================
   // ESCENA 4: LLEGADA A LA ALDEA DEL TRAYECTO (HABITANTES ANIMANDO + SILAS)
   // =========================================================================

   private static CameraTransform buildScene4VillageArrivalShot(
      Level level, RaceCinematicClientState.ActiveView view, float partialTick, float progress
   ) {
      Vec3 village = view.anchorA();
      Vec3 entry = view.anchorB();
      Vec3 silasPos = view.anchorC();
      Entity silas = view.entityId3() >= 0 ? level.getEntity(view.entityId3()) : null;
      if (silas != null && silas.isAlive()) {
         silasPos = silas.getPosition(partialTick);
      }

      Vec3 approachDir = normalizeXZ(entry.subtract(village), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-approachDir.z, 0.0, approachDir.x);

      Vec3 k0 = village.subtract(approachDir.scale(14.0)).add(right.scale(16.0)).add(0.0, 19.0, 0.0);
      Vec3 k1 = village.add(approachDir.scale(6.0)).add(right.scale(11.0)).add(0.0, 6.2, 0.0);
      Vec3 k2 = village.add(approachDir.scale(12.0)).subtract(right.scale(6.0)).add(0.0, 3.0, 0.0);
      Vec3 k3 = silasPos.add(approachDir.scale(4.6)).add(right.scale(1.6)).add(0.0, 1.9, 0.0);

      Vec3 camPos = ensureAboveGround(level, evalPolylineSpline(new Vec3[]{k0, k1, k2, k3}, smoothStep(progress)), 1.5);
      Vec3 ridersLive = computeLiveRidersCenter(level, view, partialTick, progress, entry, village);
      Vec3 villageLook = village.add(0.0, 1.5, 0.0);
      Vec3 ridersLook = ridersLive.add(0.0, 1.7, 0.0);
      Vec3 silasLook = silasPos.add(0.0, 1.55, 0.0);

      Vec3 lookTarget;
      if (progress < 0.30F) {
         float t = smoothStep(progress / 0.30F);
         lookTarget = villageLook.lerp(ridersLook, (double)t);
      } else if (progress < 0.64F) {
         lookTarget = ridersLook;
      } else if (progress < 0.78F) {
         float t = smoothStep((progress - 0.64F) / 0.14F);
         lookTarget = ridersLook.lerp(silasLook, (double)t);
      } else {
         lookTarget = silasLook;
      }

      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   // =========================================================================
   // ESCENA 5: ENCUENTRO CON GYRO ZEPPELI
   // =========================================================================

   private static CameraTransform buildScene5GyroMeetShot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float progress
   ) {
      Vec3 gyroPos = view.anchorA();
      Entity gyro = view.entityId0() >= 0 ? level.getEntity(view.entityId0()) : null;
      if (gyro != null && gyro.isAlive()) {
         gyroPos = gyro.getPosition(partialTick);
      }
      Vec3 playerPos = player.getPosition(partialTick);
      Vec3 dirToGyro = normalizeXZ(gyroPos.subtract(playerPos), new Vec3(1.0, 0.0, 0.0));
      Vec3 right = new Vec3(-dirToGyro.z, 0.0, dirToGyro.x);

      Vec3 k0 = playerPos.subtract(dirToGyro.scale(2.4)).add(right.scale(1.4)).add(0.0, 1.75, 0.0);
      Vec3 k1 = gyroPos.subtract(dirToGyro.scale(3.6)).add(right.scale(2.2)).add(0.0, 1.9, 0.0);
      Vec3 k2 = gyroPos.subtract(dirToGyro.scale(2.7)).subtract(right.scale(1.1)).add(0.0, 1.65, 0.0);
      Vec3 k3 = gyroPos.subtract(dirToGyro.scale(2.2)).add(right.scale(0.55)).add(0.0, 1.55, 0.0);

      Vec3 desired = evalPolylineSpline(new Vec3[]{k0, k1, k2, k3}, smoothStep(progress));
      Vec3 camPos = clipCamera(level, player, gyroPos.add(0.0, 1.4, 0.0), desired);
      Vec3 lookTarget = gyroPos.add(0.0, 1.45, 0.0);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   // =========================================================================
   // ESCENA 6: TRAICION DE SILAS VANCE (JOJO POSE + KANJIS)
   // =========================================================================

   private static CameraTransform buildScene6SilasBetrayalShot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float age, float progress
   ) {
      Vec3 silasPos = view.anchorA();
      Entity silas = view.entityId0() >= 0 ? level.getEntity(view.entityId0()) : null;
      if (silas != null && silas.isAlive()) {
         silasPos = silas.getPosition(partialTick);
      }
      Vec3 playerPos = player.getPosition(partialTick);
      Vec3 dirToSilas = normalizeXZ(silasPos.subtract(playerPos), new Vec3(0.0, 0.0, 1.0));
      Vec3 toPlayer = dirToSilas.scale(-1.0);
      Vec3 right = new Vec3(-dirToSilas.z, 0.0, dirToSilas.x);

      Vec3 lookTarget = silasPos.add(0.0, 1.32, 0.0);
      Vec3 desired;
      if (age < 55.0F) {
         float t = smoothStep(age / 55.0F);
         Vec3 p0 = playerPos.subtract(dirToSilas.scale(1.8)).add(right.scale(1.1)).add(0.0, 1.75, 0.0);
         Vec3 p1 = silasPos.add(toPlayer.scale(3.1)).add(right.scale(0.85)).add(0.0, 1.45, 0.0);
         desired = p0.lerp(p1, (double)t);
      } else {
         float poseT = Mth.clamp((age - 55.0F) / 125.0F, 0.0F, 1.0F);
         double angle = Mth.lerp((double)smoothStep(poseT), -0.45, 0.65);
         double dist = Mth.lerp((double)poseT, 2.75, 3.25);
         double height = Mth.lerp((double)poseT, 0.72, 1.35);
         Vec3 offsetDir = toPlayer.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
         desired = silasPos.add(offsetDir.scale(dist)).add(0.0, height, 0.0);
         if (age >= 80.0F && age < 90.0F) {
            float localAge = age - 80.0F;
            float amp = (float)(0.12 * Math.exp(-((double)localAge / 10.0) * 4.2));
            desired = desired.add(right.scale((double)(Mth.sin(age * 3.6F) * amp))).add(0.0, (double)(Mth.cos(age * 4.2F) * amp * 0.75F), 0.0);
         }
      }

      Vec3 camPos = clipCamera(level, player, lookTarget, desired);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   // =========================================================================
   // ESCENA 7: DESCUBRIMIENTO DE LA ALDEA SBR (KANJIS MORADOS DE MISTERIO)
   // =========================================================================

   private static CameraTransform buildScene7StartVillageDiscoveryShot(
      Level level, RaceCinematicClientState.ActiveView view, float progress
   ) {
      Vec3 village = view.anchorA();
      Vec3 approach = normalizeXZ(view.anchorB().subtract(village), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-approach.z, 0.0, approach.x);

      Vec3 k0 = village.add(approach.scale(22.0)).add(right.scale(14.0)).add(0.0, 18.0, 0.0);
      Vec3 k1 = village.add(approach.scale(8.0)).add(right.scale(18.0)).add(0.0, 12.0, 0.0);
      Vec3 k2 = village.subtract(approach.scale(12.0)).add(right.scale(10.0)).add(0.0, 8.5, 0.0);
      Vec3 k3 = village.subtract(approach.scale(16.0)).subtract(right.scale(8.0)).add(0.0, 5.0, 0.0);

      Vec3 camPos = ensureAboveGround(level, evalPolylineSpline(new Vec3[]{k0, k1, k2, k3}, smoothStep(progress)), 2.5);
      Vec3 lookTarget = village.add(0.0, 2.6, 0.0);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   // =========================================================================
   // ESCENA 8: EVOLUCION A TUSK ACT 2 (PACING DE 4 TIEMPOS CON RESPIRO JOJO)
   // =========================================================================

   private static CameraTransform buildScene8TuskAct2Shot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float age
   ) {
      Vec3 horsePos = player.getPosition(partialTick);
      if (view.entityId1() >= 0) {
         Entity h = level.getEntity(view.entityId1());
         if (h != null && h.isAlive()) {
            horsePos = h.getPosition(partialTick);
         }
      }
      Vec3 riderEyePos = player.getEyePosition(partialTick);
      double eyeOffsetY = Math.max(2.15, riderEyePos.y - horsePos.y);
      riderEyePos = new Vec3(horsePos.x, horsePos.y + eyeOffsetY, horsePos.z);

      Vec3 forward = normalizeXZ(view.anchorB(), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 handRestPos = riderEyePos.add(forward.scale(0.46)).add(right.scale(0.32)).add(0.0, -0.34, 0.0);
      Vec3 handAimPos = riderEyePos.add(forward.scale(0.76)).add(right.scale(0.29)).add(0.0, -0.20, 0.0);

      float sec = age / 20.0F;
      float p1End = TuskAct2CinematicTiming.PHASE1_END;
      float p2End = TuskAct2CinematicTiming.PHASE2_END;
      float p3End = TuskAct2CinematicTiming.PHASE3_END;

      Vec3 faceStartCam = riderEyePos.add(right.scale(0.88)).add(forward.scale(1.22)).add(0.0, 0.03, 0.0);
      Vec3 faceEndCam = riderEyePos.add(right.scale(0.74)).add(forward.scale(1.02)).add(0.0, 0.01, 0.0);
      Vec3 faceLook = riderEyePos.add(0.0, -0.02, 0.0);

      Vec3 handCloseCam = handRestPos.add(right.scale(0.86)).add(forward.scale(0.64)).add(0.0, 0.04, 0.0);

      Vec3 desired;
      Vec3 lookTarget;
      if (sec < p1End) {
         // 1. EL RESPIRO Y DETERMINACION (0.0s -> 2.5s):
         // Primer plano 3/4 cerrado a la cara con slow push-in suave (sin temblor; el hocico nunca tapa el rostro)
         float u = smoothStep(sec / Math.max(0.1F, TuskAct2CinematicTiming.FACE_HOLD_SECONDS));
         desired = faceStartCam.lerp(faceEndCam, (double)u);
         lookTarget = faceLook;
      } else if (sec < p2End) {
         // 2. ACTIVACION DEL STAND (2.5s -> 4.5s):
         // Paneo suave Bezier del rostro hacia la mano derecha + pausa dramatica (~0.6s) sobre las unas girando
         float panDur = Math.max(0.35F, TuskAct2CinematicTiming.STAND_ACTIVATE_SECONDS - TuskAct2CinematicTiming.STAND_HAND_HOLD_SECONDS);
         float localSec = sec - p1End;
         if (localSec < panDur) {
            float u = smoothStep(localSec / panDur);
            Vec3 p1 = faceEndCam.add(right.scale(0.16)).subtract(forward.scale(0.10)).add(0.0, -0.10, 0.0);
            Vec3 p2 = handCloseCam.add(right.scale(0.12)).add(forward.scale(0.08)).add(0.0, 0.08, 0.0);
            desired = evalCubicBezier(faceEndCam, p1, p2, handCloseCam, (double)u);
            lookTarget = faceLook.lerp(handRestPos, (double)u);
         } else {
            float holdT = smoothStep((localSec - panDur) / Math.max(0.1F, TuskAct2CinematicTiming.STAND_HAND_HOLD_SECONDS));
            desired = handCloseCam.add(right.scale(-0.02 * (double)holdT));
            lookTarget = handRestPos;
         }
      } else if (sec < p3End) {
         // 3. PERFIL LATERAL DERECHO + ACERCAMIENTO AL DISPARO (4.5s -> 6.8s):
         // Primer tramo muestra caballo completo + jugador + Rectangulo Dorado en el costado derecho (+right);
         // segundo tramo acerca la camara antes de generar el disparo ahi mismo.
         float localRatio = Mth.clamp((sec - p2End) / Math.max(0.1F, TuskAct2CinematicTiming.AIM_HOLD_SECONDS), 0.0F, 1.0F);
         Vec3 horseRiderCenter = horsePos.add(forward.scale(0.08)).add(0.0, 1.38, 0.0);
         Vec3 zoomFocus = riderEyePos.add(forward.scale(0.28)).add(0.0, -0.18, 0.0);
         Vec3 wideStart = horsePos.add(right.scale(4.85)).add(forward.scale(0.18)).add(0.0, 1.42, 0.0);
         Vec3 wideEnd = horsePos.add(right.scale(4.60)).add(forward.scale(0.12)).add(0.0, 1.45, 0.0);
         if (localRatio < 0.55F) {
            float holdT = smoothStep(localRatio / 0.55F);
            desired = wideStart.lerp(wideEnd, (double)holdT);
            lookTarget = horseRiderCenter;
         } else {
            float zoomT = smoothStep((localRatio - 0.55F) / 0.45F);
            Vec3 p1 = horsePos.add(right.scale(4.05)).add(forward.scale(0.36)).add(0.0, Mth.lerp(0.35, 1.45, eyeOffsetY + 0.02), 0.0);
            Vec3 p2 = horsePos.add(right.scale(3.35)).add(forward.scale(0.64)).add(0.0, Mth.lerp(0.75, 1.45, eyeOffsetY + 0.02), 0.0);
            Vec3 p3 = horsePos.add(right.scale(2.85)).add(forward.scale(0.85)).add(0.0, eyeOffsetY + 0.02, 0.0);
            desired = evalCubicBezier(wideEnd, p1, p2, p3, (double)zoomT);
            lookTarget = horseRiderCenter.lerp(zoomFocus, (double)zoomT);
         }

         float shakeAmp = Mth.lerp(localRatio, 0.003F, 0.014F);
         desired = desired
            .add(forward.scale((double)(Mth.sin(sec * 44.0F) * shakeAmp)))
            .add(0.0, (double)(Mth.cos(sec * 52.0F) * shakeAmp * 0.75F), 0.0);
      } else {
         // 4. CLIMAX / DISPARO EN COSTADO DERECHO (6.8s en adelante):
         // Parte exactamente del acercamiento derecho para generar el disparo y acompanar la aparicion de Tusk ACT 2
         float localSec = sec - p3End;
         float orbitSpan = Math.max(0.5F, TuskAct2CinematicTiming.CLIMAX_SECONDS - TuskAct2CinematicTiming.HIT_STOP_SECONDS - 0.35F);
         float orbitT = localSec < TuskAct2CinematicTiming.HIT_STOP_SECONDS
            ? 0.0F
            : smoothStep((localSec - TuskAct2CinematicTiming.HIT_STOP_SECONDS) / orbitSpan);
         Vec3 p0 = horsePos.add(right.scale(2.85)).add(forward.scale(0.85)).add(0.0, eyeOffsetY + 0.02, 0.0);
         Vec3 p1 = horsePos.add(right.scale(3.35)).add(forward.scale(1.55)).add(0.0, eyeOffsetY + 0.14, 0.0);
         Vec3 p2 = horsePos.add(right.scale(3.55)).add(forward.scale(1.15)).add(0.0, eyeOffsetY + 0.24, 0.0);
         Vec3 p3 = horsePos.add(right.scale(3.35)).add(forward.scale(0.45)).add(0.0, eyeOffsetY + 0.30, 0.0);
         desired = evalCubicBezier(p0, p1, p2, p3, (double)orbitT);
         if (localSec < 0.90F) {
            float shakeAmp = (float)(0.095 * Math.exp((double)(-localSec * 4.0F)));
            desired = desired
               .add(right.scale((double)(Mth.sin(sec * 42.0F) * shakeAmp)))
               .add(0.0, (double)(Mth.cos(sec * 51.0F) * shakeAmp * 0.72F), 0.0);
         }
         lookTarget = riderEyePos.add(forward.scale(0.18)).add(right.scale(0.16)).add(0.0, -0.04, 0.0);
      }

      Vec3 camPos = clipCamera(level, player, lookTarget, desired);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   private static Vec3 evalCubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double u = Mth.clamp(t, 0.0, 1.0);
      double inv = 1.0 - u;
      double b0 = inv * inv * inv;
      double b1 = 3.0 * inv * inv * u;
      double b2 = 3.0 * inv * u * u;
      double b3 = u * u * u;
      return new Vec3(
         p0.x * b0 + p1.x * b1 + p2.x * b2 + p3.x * b3,
         p0.y * b0 + p1.y * b1 + p2.y * b2 + p3.y * b3,
         p0.z * b0 + p1.z * b1 + p2.z * b2 + p3.z * b3
      );
   }

   // =========================================================================
   // ESCENA 9: EVOLUCION A TUSK ACT 3 (CONTRAPICADO -> DETERMINACION -> TEMPLO -> AGUJERO)
   // =========================================================================

   private static CameraTransform buildScene9TuskAct3Shot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float age
   ) {
      Vec3 center = view.anchorA();
      Vec3 forward = normalizeXZ(view.anchorB(), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      float sign = view.entityId1() != 0 ? 1.0F : -1.0F;

      Vec3 desired;
      Vec3 lookTarget;
      if (age < 44.0F) {
         // Beat 1: Contrapicado bajo enfocado en la cara del jugador sentado sintiendose acorralado
         float t = smoothStep(age / 44.0F);
         float angleDeg = Mth.lerp(t, 20.0F, 6.0F) * sign;
         double dist = Mth.lerp((double)t, 1.95, 1.55);
         double h = Mth.lerp((double)t, 0.34, 0.46);
         double swaySide = (double)(Mth.sin(age * 0.22F) * 0.025F);
         double swayUp = (double)(Mth.cos(age * 0.27F) * 0.018F);
         desired = orbitPos(center, forward, right, angleDeg, dist, h + swayUp).add(right.scale(swaySide));
         lookTarget = center.add(0.0, Mth.lerp((double)t, 1.08, 1.12), 0.0);
      } else if (age < 80.0F) {
         // Beat 2: Contrapicado mientras sacude la cabeza para despejar su mente (kanjis aparecen lento)
         float t = smoothStep((age - 44.0F) / 36.0F);
         float angleDeg = Mth.lerp(t, 6.0F, -3.0F) * sign;
         double dist = Mth.lerp((double)t, 1.55, 1.42);
         double h = Mth.lerp((double)t, 0.46, 0.66);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         lookTarget = center.add(0.0, Mth.lerp((double)t, 1.12, 1.15), 0.0);
      } else if (age < 116.0F) {
         // Beat 3: Primer plano frontal epico al rostro cuando enciende la llama azul de Determinacion
         float t = smoothStep((age - 80.0F) / 36.0F);
         float settleT = smoothStep((age - 80.0F) / 6.0F);
         float angleDeg = Mth.lerp(settleT, -3.0F, 0.0F) * sign;
         double dist = Mth.lerp((double)t, 1.38, 1.14);
         double h = Mth.lerp((double)settleT, 0.66, 1.06);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         if (age >= 84.0F && age < 94.0F) {
            float localIgnite = age - 84.0F;
            float amp = (float)(0.032 * Math.exp(-((double)localIgnite / 10.0) * 3.8));
            desired = desired.add(right.scale((double)(Mth.sin(age * 3.5F) * amp)))
               .add(0.0, (double)(Mth.cos(age * 4.1F) * amp * 0.8), 0.0);
         }
         lookTarget = center.add(0.0, Mth.lerp((double)t, 1.13, 1.16), 0.0);
      } else if (age < 158.0F) {
         // Beat 4: Plano FRONTAL puro retrocediendo para encuadrar su rostro en llamas y el brazo apuntando a su sien
         float t = smoothStep((age - 116.0F) / 42.0F);
         float angleDeg = 0.0F;
         double dist = Mth.lerp((double)t, 1.14, 2.18);
         double h = Mth.lerp((double)t, 1.06, 1.04);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         if (age >= 142.0F) {
            float tension = ((age - 142.0F) / 16.0F) * 0.018F;
            desired = desired.add(right.scale((double)(Mth.sin(age * 2.9F) * tension)))
               .add(0.0, (double)(Mth.cos(age * 3.3F) * tension), 0.0);
         }
         lookTarget = center.add(right.scale(0.06 * sign)).add(0.0, 1.08, 0.0);
      } else if (age < 174.0F) {
         // Beat 5a: Disparo a su sien y retroceso vistos DE FRENTE antes de entrar al agujero
         float localAge = age - 158.0F;
         float shotT = smoothStep(localAge / 16.0F);
         float angleDeg = Mth.lerp(shotT, 0.0F, 8.0F) * sign;
         double dist = Mth.lerp((double)shotT, 2.18, 2.40);
         double h = Mth.lerp((double)shotT, 1.04, 1.18);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         if (localAge < 11.0F) {
            float amp = (float)(0.16 * Math.exp(-((double)localAge / 11.0) * 4.2));
            desired = desired.add(right.scale((double)(Mth.sin(age * 3.8F) * amp)))
               .add(forward.scale((double)(Mth.cos(age * 4.2F) * amp * 0.5F)))
               .add(0.0, (double)(Mth.sin(age * 4.7F) * amp * 0.8F), 0.0);
         }
         lookTarget = center.add(right.scale(Mth.lerp((double)shotT, 0.06, 0.0) * sign)).add(0.0, Mth.lerp((double)shotT, 1.08, 1.02), 0.0);
      } else if (age < 200.0F) {
         // Beat 5b: Grua espiral rapida mirando hacia abajo al agujero de rotacion
         float localAge = age - 174.0F;
         float holeT = smoothStep(localAge / 26.0F);
         float angleDeg = Mth.lerp(holeT, 8.0F, 98.0F) * sign;
         double dist = Mth.lerp((double)holeT, 2.40, 3.08);
         double h = Mth.lerp((double)holeT, 1.18, 2.98);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         lookTarget = center.add(0.0, Mth.lerp((double)holeT, 1.02, 0.16), 0.0);
      } else {
         // Beat 6: Corte contrapicado a ras de suelo + barrido heroico al emerger sentado junto a Tusk ACT 3
         float localAge = age - 200.0F;
         float t = smoothStep(localAge / 60.0F);
         float angleDeg = Mth.lerp(t, 58.0F, -30.0F) * sign;
         double dist = Mth.lerp((double)t, 2.60, 3.50);
         double h = Mth.lerp((double)t, 0.46, 1.48);
         desired = orbitPos(center, forward, right, angleDeg, dist, h);
         if (localAge < 12.0F) {
            float amp = (float)(0.15 * Math.exp(-((double)localAge / 12.0) * 4.5));
            desired = desired.add(right.scale((double)(Mth.sin(age * 3.4F) * amp)))
               .add(0.0, (double)(Mth.cos(age * 4.1F) * amp * 0.85F), 0.0);
         }
         lookTarget = center.add(0.0, Mth.lerp((double)t, 0.65, 1.12), 0.0);
      }

      Vec3 camPos = clipCamera(level, player, lookTarget, desired);
      float[] angles = lookAt(camPos, lookTarget, 0.0F);
      return new CameraTransform(camPos, angles[0], angles[1]);
   }

   private static float computeScene9DutchRoll(float age) {
      if (age < 44.0F) {
         return -5.5F * smoothStep(age / 20.0F);
      } else if (age < 80.0F) {
         return Mth.lerp(smoothStep((age - 44.0F) / 36.0F), -5.5F, 0.0F);
      } else if (age < 116.0F) {
         if (age >= 84.0F && age < 92.0F) {
            float localIgnite = age - 84.0F;
            return (1.0F - localIgnite / 8.0F) * 1.4F * Mth.sin(localIgnite * 2.1F);
         }
         return 0.0F;
      } else if (age < 158.0F) {
         return Mth.lerp(smoothStep((age - 116.0F) / 42.0F), 0.0F, 1.2F);
      } else if (age < 174.0F) {
         float localAge = age - 158.0F;
         float base = Mth.lerp(smoothStep(localAge / 16.0F), 1.2F, 0.0F);
         float kick = localAge < 10.0F ? (1.0F - localAge / 10.0F) * 3.6F * Mth.sin(localAge * 2.5F) : 0.0F;
         return base + kick;
      } else if (age < 200.0F) {
         float localAge = age - 174.0F;
         return Mth.lerp(smoothStep(localAge / 26.0F), 0.0F, -5.5F);
      } else {
         float localAge = age - 200.0F;
         float base = Mth.lerp(smoothStep(localAge / 48.0F), -5.0F, 0.0F);
         float kick = localAge < 10.0F ? (1.0F - localAge / 10.0F) * 3.2F * Mth.sin(localAge * 2.2F) : 0.0F;
         return base + kick;
      }
   }

   private static Vec3 orbitPos(Vec3 center, Vec3 forward, Vec3 right, float angleDeg, double dist, double height) {
      double rad = (double)angleDeg * 0.017453292519943295;
      return center.add(forward.scale(Math.cos(rad) * dist)).add(right.scale(Math.sin(rad) * dist)).add(0.0, height, 0.0);
   }

   // =========================================================================
   // ESCENA 10: DESPERTAR DE TUSK ACT 1
   // =========================================================================

   private static CameraTransform buildScene10TuskAct1Shot(
      Level level, LocalPlayer player, RaceCinematicClientState.ActiveView view, float partialTick, float age, float progress
   ) {
      Vec3 center = player.getPosition(partialTick);
      Vec3 forward = normalizeXZ(view.anchorB(), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);

      double dist = age < 42.0F ? Mth.lerp((double)(age / 42.0F), 2.4, 2.1) : Mth.lerp((double)((age - 42.0F) / 48.0F), 2.1, 3.15);
      double side = age < 42.0F ? 0.95 : Mth.lerp((double)((age - 42.0F) / 48.0F), 0.95, -0.45);
      Vec3 desired = center.add(forward.scale(dist)).add(right.scale(side)).add(0.0, 1.58, 0.0);
      Vec3 lookTarget = center.add(0.0, 1.32, 0.0);
      Vec3 camPos = clipCamera(level, player, lookTarget, desired);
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
