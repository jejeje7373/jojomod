package com.jojo.mod.client.animation;

import com.jojo.mod.cinematic.RaceFinaleTimeline;
import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.finale.RaceFinaleActorPool;
import com.jojo.mod.client.finale.RaceFinaleClientDirector;
import com.jojo.mod.mixin.client.HorseModelAccessor;
import com.jojo.mod.mob.HabitantEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;

/**
 * Poses procedurales para los actores y el jugador durante las cinematicas:
 * - Scene 3 & 11: Galope de caballos a maxima velocidad y poses de esfuerzo de los 6 jinetes.
 * - Scene 6: JoJo pose dramatica de Silas Vance.
 * - Scene 8: Punteria a dos manos montado a caballo para Tusk ACT 2 (un brazo apunta, el otro lo sostiene).
 * - Scene 9: Tension de auto-disparo para Tusk ACT 3.
 * - Scene 10: Despertar del brazo derecho para Tusk ACT 1.
 */
public final class CinematicEntityPose {
   private CinematicEntityPose() {
   }

   public static Snapshot apply(LivingEntity entity, EntityModel<?> entityModel, float partialTick) {
      if (entity == null) {
         return Snapshot.EMPTY;
      }

      if (RaceFinaleClientDirector.isActive()) {
         RaceFinaleActorPool pool = RaceFinaleClientDirector.getActorPool();
         float audioSec = RaceFinaleClientDirector.getAudioElapsedSeconds();
         if (entity instanceof Horse horse && entityModel instanceof HorseModel<?> && entityModel instanceof HorseModelAccessor acc) {
            int horseSlot = pool.findActorHorseSlot(horse);
            if (horseSlot >= 0) {
               return applyFinaleActorHorseGallopPose(acc, pool.getGallopPhase(horseSlot), audioSec, horseSlot == RaceFinaleClientDirector.getWinnerSlot());
            }
         }
         if (entityModel instanceof HumanoidModel<?> model) {
            int riderSlot = pool.findActorRiderSlot(entity);
            if (riderSlot >= 0) {
               if (riderSlot == 0 && entity instanceof Player p && ClientPlayerAnimationHandler.hasActiveRaceFinaleAnimation(p)) {
                  return Snapshot.EMPTY;
               }
               return applyFinaleActorJockeyPose(model, pool.getGallopPhase(riderSlot), audioSec, riderSlot, RaceFinaleClientDirector.getWinnerSlot());
            }
         }
      }

      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (entity instanceof Horse horse && entityModel instanceof HorseModel<?> && entityModel instanceof HorseModelAccessor acc) {
         if (view != null) {
            float age = RaceCinematicClientState.getAge(partialTick);
            int horseSlot = findRaceHorseSlot(view, horse, age);
            if (horseSlot >= 0) {
               return applyRaceGallopHorsePose(acc, view, horseSlot, age);
            }
         }
         return Snapshot.EMPTY;
      }

      if (!(entityModel instanceof HumanoidModel<?> model)) {
         return Snapshot.EMPTY;
      }

      if (view != null && view.sceneId() == 11 && entity.getVehicle() instanceof Horse mountedHorse) {
         int riderSlot = findFinaleHorseSlot(view, mountedHorse.getId());
         if (riderSlot >= 0) {
            return applyFinaleJockeyEffortPose(model, view, riderSlot, RaceCinematicClientState.getAge(partialTick));
         }
      }

      if (entity instanceof HabitantEntity habitant) {
         if (view != null && view.sceneId() == 6 && habitant.getId() == view.entityId0()) {
            return applySilasBetrayalChoreography(model, RaceCinematicClientState.getAge(partialTick));
         }
         if (habitant.isJojoPosing()) {
            return applySilasJojoPose(model, partialTick);
         }
      }

      if (view == null || !(entity instanceof Player player) || player.getId() != view.entityId0()) {
         return Snapshot.EMPTY;
      }

      float age = RaceCinematicClientState.getAge(partialTick);
      return switch (view.sceneId()) {
         case 8 -> applyTuskAct2HorseAimPose(model, player, age);
         case 9 -> applyTuskAct3BentArmMask(model, view, age);
         case 10 -> applyTuskAct1AwakenPose(model, age);
         default -> Snapshot.EMPTY;
      };
   }

   private static Snapshot applyTuskAct3BentArmMask(HumanoidModel<?> model, RaceCinematicClientState.ActiveView view, float age) {
      if (age < 114.0F || age >= 176.0F) {
         return Snapshot.EMPTY;
      }
      boolean firingRight = view.entityId1() != 0;
      List<PartSnapshot> hidden = new ArrayList<>(2);
      ModelPart arm = firingRight ? model.rightArm : model.leftArm;
      if (arm != null && arm.visible) {
         hidden.add(new PartSnapshot(arm));
         arm.visible = false;
      }
      if (model instanceof PlayerModel<?> pm) {
         ModelPart sleeve = firingRight ? pm.rightSleeve : pm.leftSleeve;
         if (sleeve != null && sleeve.visible) {
            hidden.add(new PartSnapshot(sleeve));
            sleeve.visible = false;
         }
      }
      return hidden.isEmpty() ? Snapshot.EMPTY : new Snapshot(hidden);
   }

   public static boolean shouldBoostLight(LivingEntity entity) {
      if (entity == null) {
         return false;
      }
      if (RaceFinaleClientDirector.isActive() && RaceFinaleClientDirector.getActorPool().isActor(entity)) {
         return true;
      }
      if (entity instanceof HabitantEntity habitant && habitant.isJojoPosing()) {
         return true;
      }
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view == null) {
         return false;
      }
      byte s = view.sceneId();
      if (s == 3 || s == 11) {
         if (entity instanceof Horse) {
            return true;
         }
         if (entity.getVehicle() instanceof Horse) {
            return true;
         }
         for (int slot = 0; slot <= 6; slot++) {
            if (entity.getId() == view.entityIdForSlot(slot)) {
               return true;
            }
         }
      }
      if (s == 6 && entity.getId() == view.entityId0()) {
         return true;
      }
      if (s == 8 && (entity.getId() == view.entityId0() || entity.getId() == view.entityId1())) {
         return true;
      }
      return (s == 9 || s == 10) && entity.getId() == view.entityId0();
   }

   private static int findFinaleHorseSlot(RaceCinematicClientState.ActiveView view, int entityId) {
      for (int slot = 0; slot < 6; slot++) {
         if (view.entityIdForSlot(slot) == entityId) {
            return slot;
         }
      }
      return -1;
   }

   private static int findRaceHorseSlot(RaceCinematicClientState.ActiveView view, Horse horse, float age) {
      if (view.sceneId() == 8 && horse.getId() == view.entityId1()) {
         return 0;
      }
      if (view.sceneId() == 11) {
         return findFinaleHorseSlot(view, horse.getId());
      }
      if (view.sceneId() == 3 && age >= 412.0F) {
         for (Entity passenger : horse.getPassengers()) {
            int slot = findFinaleHorseSlot(view, passenger.getId());
            if (slot >= 0) {
               return slot;
            }
         }
         if (horse.distanceToSqr(view.anchorA().x, horse.getY(), view.anchorA().z) <= 2500.0) {
            return Math.abs(horse.getId()) % 6;
         }
      }
      return -1;
   }

   private static float computeScene8GallopPhase(float sec) {
      float t = Math.max(0.0F, sec);
      float p3End = TuskAct2CinematicTiming.PHASE3_END;
      float hitStopEnd = p3End + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
      float fadeStart = Math.max(hitStopEnd + 0.1F, TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS);
      float normalOmega = 13.0F;
      float hitStopOmega = 0.55F;
      float slowMoOmega = 3.20F;
      if (t <= p3End) {
         return t * normalOmega;
      }
      float base = p3End * normalOmega;
      if (t <= hitStopEnd) {
         return base + (t - p3End) * hitStopOmega;
      }
      base += (hitStopEnd - p3End) * hitStopOmega;
      if (t <= fadeStart) {
         return base + (t - hitStopEnd) * slowMoOmega;
      }
      base += (fadeStart - hitStopEnd) * slowMoOmega;
      return base + (t - fadeStart) * normalOmega;
   }

   private static Snapshot applyRaceGallopHorsePose(
      HorseModelAccessor acc, RaceCinematicClientState.ActiveView view, int slot, float age
   ) {
      float gallopWeight;
      float speedMul = 1.0F;
      float ampMul = 1.0F;
      float phaseOverride = Float.NaN;
      if (view.sceneId() == 8) {
         float sec = age / 20.0F;
         float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;
         float inW = smoothStep(sec / 0.25F);
         float outW = sec >= fadeStart ? 1.0F - smoothStep((sec - fadeStart) / Math.max(0.1F, TuskAct2CinematicTiming.FADE_OUT_SECONDS)) : 1.0F;
         gallopWeight = inW * outW;
         phaseOverride = computeScene8GallopPhase(sec);
         ampMul = (sec >= TuskAct2CinematicTiming.PHASE3_END && sec < fadeStart) ? 0.90F : 1.06F;
      } else if (view.sceneId() == 3) {
         gallopWeight = smoothStep((age - 412.0F) / 8.0F);
      } else {
         gallopWeight = age < 1645.0F ? 1.0F : 1.0F - smoothStep((age - 1645.0F) / 70.0F);
         if (slot == view.extraFlags() && age >= 1440.0F && age < 1655.0F) {
            speedMul = 1.45F;
            ampMul = 1.22F;
         }
      }
      if (gallopWeight <= 0.01F) {
         return Snapshot.EMPTY;
      }

      ModelPart body = acc.jojo$getBody();
      ModelPart headParts = acc.jojo$getHeadParts();
      ModelPart tail = acc.jojo$getTail();
      ModelPart rFront = acc.jojo$getRightFrontLeg();
      ModelPart lFront = acc.jojo$getLeftFrontLeg();
      ModelPart rHind = acc.jojo$getRightHindLeg();
      ModelPart lHind = acc.jojo$getLeftHindLeg();

      List<PartSnapshot> parts = new ArrayList<>(7);
      parts.add(new PartSnapshot(body));
      parts.add(new PartSnapshot(headParts));
      parts.add(new PartSnapshot(tail));
      parts.add(new PartSnapshot(rFront));
      parts.add(new PartSnapshot(lFront));
      parts.add(new PartSnapshot(rHind));
      parts.add(new PartSnapshot(lHind));

      float phase = Float.isNaN(phaseOverride) ? (age * (0.62F * speedMul) + (float)slot * 1.37F) : phaseOverride;
      float amp = gallopWeight * ampMul;

      // Galope real en 4 tiempos: patas delanteras y traseras en oposicion atletica
      rFront.xRot = Mth.lerp(gallopWeight, rFront.xRot, Mth.sin(phase) * 1.08F * amp);
      lFront.xRot = Mth.lerp(gallopWeight, lFront.xRot, Mth.sin(phase + 0.58F) * 1.08F * amp);
      rHind.xRot = Mth.lerp(gallopWeight, rHind.xRot, Mth.sin(phase + (float)Math.PI) * 1.05F * amp);
      lHind.xRot = Mth.lerp(gallopWeight, lHind.xRot, Mth.sin(phase + (float)Math.PI + 0.52F) * 1.05F * amp);

      // Balanceo y elevacion organica del cuerpo y cuello
      body.xRot = Mth.lerp(gallopWeight, body.xRot, -0.06F + 0.13F * Mth.cos(phase));
      body.y += (-1.35F * Mth.sin(phase + 0.40F)) * gallopWeight;

      float baseHeadPitch = view.sceneId() == 8 ? 0.68F : 0.58F;
      headParts.xRot = Mth.lerp(gallopWeight, headParts.xRot, baseHeadPitch + 0.16F * Mth.sin(phase - 0.55F));
      headParts.y += (-0.95F * Mth.sin(phase + 0.25F)) * gallopWeight;

      // Cola al viento por la velocidad del sprint
      tail.xRot = Mth.lerp(gallopWeight, tail.xRot, 1.32F + 0.22F * Mth.sin(phase * 2.0F));
      tail.yRot = Mth.lerp(gallopWeight, tail.yRot, 0.08F * Mth.cos(phase));

      return new Snapshot(parts);
   }

   private static Snapshot applyFinaleJockeyEffortPose(
      HumanoidModel<?> model, RaceCinematicClientState.ActiveView view, int slot, float age
   ) {
      float effort = age < 1645.0F ? 1.0F : 1.0F - smoothStep((age - 1645.0F) / 45.0F);
      boolean surgingWinner = (slot == view.extraFlags() && age >= 1440.0F && age < 1645.0F);
      float phase = age * (surgingWinner ? 0.90F : 0.62F) + (float)slot * 1.37F;

      List<PartSnapshot> parts = captureAll(model);

      if (effort > 0.01F) {
         float bounce = Mth.sin(phase) * effort;
         float crouch = (surgingWinner ? 0.56F : 0.44F) * effort;

         // Torso agachado aerodinamicamente sobre la cruz del caballo
         model.body.xRot = Mth.lerp(effort, model.body.xRot, crouch + 0.045F * Mth.sin(phase));
         model.body.y += 1.55F * effort + 0.45F * bounce;

         // Cabeza proyectada adelante, mirando al frente con tension intensa o miradas de rivalidad
         model.head.y += 1.65F * effort + 0.45F * bounce;
         model.head.z -= 2.65F * effort;
         float effortShake = (age >= 1180.0F && age < 1645.0F) ? 0.024F * Mth.sin(age * 1.7F + (float)slot) : 0.0F;
         model.head.xRot = Mth.lerp(effort, model.head.xRot, -0.15F - 0.06F * Mth.sin(phase) + effortShake);

         float rivalGlance = 0.0F;
         if (age >= 1180.0F && age < 1375.0F) {
            rivalGlance = 0.24F * Mth.sin(age * 0.07F + (float)slot * 2.1F);
         } else if (age >= 450.0F && age < 1180.0F) {
            rivalGlance = 0.14F * Mth.sin(age * 0.04F + (float)slot * 1.7F);
         }
         model.head.yRot = Mth.lerp(effort, model.head.yRot, rivalGlance);
         model.head.zRot = Mth.lerp(effort, model.head.zRot, 0.04F * Mth.cos(phase));

         // Brazos tensos hacia adelante aferrando las riendas
         model.rightArm.y += 1.50F * effort + 0.40F * bounce;
         model.rightArm.z -= 2.25F * effort;
         model.rightArm.xRot = Mth.lerp(effort, model.rightArm.xRot, -1.18F + 0.14F * Mth.sin(phase));
         model.rightArm.yRot = Mth.lerp(effort, model.rightArm.yRot, -0.24F);
         model.rightArm.zRot = Mth.lerp(effort, model.rightArm.zRot, 0.08F);

         model.leftArm.y += 1.50F * effort + 0.40F * bounce;
         model.leftArm.z -= 2.25F * effort;
         model.leftArm.xRot = Mth.lerp(effort, model.leftArm.xRot, -1.18F + 0.14F * Mth.sin(phase + 0.35F));
         model.leftArm.yRot = Mth.lerp(effort, model.leftArm.yRot, 0.24F);
         model.leftArm.zRot = Mth.lerp(effort, model.leftArm.zRot, -0.08F);

         // Piernas aferradas a los costados de la silla
         model.rightLeg.y += 0.9F * effort;
         model.leftLeg.y += 0.9F * effort;
         model.rightLeg.xRot = Mth.lerp(effort, model.rightLeg.xRot, -0.82F);
         model.leftLeg.xRot = Mth.lerp(effort, model.leftLeg.xRot, -0.82F);
      } else if (slot == view.extraFlags() && age >= 1645.0F) {
         // Celebracion orgullosa del campeon tras cruzar la meta
         float winT = smoothStep((age - 1645.0F) / 25.0F);
         model.rightArm.xRot = Mth.lerp(winT, model.rightArm.xRot, -2.55F + 0.12F * Mth.sin(age * 0.22F));
         model.rightArm.zRot = Mth.lerp(winT, model.rightArm.zRot, 0.28F);
         model.head.xRot = Mth.lerp(winT, model.head.xRot, -0.12F);
      }

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static Snapshot applyFinaleActorHorseGallopPose(
      HorseModelAccessor acc, float phase, float audioSec, boolean isWinner
   ) {
      float gallopWeight = audioSec < 226.8F ? 1.0F : 1.0F - smoothStep((audioSec - 226.8F) / 2.0F);
      if (gallopWeight <= 0.01F) {
         return Snapshot.EMPTY;
      }
      float amp = gallopWeight * (isWinner && RaceFinaleTimeline.isWinnerSurging(audioSec) ? 1.25F : 1.04F);
      ModelPart body = acc.jojo$getBody();
      ModelPart headParts = acc.jojo$getHeadParts();
      ModelPart tail = acc.jojo$getTail();
      ModelPart rFront = acc.jojo$getRightFrontLeg();
      ModelPart lFront = acc.jojo$getLeftFrontLeg();
      ModelPart rHind = acc.jojo$getRightHindLeg();
      ModelPart lHind = acc.jojo$getLeftHindLeg();

      List<PartSnapshot> parts = new ArrayList<>(7);
      parts.add(new PartSnapshot(body));
      parts.add(new PartSnapshot(headParts));
      parts.add(new PartSnapshot(tail));
      parts.add(new PartSnapshot(rFront));
      parts.add(new PartSnapshot(lFront));
      parts.add(new PartSnapshot(rHind));
      parts.add(new PartSnapshot(lHind));

      rFront.xRot = Mth.lerp(gallopWeight, rFront.xRot, Mth.sin(phase) * 1.12F * amp);
      lFront.xRot = Mth.lerp(gallopWeight, lFront.xRot, Mth.sin(phase + 0.56F) * 1.12F * amp);
      rHind.xRot = Mth.lerp(gallopWeight, rHind.xRot, Mth.sin(phase + (float)Math.PI) * 1.08F * amp);
      lHind.xRot = Mth.lerp(gallopWeight, lHind.xRot, Mth.sin(phase + (float)Math.PI + 0.50F) * 1.08F * amp);

      body.xRot = Mth.lerp(gallopWeight, body.xRot, -0.07F + 0.14F * Mth.cos(phase));
      body.y += (-1.35F * Mth.sin(phase + 0.35F)) * gallopWeight;
      headParts.xRot = Mth.lerp(gallopWeight, headParts.xRot, 0.74F + 0.16F * Mth.sin(phase - 0.50F));
      headParts.y += (-1.05F * Mth.sin(phase + 0.25F)) * gallopWeight;
      tail.xRot = Mth.lerp(gallopWeight, tail.xRot, 1.36F + 0.24F * Mth.sin(phase * 2.0F));
      return new Snapshot(parts);
   }

   private static Snapshot applyFinaleActorJockeyPose(
      HumanoidModel<?> model, float phase, float audioSec, int slot, int winnerSlot
   ) {
      boolean effortMode = RaceFinaleTimeline.isEffortMode(audioSec);
      float effortWeight = audioSec < 226.6F ? 1.0F : 1.0F - smoothStep((audioSec - 226.6F) / 2.0F);
      boolean surgingWinner = (slot == winnerSlot) && RaceFinaleTimeline.isWinnerSurging(audioSec);
      List<PartSnapshot> parts = captureAll(model);

      if (effortWeight > 0.01F) {
         float bounce = Mth.sin(phase) * effortWeight;
         float crouch = (surgingWinner ? 0.58F : (effortMode ? 0.48F : 0.38F)) * effortWeight;
         model.body.xRot = Mth.lerp(effortWeight, model.body.xRot, crouch + 0.045F * Mth.sin(phase));
         model.body.y += 1.55F * effortWeight + 0.42F * bounce;

         model.head.y += 1.65F * effortWeight + 0.42F * bounce;
         model.head.z -= 2.65F * effortWeight;
         float shake = effortMode ? 0.024F * Mth.sin(audioSec * 32.0F + (float)slot) : 0.0F;
         model.head.xRot = Mth.lerp(effortWeight, model.head.xRot, -0.15F - 0.055F * Mth.sin(phase) + shake);
         float glance = (audioSec >= 46.0F && audioSec < 200.0F) ? 0.22F * Mth.sin(audioSec * 1.4F + (float)slot * 2.1F) : 0.0F;
         model.head.yRot = Mth.lerp(effortWeight, model.head.yRot, glance);
         model.head.zRot = Mth.lerp(effortWeight, model.head.zRot, 0.04F * Mth.cos(phase));

         model.rightArm.y += 1.50F * effortWeight + 0.38F * bounce;
         model.rightArm.z -= 2.25F * effortWeight;
         model.rightArm.xRot = Mth.lerp(effortWeight, model.rightArm.xRot, -1.20F + 0.14F * Mth.sin(phase));
         model.rightArm.yRot = Mth.lerp(effortWeight, model.rightArm.yRot, -0.24F);
         model.rightArm.zRot = Mth.lerp(effortWeight, model.rightArm.zRot, 0.08F);

         model.leftArm.y += 1.50F * effortWeight + 0.38F * bounce;
         model.leftArm.z -= 2.25F * effortWeight;
         model.leftArm.xRot = Mth.lerp(effortWeight, model.leftArm.xRot, -1.20F + 0.14F * Mth.sin(phase + 0.35F));
         model.leftArm.yRot = Mth.lerp(effortWeight, model.leftArm.yRot, 0.24F);
         model.leftArm.zRot = Mth.lerp(effortWeight, model.leftArm.zRot, -0.08F);

         model.rightLeg.y += 0.9F * effortWeight;
         model.leftLeg.y += 0.9F * effortWeight;
         model.rightLeg.xRot = Mth.lerp(effortWeight, model.rightLeg.xRot, -0.86F);
         model.leftLeg.xRot = Mth.lerp(effortWeight, model.leftLeg.xRot, -0.86F);
      } else if (slot == winnerSlot && audioSec >= 225.8F) {
         float winT = smoothStep((audioSec - 225.8F) / 1.5F);
         model.rightArm.xRot = Mth.lerp(winT, model.rightArm.xRot, -2.55F + 0.12F * Mth.sin(audioSec * 6.0F));
         model.rightArm.zRot = Mth.lerp(winT, model.rightArm.zRot, 0.28F);
      }

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static Snapshot applySilasBetrayalChoreography(HumanoidModel<?> model, float age) {
      float fadeIn = smoothStep(age / 10.0F);
      float fadeOut = age >= 168.0F ? 1.0F - smoothStep((age - 168.0F) / 12.0F) : 1.0F;
      float weight = fadeIn * fadeOut;
      if (weight <= 0.01F) {
         return Snapshot.EMPTY;
      }

      List<PartSnapshot> parts = captureAll(model);
      float breath = Mth.sin(age * 0.16F) * 0.022F;

      float bodyX;
      float bodyY;
      float headX;
      float headY;
      float headZ;
      float rArmX;
      float rArmY;
      float rArmZ;
      float lArmX;
      float lArmY;
      float lArmZ;
      float rLegX;
      float rLegZ;
      float lLegX;
      float lLegZ;

      if (age < 55.0F) {
         float t = smoothStep(age / 55.0F);
         float hatAdjust = Mth.sin(Mth.clamp((age - 10.0F) / 36.0F, 0.0F, 1.0F) * (float)Math.PI);
         bodyX = Mth.lerp(t, 0.0F, 0.05F) + breath * 0.5F;
         bodyY = Mth.lerp(t, 0.0F, -0.10F);
         headX = Mth.lerp(smoothStep((age - 12.0F) / 38.0F), 0.14F, -0.04F) - breath * 0.35F;
         headY = Mth.lerp(t, 0.04F, 0.14F);
         headZ = Mth.lerp(t, 0.0F, -0.04F);
         rArmX = Mth.lerp(t, -0.15F, -0.45F) - 0.80F * hatAdjust + breath * 0.4F;
         rArmY = -0.14F * hatAdjust;
         rArmZ = 0.08F;
         lArmX = Mth.lerp(t, 0.05F, 0.12F) - breath * 0.3F;
         lArmY = 0.04F;
         lArmZ = Mth.lerp(t, -0.04F, -0.08F);
         rLegX = Mth.lerp(t, 0.0F, -0.12F);
         rLegZ = Mth.lerp(t, 0.0F, 0.06F);
         lLegX = Mth.lerp(t, 0.0F, 0.14F);
         lLegZ = Mth.lerp(t, 0.0F, -0.06F);
      } else if (age < 80.0F) {
         float tP = smoothStep((age - 55.0F) / 25.0F);
         bodyX = Mth.lerp(tP, 0.05F, -0.12F) + breath * 0.45F;
         bodyY = Mth.lerp(tP, -0.10F, 0.14F);
         headX = Mth.lerp(tP, -0.04F, 0.10F);
         headY = Mth.lerp(tP, 0.14F, -0.18F);
         headZ = Mth.lerp(tP, -0.04F, 0.08F);
         rArmX = Mth.lerp(tP, -0.45F, -1.78F);
         rArmY = Mth.lerp(tP, -0.04F, -0.28F);
         rArmZ = Mth.lerp(tP, 0.08F, 0.14F);
         lArmX = Mth.lerp(tP, 0.12F, 0.38F);
         lArmY = Mth.lerp(tP, 0.04F, 0.0F);
         lArmZ = Mth.lerp(tP, -0.08F, -0.32F);
         rLegX = Mth.lerp(tP, -0.12F, -0.20F);
         rLegZ = Mth.lerp(tP, 0.06F, 0.10F);
         lLegX = Mth.lerp(tP, 0.14F, 0.22F);
         lLegZ = Mth.lerp(tP, -0.06F, -0.10F);
      } else if (age < 118.0F) {
         float sway = Mth.sin((age - 80.0F) * 0.14F) * 0.032F;
         bodyX = -0.12F + sway * 0.45F + breath * 0.45F;
         bodyY = 0.14F + sway * 0.30F;
         headX = 0.10F - sway * 0.30F;
         headY = -0.18F;
         headZ = 0.08F + sway * 0.20F;
         rArmX = -1.78F + sway;
         rArmY = -0.28F;
         rArmZ = 0.14F + sway * 0.20F;
         lArmX = 0.38F - sway;
         lArmY = 0.0F;
         lArmZ = -0.32F - sway * 0.25F;
         rLegX = -0.20F + sway * 0.18F;
         rLegZ = 0.10F;
         lLegX = 0.22F - sway * 0.18F;
         lLegZ = -0.10F;
      } else {
         float tU = smoothStep((age - 118.0F) / 22.0F);
         float residualSway = Mth.sin((age - 80.0F) * 0.14F) * 0.032F * (1.0F - tU);
         bodyX = Mth.lerp(tU, -0.12F + residualSway * 0.45F, 0.04F) + breath * 0.45F;
         bodyY = Mth.lerp(tU, 0.14F, -0.08F);
         headX = Mth.lerp(tU, 0.10F, -0.02F) - breath * 0.3F;
         headY = Mth.lerp(tU, -0.18F, 0.08F);
         headZ = Mth.lerp(tU, 0.08F, -0.03F);
         rArmX = Mth.lerp(tU, -1.78F + residualSway, -1.48F) + breath * 0.5F;
         rArmY = Mth.lerp(tU, -0.28F, -0.08F);
         rArmZ = Mth.lerp(tU, 0.14F, 0.04F);
         lArmX = Mth.lerp(tU, 0.38F - residualSway, 0.20F) - breath * 0.4F;
         lArmY = Mth.lerp(tU, 0.0F, 0.06F);
         lArmZ = Mth.lerp(tU, -0.32F, -0.14F);
         rLegX = Mth.lerp(tU, -0.20F, -0.14F);
         rLegZ = Mth.lerp(tU, 0.10F, 0.06F);
         lLegX = Mth.lerp(tU, 0.22F, 0.16F);
         lLegZ = Mth.lerp(tU, -0.10F, -0.06F);
      }

      applyAttachedTorsoTwist(model, bodyX, bodyY, weight);

      model.head.xRot = Mth.lerp(weight, model.head.xRot, headX);
      model.head.yRot = Mth.lerp(weight, model.head.yRot, headY);
      model.head.zRot = Mth.lerp(weight, model.head.zRot, headZ);

      model.rightArm.xRot = Mth.lerp(weight, model.rightArm.xRot, rArmX);
      model.rightArm.yRot = Mth.lerp(weight, model.rightArm.yRot, rArmY);
      model.rightArm.zRot = Mth.lerp(weight, model.rightArm.zRot, rArmZ);

      model.leftArm.xRot = Mth.lerp(weight, model.leftArm.xRot, lArmX);
      model.leftArm.yRot = Mth.lerp(weight, model.leftArm.yRot, lArmY);
      model.leftArm.zRot = Mth.lerp(weight, model.leftArm.zRot, lArmZ);

      model.rightLeg.xRot = Mth.lerp(weight, model.rightLeg.xRot, rLegX);
      model.rightLeg.zRot = Mth.lerp(weight, model.rightLeg.zRot, rLegZ);
      model.leftLeg.xRot = Mth.lerp(weight, model.leftLeg.xRot, lLegX);
      model.leftLeg.zRot = Mth.lerp(weight, model.leftLeg.zRot, lLegZ);

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static Snapshot applySilasJojoPose(HumanoidModel<?> model, float partialTick) {
      List<PartSnapshot> parts = captureAll(model);

      float blend = 1.0F;
      float sway = 0.0F;
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view != null && view.sceneId() == 6) {
         float poseAge = Math.max(0.0F, RaceCinematicClientState.getAge(partialTick) - 55.0F);
         blend = smoothStep(poseAge / 25.0F);
         sway = Mth.sin(poseAge * 0.14F) * 0.032F;
      }

      applyAttachedTorsoTwist(model, -0.12F + sway * 0.45F, 0.14F, blend);

      model.head.xRot = Mth.lerp(blend, model.head.xRot, 0.10F);
      model.head.yRot = Mth.lerp(blend, model.head.yRot, -0.18F);
      model.head.zRot = Mth.lerp(blend, model.head.zRot, 0.08F);

      model.rightArm.xRot = Mth.lerp(blend, model.rightArm.xRot, -1.78F + sway);
      model.rightArm.yRot = Mth.lerp(blend, model.rightArm.yRot, -0.28F);
      model.rightArm.zRot = Mth.lerp(blend, model.rightArm.zRot, 0.14F);

      model.leftArm.xRot = Mth.lerp(blend, model.leftArm.xRot, 0.38F - sway);
      model.leftArm.yRot = Mth.lerp(blend, model.leftArm.yRot, 0.0F);
      model.leftArm.zRot = Mth.lerp(blend, model.leftArm.zRot, -0.32F);

      model.rightLeg.xRot = Mth.lerp(blend, model.rightLeg.xRot, -0.20F);
      model.rightLeg.zRot = Mth.lerp(blend, model.rightLeg.zRot, 0.10F);
      model.leftLeg.xRot = Mth.lerp(blend, model.leftLeg.xRot, 0.22F);
      model.leftLeg.zRot = Mth.lerp(blend, model.leftLeg.zRot, -0.10F);

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static Snapshot applyTuskAct2HorseAimPose(HumanoidModel<?> model, Player player, float age) {
      List<PartSnapshot> parts = captureAll(model);
      float sec = age / 20.0F;
      boolean playerAnimActive = ClientPlayerAnimationHandler.hasActiveRaceFinaleAnimation(player);

      float p1End = TuskAct2CinematicTiming.PHASE1_END;
      float p2End = TuskAct2CinematicTiming.PHASE2_END;
      float p3End = TuskAct2CinematicTiming.PHASE3_END;
      float hitStopEnd = p3End + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
      float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;

      float aimIn = smoothStep(sec / 0.40F);
      float fadeOut = sec >= fadeStart ? 1.0F - smoothStep((sec - fadeStart) / Math.max(0.1F, TuskAct2CinematicTiming.FADE_OUT_SECONDS)) : 1.0F;
      float activeWeight = aimIn * fadeOut;
      if (activeWeight <= 0.005F) {
         return Snapshot.EMPTY;
      }

      float speedScale = (sec >= p3End && sec < hitStopEnd) ? 0.06F : (sec >= hitStopEnd && sec < fadeStart ? 0.24F : 1.0F);
      float phase = computeScene8GallopPhase(sec);
      float gallopBob = Mth.sin(phase) * 0.24F * speedScale;
      float gallopPitch = Mth.cos(phase) * 0.026F * speedScale;
      float breathPitch = Mth.sin(sec * 2.6F) * 0.024F;

      // Pesos suaves de las 4 fases
      float raiseHand = sec >= p1End ? smoothStep((sec - p1End) / 0.55F) : 0.0F;
      float aimExtend = sec >= p2End ? smoothStep((sec - p2End) / 0.48F) : 0.0F;
      float postHeroic = sec >= hitStopEnd + 0.35F ? smoothStep((sec - (hitStopEnd + 0.35F)) / 0.85F) : 0.0F;

      // Micro-temblor creciente de tension durante Fase 3
      float tremor = 0.0F;
      if (sec >= p2End + 0.45F && sec < p3End) {
         float chargeFactor = Mth.clamp((sec - (p2End + 0.45F)) / Math.max(0.2F, p3End - (p2End + 0.45F)), 0.0F, 1.0F);
         tremor = Mth.sin(sec * 46.0F) * 0.022F * chargeFactor;
      }

      // Recoil elastico al disparar al entrar en Fase 4
      float recoil = 0.0F;
      if (sec >= p3End && sec < p3End + 0.65F) {
         float rt = (sec - p3End) / 0.65F;
         recoil = -0.46F * Mth.sin(Mth.clamp(rt * 2.4F, 0.0F, 1.0F) * (float)Math.PI) * (1.0F - rt);
      }

      float waistY = 13.0F + gallopBob;
      float bodyLean = Mth.lerp(aimExtend, Mth.lerp(raiseHand, 0.12F + breathPitch, 0.14F), 0.22F)
         - postHeroic * 0.08F + gallopPitch - recoil * 0.22F;
      float bodyYaw = Mth.lerp(aimExtend, Mth.lerp(raiseHand, 0.0F, -0.06F), -0.14F) * (1.0F - postHeroic * 0.5F);

      setUpperBodyFromWaist(model, 0.0F, waistY, 0.0F, bodyLean, bodyYaw, 0.0F, activeWeight);

      if (!playerAnimActive) {
         // Fase 1: manos relajadas en riendas; Fase 2: eleva la mano derecha; Fase 3: apunta estilo Johnny Joestar (-1.55F)
         float rideRX = -0.66F + gallopPitch * 0.7F + breathPitch * 0.4F;
         float rideRY = -0.08F;
         float rideRZ = 0.08F;

         float showRX = -1.04F + gallopPitch * 0.5F;
         float showRY = -0.18F;
         float showRZ = -0.06F;

         float aimRX = -1.55F + tremor + recoil;
         float aimRY = -0.08F;
         float aimRZ = -0.04F;

         float heroRX = -0.78F + gallopPitch * 0.6F;
         float heroRY = -0.06F;
         float heroRZ = 0.12F;

         float targetRX = Mth.lerp(postHeroic, Mth.lerp(aimExtend, Mth.lerp(raiseHand, rideRX, showRX), aimRX), heroRX);
         float targetRY = Mth.lerp(postHeroic, Mth.lerp(aimExtend, Mth.lerp(raiseHand, rideRY, showRY), aimRY), heroRY);
         float targetRZ = Mth.lerp(postHeroic, Mth.lerp(aimExtend, Mth.lerp(raiseHand, rideRZ, showRZ), aimRZ), heroRZ);

         float rideLX = -0.66F - gallopPitch * 0.7F;
         float rideLY = 0.10F;
         float rideLZ = -0.08F;

         float aimLX = -0.52F + tremor * 0.45F - gallopPitch * 0.6F;
         float aimLY = 0.24F;
         float aimLZ = -0.16F;

         float heroLX = -0.56F - gallopPitch * 0.5F;
         float heroLY = 0.18F;
         float heroLZ = -0.12F;

         float targetLX = Mth.lerp(postHeroic, Mth.lerp(aimExtend, rideLX, aimLX), heroLX);
         float targetLY = Mth.lerp(postHeroic, Mth.lerp(aimExtend, rideLY, aimLY), heroLY);
         float targetLZ = Mth.lerp(postHeroic, Mth.lerp(aimExtend, rideLZ, aimLZ), heroLZ);

         model.rightArm.xRot = Mth.lerp(activeWeight, model.rightArm.xRot, targetRX);
         model.rightArm.yRot = Mth.lerp(activeWeight, model.rightArm.yRot, targetRY);
         model.rightArm.zRot = Mth.lerp(activeWeight, model.rightArm.zRot, targetRZ);

         model.leftArm.xRot = Mth.lerp(activeWeight, model.leftArm.xRot, targetLX);
         model.leftArm.yRot = Mth.lerp(activeWeight, model.leftArm.yRot, targetLY);
         model.leftArm.zRot = Mth.lerp(activeWeight, model.leftArm.zRot, targetLZ);
      } else {
         model.rightArm.xRot += tremor + recoil;
         model.leftArm.xRot += tremor * 0.4F;
      }

      // Fase 1: cabeza levemente inclinada hacia abajo (mirada decidida); Fase 2: mira mano; Fase 3: mirada fija al frente
      float lookDownPhase2 = sec >= p1End && sec < p2End
         ? Mth.sin(Mth.clamp((sec - p1End) / Math.max(0.2F, p2End - p1End), 0.0F, 1.0F) * (float)Math.PI)
         : 0.0F;
      float targetHeadX = Mth.lerp(aimExtend, 0.16F + breathPitch * 0.6F + lookDownPhase2 * 0.06F, -0.05F) + gallopPitch * 0.35F;
      float targetHeadY = Mth.lerp(aimExtend, lookDownPhase2 * -0.14F, 0.12F * (1.0F - postHeroic * 0.5F));
      float targetHeadZ = Mth.lerp(aimExtend, 0.02F, -0.04F);

      model.head.xRot = Mth.lerp(activeWeight, model.head.xRot, targetHeadX);
      model.head.yRot = Mth.lerp(activeWeight, model.head.yRot, targetHeadY);
      model.head.zRot = Mth.lerp(activeWeight, model.head.zRot, targetHeadZ);

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static void applyAttachedTorsoTwist(HumanoidModel<?> model, float bodyX, float bodyY, float weight) {
      float clampedX = Mth.clamp(bodyX, -0.14F, 0.14F);
      float clampedY = Mth.clamp(bodyY, -0.14F, 0.14F);
      float cosY = Mth.cos(clampedY);
      float sinY = Mth.sin(clampedY);

      model.body.x = Mth.lerp(weight, model.body.x, 0.0F);
      model.body.y = Mth.lerp(weight, model.body.y, 0.0F);
      model.body.z = Mth.lerp(weight, model.body.z, 0.0F);
      model.body.xRot = Mth.lerp(weight, model.body.xRot, clampedX);
      model.body.yRot = Mth.lerp(weight, model.body.yRot, clampedY);
      model.body.zRot = Mth.lerp(weight, model.body.zRot, 0.0F);

      model.head.x = Mth.lerp(weight, model.head.x, 0.0F);
      model.head.y = Mth.lerp(weight, model.head.y, 0.0F);
      model.head.z = Mth.lerp(weight, model.head.z, 0.0F);

      model.rightArm.x = Mth.lerp(weight, model.rightArm.x, -5.0F * cosY);
      model.rightArm.y = Mth.lerp(weight, model.rightArm.y, 2.0F);
      model.rightArm.z = Mth.lerp(weight, model.rightArm.z, 5.0F * sinY);

      model.leftArm.x = Mth.lerp(weight, model.leftArm.x, 5.0F * cosY);
      model.leftArm.y = Mth.lerp(weight, model.leftArm.y, 2.0F);
      model.leftArm.z = Mth.lerp(weight, model.leftArm.z, -5.0F * sinY);
   }

   private static void setUpperBodyFromWaist(
      HumanoidModel<?> model, float waistX, float waistY, float waistZ, float xRot, float yRot, float zRot, float weight
   ) {
      float[] bodyOff = rotateVecXYZ(0.0F, -12.0F, 0.0F, xRot, yRot, zRot);
      float[] headOff = rotateVecXYZ(0.0F, -12.0F, 0.0F, xRot, yRot, zRot);
      float[] rightOff = rotateVecXYZ(-5.0F, -10.0F, 0.0F, xRot, yRot, zRot);
      float[] leftOff = rotateVecXYZ(5.0F, -10.0F, 0.0F, xRot, yRot, zRot);

      model.body.x = Mth.lerp(weight, model.body.x, waistX + bodyOff[0]);
      model.body.y = Mth.lerp(weight, model.body.y, waistY + bodyOff[1]);
      model.body.z = Mth.lerp(weight, model.body.z, waistZ + bodyOff[2]);
      model.body.xRot = Mth.lerp(weight, model.body.xRot, xRot);
      model.body.yRot = Mth.lerp(weight, model.body.yRot, yRot);
      model.body.zRot = Mth.lerp(weight, model.body.zRot, zRot);

      model.head.x = Mth.lerp(weight, model.head.x, waistX + headOff[0]);
      model.head.y = Mth.lerp(weight, model.head.y, waistY + headOff[1]);
      model.head.z = Mth.lerp(weight, model.head.z, waistZ + headOff[2]);

      model.rightArm.x = Mth.lerp(weight, model.rightArm.x, waistX + rightOff[0]);
      model.rightArm.y = Mth.lerp(weight, model.rightArm.y, waistY + rightOff[1]);
      model.rightArm.z = Mth.lerp(weight, model.rightArm.z, waistZ + rightOff[2]);

      model.leftArm.x = Mth.lerp(weight, model.leftArm.x, waistX + leftOff[0]);
      model.leftArm.y = Mth.lerp(weight, model.leftArm.y, waistY + leftOff[1]);
      model.leftArm.z = Mth.lerp(weight, model.leftArm.z, waistZ + leftOff[2]);
   }

   private static float[] rotateVecXYZ(float x, float y, float z, float xRot, float yRot, float zRot) {
      float cx = Mth.cos(xRot);
      float sx = Mth.sin(xRot);
      float y1 = y * cx - z * sx;
      float z1 = y * sx + z * cx;
      float cy = Mth.cos(yRot);
      float sy = Mth.sin(yRot);
      float x2 = x * cy + z1 * sy;
      float z2 = -x * sy + z1 * cy;
      float cz = Mth.cos(zRot);
      float sz = Mth.sin(zRot);
      return new float[]{x2 * cz - y1 * sz, x2 * sz + y1 * cz, z2};
   }

   private static Snapshot applyTuskAct1AwakenPose(HumanoidModel<?> model, float age) {
      List<PartSnapshot> parts = captureAll(model);
      float weight;
      if (age < 42.0F) {
         weight = smoothStep(age / 12.0F);
      } else {
         weight = 1.0F - smoothStep((age - 42.0F) / 18.0F);
      }

      model.rightArm.xRot = Mth.lerp(weight, model.rightArm.xRot, -1.78F);
      model.rightArm.yRot = Mth.lerp(weight, model.rightArm.yRot, -0.20F);
      model.rightArm.zRot = Mth.lerp(weight, model.rightArm.zRot, 0.10F);

      model.leftArm.xRot = Mth.lerp(weight, model.leftArm.xRot, -0.82F);
      model.leftArm.yRot = Mth.lerp(weight, model.leftArm.yRot, 0.56F);

      model.head.xRot = Mth.lerp(weight, model.head.xRot, -0.18F);

      syncOuterLayers(model);
      return new Snapshot(parts);
   }

   private static List<PartSnapshot> captureAll(HumanoidModel<?> model) {
      List<PartSnapshot> parts = new ArrayList<>(12);
      parts.add(new PartSnapshot(model.head));
      parts.add(new PartSnapshot(model.hat));
      parts.add(new PartSnapshot(model.body));
      parts.add(new PartSnapshot(model.rightArm));
      parts.add(new PartSnapshot(model.leftArm));
      parts.add(new PartSnapshot(model.rightLeg));
      parts.add(new PartSnapshot(model.leftLeg));
      if (model instanceof PlayerModel<?> pm) {
         parts.add(new PartSnapshot(pm.jacket));
         parts.add(new PartSnapshot(pm.rightSleeve));
         parts.add(new PartSnapshot(pm.leftSleeve));
         parts.add(new PartSnapshot(pm.rightPants));
         parts.add(new PartSnapshot(pm.leftPants));
      }
      return parts;
   }

   private static void syncOuterLayers(HumanoidModel<?> model) {
      copyPose(model.head, model.hat);
      if (model instanceof PlayerModel<?> pm) {
         copyPose(model.body, pm.jacket);
         copyPose(model.rightArm, pm.rightSleeve);
         copyPose(model.leftArm, pm.leftSleeve);
         copyPose(model.rightLeg, pm.rightPants);
         copyPose(model.leftLeg, pm.leftPants);
      }
   }

   private static void copyPose(ModelPart src, ModelPart dst) {
      dst.x = src.x;
      dst.y = src.y;
      dst.z = src.z;
      dst.xRot = src.xRot;
      dst.yRot = src.yRot;
      dst.zRot = src.zRot;
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static final class PartSnapshot {
      private final ModelPart part;
      private final float x;
      private final float y;
      private final float z;
      private final float xRot;
      private final float yRot;
      private final float zRot;
      private final boolean visible;

      private PartSnapshot(ModelPart part) {
         this.part = part;
         this.x = part.x;
         this.y = part.y;
         this.z = part.z;
         this.xRot = part.xRot;
         this.yRot = part.yRot;
         this.zRot = part.zRot;
         this.visible = part.visible;
      }

      private void restore() {
         this.part.x = this.x;
         this.part.y = this.y;
         this.part.z = this.z;
         this.part.xRot = this.xRot;
         this.part.yRot = this.yRot;
         this.part.zRot = this.zRot;
         this.part.visible = this.visible;
      }
   }

   public static final class Snapshot {
      private static final Snapshot EMPTY = new Snapshot(List.of());
      private final List<PartSnapshot> parts;
      private boolean restored;

      private Snapshot(List<PartSnapshot> parts) {
         this.parts = parts;
      }

      public void restore() {
         if (!this.restored) {
            this.restored = true;
            for (PartSnapshot p : this.parts) {
               p.restore();
            }
         }
      }
   }
}
