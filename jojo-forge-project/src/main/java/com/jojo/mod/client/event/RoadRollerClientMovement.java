package com.jojo.mod.client.event;

import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.camera.TheWorldRoadRollerCutsceneCamera;
import com.jojo.mod.client.render.UniversalLivingEntityRenderOverride;
import com.jojo.mod.entity.RoadRollerEntity;
import com.jojo.mod.network.S2CRoadRollerCinematicPacket;
import com.jojo.mod.stand.theworld.RoadRollerRigTransform;
import com.jojo.mod.stand.theworld.TheWorldRoadRollerMotion;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Quaternionf;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RoadRollerClientMovement {
   private static final Set<UUID> ANIMATED_OWNERS = new HashSet<>();
   private static final Map<UUID, UUID> ANIMATION_SEQUENCE_BY_OWNER = new HashMap<>();
   private static boolean localSequenceWasActive;
   private static boolean restoreNoGravity;
   private static boolean restoreNoPhysics;
   private static UUID localRoadRollerUuid;
   private static UUID completedLocalRoadRollerUuid;
   private static float localVisualAge = -1.0F;
   private static float localPreviousVisualAge = -1.0F;
   private static float localVisualYaw = 0.0F / 0.0F;
   private static float localPreviousVisualYaw = 0.0F / 0.0F;
   private static UUID forcedCinematicOwnerUuid;
   private static TheWorldRoadRollerMotion.MotionPlan forcedCinematicPlan;
   private static float forcedVisualAge = -1.0F;
   private static float forcedPreviousVisualAge = -1.0F;

   private RoadRollerClientMovement() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            tickForcedCinematic();
            synchronizeRoadRollerAnimations(minecraft);
            RoadRollerEntity roadRoller = findLocalSequence(minecraft);
            if (roadRoller == null) {
               restoreLocalPhysics(minecraft);
               completedLocalRoadRollerUuid = null;
            } else if (completedLocalRoadRollerUuid != null && completedLocalRoadRollerUuid.equals(roadRoller.getUUID())) {
               restoreLocalPhysics(minecraft);
            } else {
               if (localSequenceWasActive && roadRoller.getUUID().equals(localRoadRollerUuid)) {
                  float previousAge = localVisualAge;
                  float animationAge = resolveAnimationTimelineAge(minecraft, 0.0F, Math.min(460.0F, previousAge + 1.0F));
                  localVisualAge = animationAge;
                  localPreviousVisualAge = Math.max(0.0F, animationAge - 1.0F);
                  localPreviousVisualYaw = localVisualYaw;
                  localVisualYaw = continuousYaw(localVisualYaw, currentViewYaw(minecraft));
               } else {
                  restoreNoGravity = roadRoller.restoreNoGravity();
                  restoreNoPhysics = roadRoller.restoreNoPhysics();
                  localSequenceWasActive = true;
                  localRoadRollerUuid = roadRoller.getUUID();
                  int seedTick = Math.max(0, roadRoller.getSequenceAge());
                  ClientPlayerAnimationHandler.playAnimationAtTick(minecraft.player, "the_world_road_roller", seedTick);
                  ANIMATION_SEQUENCE_BY_OWNER.put(minecraft.player.getUUID(), roadRoller.getUUID());
                  localVisualAge = resolveAnimationTimelineAge(minecraft, 0.0F, (float)seedTick);
                  localPreviousVisualAge = Math.max(0.0F, localVisualAge - 1.0F);
                  localVisualYaw = currentViewYaw(minecraft);
                  localPreviousVisualYaw = localVisualYaw;
               }

               roadRoller.applyClientVisualTimeline(localPreviousVisualAge, localVisualAge, localPreviousVisualYaw, localVisualYaw);
               if (localVisualAge >= 460.0F) {
                  UUID completedUuid = roadRoller.getUUID();
                  restoreLocalPhysics(minecraft);
                  completedLocalRoadRollerUuid = completedUuid;
               } else {
                  RoadRollerClientMovement.VisualFrame previousFrame = buildVisualFrame(roadRoller, localPreviousVisualAge, localPreviousVisualYaw);
                  RoadRollerClientMovement.VisualFrame currentFrame = buildVisualFrame(roadRoller, localVisualAge, localVisualYaw);
                  if (previousFrame != null && currentFrame != null) {
                     minecraft.player.noPhysics = true;
                     minecraft.player.setNoGravity(true);
                     minecraft.player.setDeltaMovement(Vec3.ZERO);
                     minecraft.player.fallDistance = 0.0F;
                     Vec3 previousPosition = previousFrame.playerFeet();
                     Vec3 position = currentFrame.playerFeet();
                     minecraft.player.xo = previousPosition.x;
                     minecraft.player.yo = previousPosition.y;
                     minecraft.player.zo = previousPosition.z;
                     minecraft.player.xOld = previousPosition.x;
                     minecraft.player.yOld = previousPosition.y;
                     minecraft.player.zOld = previousPosition.z;
                     minecraft.player.setPos(position.x, position.y, position.z);
                     lockVisualFacing(minecraft.player, currentFrame.playerBodyYaw(), false);
                  } else {
                     restoreLocalPhysics(minecraft);
                  }
               }
            }
         } else {
            ANIMATED_OWNERS.clear();
            ANIMATION_SEQUENCE_BY_OWNER.clear();
            clearLocalControllerState();
            clearForcedCinematicState();
            completedLocalRoadRollerUuid = null;
         }
      }
   }

   private static void synchronizeRoadRollerAnimations(Minecraft minecraft) {
      Set<UUID> candidateOwners = new HashSet<>();

      for (Entity entity : minecraft.level.entitiesForRendering()) {
         if (entity instanceof RoadRollerEntity) {
            RoadRollerEntity roadRoller = (RoadRollerEntity)entity;
            if (roadRoller.isSequenceActive() && (completedLocalRoadRollerUuid == null || !completedLocalRoadRollerUuid.equals(roadRoller.getUUID()))) {
               roadRoller.getOwnerUuid().ifPresent(candidateOwners::add);
            }
         }
      }

      Set<UUID> currentOwners = new HashSet<>();

      for (UUID ownerUuid : candidateOwners) {
         RoadRollerEntity roadRoller = findSequenceForOwner(minecraft, ownerUuid);
         if (roadRoller != null) {
            Player owner = minecraft.level.getPlayerByUUID(ownerUuid);
            if (owner != null) {
               currentOwners.add(ownerUuid);
               UUID syncedRoller = ANIMATION_SEQUENCE_BY_OWNER.get(ownerUuid);
               boolean newSequence = !roadRoller.getUUID().equals(syncedRoller);
               if (newSequence || !ClientPlayerAnimationHandler.isAnimationActive(owner, "the_world_road_roller")) {
                  int expectedTick = expectedAnimationTick(owner, roadRoller);
                  ClientPlayerAnimationHandler.playAnimationAtTick(owner, "the_world_road_roller", expectedTick);
                  ANIMATION_SEQUENCE_BY_OWNER.put(ownerUuid, roadRoller.getUUID());
               }

               float bodyYaw;
               if (owner == minecraft.player && localSequenceWasActive && roadRoller.getUUID().equals(localRoadRollerUuid) && !Float.isNaN(localVisualYaw)) {
                  bodyYaw = TheWorldRoadRollerMotion.playerBodyYaw(localVisualYaw);
               } else {
                  bodyYaw = TheWorldRoadRollerMotion.playerBodyYaw(roadRoller.getMotionPlan());
               }

               lockVisualFacing(owner, bodyYaw, owner != minecraft.player);
            }
         }
      }

      for (UUID previousOwner : Set.copyOf(ANIMATED_OWNERS)) {
         if (!currentOwners.contains(previousOwner)) {
            Player player = minecraft.level.getPlayerByUUID(previousOwner);
            if (player != null && ClientPlayerAnimationHandler.isAnimationActive(player, "the_world_road_roller")) {
               ClientPlayerAnimationHandler.stopJojoAnimation(player);
            }

            ANIMATION_SEQUENCE_BY_OWNER.remove(previousOwner);
         }
      }

      ANIMATED_OWNERS.clear();
      ANIMATED_OWNERS.addAll(currentOwners);
   }

   public static UniversalLivingEntityRenderOverride.Transform getUniversalRenderTransform(LivingEntity living, float partialTick) {
      if (living instanceof Player player) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            return null;
         } else {
            RoadRollerEntity roadRoller = findSequenceForOwner(minecraft, player.getUUID());
            if (roadRoller == null) {
               return null;
            } else {
               RoadRollerClientMovement.VisualFrame frame = getVisualFrame(roadRoller, partialTick);
               if (frame == null) {
                  return null;
               } else {
                  float yaw = frame.playerBodyYaw();
                  float parentPitch = RoadRollerRigTransform.playerOuterPitchDegrees(frame.age());
                  Quaternionf rotation = new Quaternionf();
                  if (Math.abs(parentPitch) > 1.0E-4F) {
                     Vec3 forward = TheWorldRoadRollerMotion.forwardFromYaw(yaw);
                     if (forward.lengthSqr() < 1.0E-8) {
                        forward = new Vec3(0.0, 0.0, 1.0);
                     } else {
                        forward = forward.normalize();
                     }

                     Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
                     rotation.rotateAxis(parentPitch * 0.017453292F, (float)right.x, (float)right.y, (float)right.z);
                  }

                  return new UniversalLivingEntityRenderOverride.Transform(frame.playerFeet(), Vec3.ZERO, rotation, yaw, 0.0F, yaw, yaw, false);
               }
            }
         }
      } else {
         return null;
      }
   }

   public static RoadRollerClientMovement.VisualFrame getVisualFrame(RoadRollerEntity roadRoller, float partialTick) {
      if (roadRoller == null) {
         return null;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         float p = Mth.clamp(partialTick, 0.0F, 1.0F);
         boolean localOwner = minecraft.player != null
            && roadRoller.isOwnedBy(minecraft.player.getUUID())
            && localSequenceWasActive
            && roadRoller.getUUID().equals(localRoadRollerUuid)
            && localVisualAge >= 0.0F
            && !Float.isNaN(localVisualYaw);
         float age;
         float visualYaw;
         if (localOwner) {
            float fallbackAge = Mth.lerp(p, Math.max(0.0F, localPreviousVisualAge), Math.max(0.0F, localVisualAge));
            age = resolveAnimationTimelineAge(minecraft, p, fallbackAge);
            visualYaw = Mth.lerp(p, localPreviousVisualYaw, localVisualYaw);
         } else {
            age = roadRoller.getVisualSequenceAge(p);
            visualYaw = roadRoller.getMotionPlan().yaw();
         }

         return buildVisualFrame(roadRoller, age, visualYaw);
      }
   }

   private static RoadRollerClientMovement.VisualFrame buildVisualFrame(RoadRollerEntity roadRoller, float age, float visualYaw) {
      return roadRoller == null ? null : buildVisualFrame(roadRoller.getMotionPlan(), age, visualYaw);
   }

   private static RoadRollerClientMovement.VisualFrame buildVisualFrame(TheWorldRoadRollerMotion.MotionPlan plan, float age, float visualYaw) {
      if (plan == null) {
         return null;
      } else {
         float clampedAge = Mth.clamp(age, 0.0F, 460.0F);
         Vec3 playerFeet = TheWorldRoadRollerMotion.playerPosition(plan, clampedAge);
         Vec3 roadRollerPosition = TheWorldRoadRollerMotion.roadRollerForPlayerFeetAtYaw(plan, playerFeet, clampedAge, visualYaw);
         float playerBodyYaw = TheWorldRoadRollerMotion.playerBodyYaw(visualYaw);
         return new RoadRollerClientMovement.VisualFrame(clampedAge, visualYaw, playerFeet, roadRollerPosition, playerBodyYaw);
      }
   }

   public static RoadRollerClientMovement.VisualFrame getLocalVisualFrame(float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         RoadRollerEntity roadRoller = findLocalSequence(minecraft);
         if (roadRoller != null) {
            return completedLocalRoadRollerUuid != null && completedLocalRoadRollerUuid.equals(roadRoller.getUUID())
               ? null
               : getVisualFrame(roadRoller, partialTick);
         } else {
            return getForcedCinematicFrame(partialTick);
         }
      } else {
         return null;
      }
   }

   public static Vec3 getLocalAuthoredPlayerPosition(float age) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         float clampedAge = Mth.clamp(age, 0.0F, 460.0F);
         RoadRollerEntity roadRoller = findLocalSequence(minecraft);
         if (roadRoller != null) {
            return completedLocalRoadRollerUuid != null && completedLocalRoadRollerUuid.equals(roadRoller.getUUID())
               ? null
               : roadRoller.getAuthoredPlayerPosition(clampedAge);
         } else {
            return forcedCinematicPlan != null && forcedCinematicOwnerUuid != null
               ? TheWorldRoadRollerMotion.playerPosition(forcedCinematicPlan, clampedAge)
               : null;
         }
      } else {
         return null;
      }
   }

   public static void handleForcedCinematic(S2CRoadRollerCinematicPacket packet) {
      if (packet != null && packet.casterUuid() != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (!packet.active()) {
            if (packet.casterUuid().equals(forcedCinematicOwnerUuid)) {
               clearForcedCinematicState();
            }
         } else if (minecraft.player == null || !packet.casterUuid().equals(minecraft.player.getUUID())) {
            forcedCinematicOwnerUuid = packet.casterUuid();
            forcedCinematicPlan = packet.motionPlan();
            forcedVisualAge = Mth.clamp((float)packet.sequenceAge(), 0.0F, 460.0F);
            forcedPreviousVisualAge = Math.max(0.0F, forcedVisualAge - 1.0F);
         }
      }
   }

   private static void tickForcedCinematic() {
      if (forcedCinematicOwnerUuid != null && forcedCinematicPlan != null) {
         float total = 460.0F;
         if (forcedVisualAge >= total) {
            clearForcedCinematicState();
         } else {
            forcedPreviousVisualAge = Math.max(0.0F, forcedVisualAge);
            forcedVisualAge = Math.min(total, forcedVisualAge + 1.0F);
         }
      }
   }

   private static RoadRollerClientMovement.VisualFrame getForcedCinematicFrame(float partialTick) {
      if (forcedCinematicOwnerUuid != null && forcedCinematicPlan != null && !(forcedVisualAge < 0.0F)) {
         float p = Mth.clamp(partialTick, 0.0F, 1.0F);
         float age = Mth.clamp(Mth.lerp(p, forcedPreviousVisualAge, forcedVisualAge), 0.0F, 460.0F);
         return buildVisualFrame(forcedCinematicPlan, age, forcedCinematicPlan.yaw());
      } else {
         return null;
      }
   }

   private static void clearForcedCinematicState() {
      forcedCinematicOwnerUuid = null;
      forcedCinematicPlan = null;
      forcedVisualAge = -1.0F;
      forcedPreviousVisualAge = -1.0F;
   }

   private static float currentViewYaw(Minecraft minecraft) {
      if (minecraft == null || minecraft.player == null) {
         return 0.0F;
      } else if (TheWorldRoadRollerCutsceneCamera.isActive()) {
         return TheWorldRoadRollerCutsceneCamera.getLockedMachineYaw(Float.isNaN(localVisualYaw) ? minecraft.player.getYRot() : localVisualYaw);
      } else {
         Camera camera = minecraft.gameRenderer == null ? null : minecraft.gameRenderer.getMainCamera();
         return camera != null ? camera.getYRot() : minecraft.player.getYRot();
      }
   }

   private static float resolveAnimationTimelineAge(Minecraft minecraft, float partialTick, float fallbackTick) {
      float fallback = Mth.clamp(fallbackTick, 0.0F, 460.0F);
      if (minecraft == null || minecraft.player == null) {
         return fallback;
      } else if (!ClientPlayerAnimationHandler.isAnimationActive(minecraft.player, "the_world_road_roller")) {
         return fallback;
      } else {
         float animationTick = ClientPlayerAnimationHandler.getActiveAnimationTick(minecraft.player, Mth.clamp(partialTick, 0.0F, 1.0F));
         return !(animationTick < 0.0F) && Float.isFinite(animationTick) ? Mth.clamp(animationTick, 0.0F, 460.0F) : fallback;
      }
   }

   private static int expectedAnimationTick(Player owner, RoadRollerEntity roadRoller) {
      return owner == Minecraft.getInstance().player && localSequenceWasActive && roadRoller.getUUID().equals(localRoadRollerUuid) && localVisualAge >= 0.0F
         ? Math.max(0, Mth.floor(localVisualAge))
         : Math.max(0, roadRoller.getSequenceAge());
   }

   private static void lockVisualFacing(Player player, float yaw, boolean lockEntityYaw) {
      float locked = Mth.wrapDegrees(yaw);
      if (lockEntityYaw) {
         player.setYRot(locked);
         player.yRotO = locked;
      }

      player.setYBodyRot(locked);
      player.yBodyRotO = locked;
      player.setYHeadRot(locked);
      player.yHeadRotO = locked;
   }

   private static float continuousYaw(float previousYaw, float rawYaw) {
      return Float.isNaN(previousYaw) ? rawYaw : previousYaw + Mth.wrapDegrees(rawYaw - previousYaw);
   }

   private static void restoreLocalPhysics(Minecraft minecraft) {
      if (localSequenceWasActive && minecraft.player != null) {
         boolean preserveNoGravity = restoreNoGravity && (minecraft.player.isSpectator() || minecraft.player.getAbilities().flying);
         boolean preserveNoPhysics = restoreNoPhysics && minecraft.player.isSpectator();
         minecraft.player.noPhysics = preserveNoPhysics;
         minecraft.player.setNoGravity(preserveNoGravity);
         minecraft.player.setDeltaMovement(Vec3.ZERO);
         minecraft.player.fallDistance = 0.0F;
         clearLocalControllerState();
      }
   }

   private static void clearLocalControllerState() {
      localSequenceWasActive = false;
      restoreNoGravity = false;
      restoreNoPhysics = false;
      localRoadRollerUuid = null;
      localVisualAge = -1.0F;
      localPreviousVisualAge = -1.0F;
      localVisualYaw = 0.0F / 0.0F;
      localPreviousVisualYaw = 0.0F / 0.0F;
   }

   public static boolean isLocalSequenceActive() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && minecraft.level != null
         ? findLocalSequence(minecraft) != null
            || forcedCinematicOwnerUuid != null && forcedCinematicPlan != null && forcedVisualAge >= 0.0F && forcedVisualAge <= 460.0F
         : false;
   }

   public static boolean isSequenceActiveFor(Player player) {
      if (player != null && player.level() != null && player.level().isClientSide()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            return false;
         } else {
            for (Entity entity : minecraft.level.entitiesForRendering()) {
               if (entity instanceof RoadRollerEntity roadRoller
                  && roadRoller.isSequenceActive()
                  && roadRoller.isOwnedBy(player.getUUID())
                  && (completedLocalRoadRollerUuid == null || !completedLocalRoadRollerUuid.equals(roadRoller.getUUID()))) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private static RoadRollerEntity findLocalSequence(Minecraft minecraft) {
      return minecraft.player == null ? null : findSequenceForOwner(minecraft, minecraft.player.getUUID());
   }

   private static RoadRollerEntity findSequenceForOwner(Minecraft minecraft, UUID ownerUuid) {
      if (minecraft != null && minecraft.level != null && ownerUuid != null) {
         UUID localOwner = minecraft.player == null ? null : minecraft.player.getUUID();
         RoadRollerEntity selected = null;

         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof RoadRollerEntity) {
               RoadRollerEntity roadRoller = (RoadRollerEntity)entity;
               if (roadRoller.isSequenceActive()
                  && roadRoller.isOwnedBy(ownerUuid)
                  && (!ownerUuid.equals(localOwner) || completedLocalRoadRollerUuid == null || !completedLocalRoadRollerUuid.equals(roadRoller.getUUID()))) {
                  if (ownerUuid.equals(localOwner) && localRoadRollerUuid != null && localRoadRollerUuid.equals(roadRoller.getUUID())) {
                     return roadRoller;
                  }

                  if (selected == null
                     || roadRoller.getSequenceAge() < selected.getSequenceAge()
                     || roadRoller.getSequenceAge() == selected.getSequenceAge() && roadRoller.getId() > selected.getId()) {
                     selected = roadRoller;
                  }
               }
            }
         }

         return selected;
      } else {
         return null;
      }
   }

   public static record VisualFrame(float age, float visualYaw, Vec3 playerFeet, Vec3 roadRollerPosition, float playerBodyYaw) {
   }
}
