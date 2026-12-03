package com.jojo.mod.client.animation;

import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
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
public final class TuskWormholeClientState {
   private static final int STALE_TICKS = 8;
   private static final double CAMERA_SURFACE_OFFSET = 0.82;
   private static final float STAND_ENTRY_HIDE_TICK = 30.0F;
   private static final float STAND_EXIT_HIDDEN_TICKS = 12.0F;
   private static final Map<Integer, TuskWormholeClientState.WormholeState> ACTIVE = new HashMap<>();

   private TuskWormholeClientState() {
   }

   public static void update(int playerId, boolean active, Vec3 surfaceNormal, int targetId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (active && minecraft.level != null) {
         if (isFinite(surfaceNormal) && !(surfaceNormal.lengthSqr() < 1.0E-6)) {
            Vec3 normalized = surfaceNormal.normalize();
            ACTIVE.put(playerId, new TuskWormholeClientState.WormholeState(normalized, targetId, minecraft.level.getGameTime()));
         }
      } else {
         ACTIVE.remove(playerId);
      }
   }

   public static boolean isActive(LivingEntity entity) {
      return getFresh(entity) != null;
   }

   public static boolean isAct3HandWormholeActive(LivingEntity entity) {
      return findOwnedHandEntryHole(entity) != null;
   }

   public static HumanoidArm getAct3HandWormholeArm(LivingEntity entity) {
      TuskRotationHoleEntity hole = findOwnedHandEntryHole(entity);
      if (hole == null) {
         return null;
      } else {
         return hole.isFiringRight() ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
      }
   }

   public static boolean shouldHideStand(Player owner, float partialTick) {
      if (owner != null && getFresh(owner) != null) {
         float animationTick = ClientPlayerAnimationHandler.getActiveAnimationTick(owner, partialTick);
         if (ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_ready_right")
            || ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_ready_left")) {
            return animationTick >= 0.0F && animationTick >= 30.0F;
         } else if (ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_doing")) {
            return true;
         } else {
            return !ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_done")
                  && !ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_shoot_right")
                  && !ClientPlayerAnimationHandler.isAnimationActive(owner, "tusk_act3_x_shoot_left")
               ? owner.isInvisible()
               : animationTick < 0.0F || animationTick < 12.0F;
         }
      } else {
         return false;
      }
   }

   public static TuskWormholeClientState.BodyClipPlane getBodyClipPlane(LivingEntity entity, float partialTick) {
      if (entity instanceof Player player && entity.level() != null) {
         TuskRotationHoleEntity handEntryHole = findOwnedHandEntryHole(entity);
         if (handEntryHole != null) {
            if (entity instanceof AbstractClientPlayer clientPlayer) {
               TuskAct1PalmAnchor.ArmMidpoint midpoint = TuskAct1PalmAnchor.getFreshArmMidpoint(clientPlayer, handEntryHole.isFiringRight());
               if (midpoint != null) {
                  return new TuskWormholeClientState.BodyClipPlane(midpoint.position(), midpoint.normal(), 0.205);
               }
            }

            return new TuskWormholeClientState.BodyClipPlane(
               handEntryHole.getSmoothedAct3SurfacePosition(partialTick), handEntryHole.getSmoothedAct3SurfaceNormal(partialTick), 0.205
            );
         }

         if (!usesWormholeBodyClipping(player)) {
            return null;
         }

         TuskRotationHoleEntity hole = findOwnedTravelHole(entity);
         if (hole == null) {
            return null;
         }

         return new TuskWormholeClientState.BodyClipPlane(hole.getSmoothedAct3SurfacePosition(partialTick), hole.getSmoothedAct3SurfaceNormal(partialTick), 0.0);
      }

      return null;
   }

   public static Vec3 getDoingCameraFocus(LivingEntity entity, float partialTick) {
      if (entity instanceof Player player && ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_doing")) {
         TuskRotationHoleEntity hole = findOwnedTravelHole(entity);
         if (hole == null) {
            return null;
         }

         Vec3 normal = hole.getSmoothedAct3SurfaceNormal(partialTick);
         return hole.getSmoothedAct3SurfacePosition(partialTick).add(normal.scale(0.82));
      }

      return null;
   }

   private static boolean usesWormholeBodyClipping(Player player) {
      return ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_ready_right")
         || ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_ready_left")
         || ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_done")
         || ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_shoot_right")
         || ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act3_x_shoot_left");
   }

   private static TuskRotationHoleEntity findOwnedTravelHole(LivingEntity entity) {
      return entity != null && entity.level() != null
         ? entity.level()
            .getEntitiesOfClass(TuskRotationHoleEntity.class, entity.getBoundingBox().inflate(4.0), candidate -> candidate.isAct3TravelHole() && candidate.isOwnedBy(entity))
            .stream()
            .min((first, second) -> Double.compare(first.distanceToSqr(entity), second.distanceToSqr(entity)))
            .orElse(null)
         : null;
   }

   private static TuskRotationHoleEntity findOwnedHandEntryHole(LivingEntity entity) {
      return entity != null && entity.level() != null
         ? entity.level()
            .getEntitiesOfClass(
               TuskRotationHoleEntity.class,
               entity.getBoundingBox().inflate(2.5),
               candidate -> candidate.isAct3HandEntryHole() && !candidate.isCollapsing() && candidate.isOwnedBy(entity)
            )
            .stream()
            .min((first, second) -> Double.compare(first.distanceToSqr(entity), second.distanceToSqr(entity)))
            .orElse(null)
         : null;
   }

   public static float resolveRenderedRootYaw(LivingEntity entity, float fallbackYaw) {
      TuskWormholeClientState.WormholeState state = getFresh(entity);
      if (state != null && !(Math.abs(state.surfaceNormal.y) >= 0.25)) {
         Vec3 intoSurface = state.surfaceNormal.scale(-1.0);
         return (float)(Mth.atan2(-intoSurface.x, intoSurface.z) * 57.2957763671875);
      } else {
         return fallbackYaw;
      }
   }

   public static void applyRootOrientation(LivingEntity entity, PoseStack poseStack) {
      TuskWormholeClientState.WormholeState state = getFresh(entity);
      if (state != null && poseStack != null) {
         Vec3 modelUp = new Vec3(0.0, 1.0, 0.0);
         double angle = Math.acos(Mth.clamp(modelUp.dot(state.surfaceNormal), -1.0, 1.0));
         if (!(angle <= 1.0E-4)) {
            Vec3 axis = modelUp.cross(state.surfaceNormal);
            if (axis.lengthSqr() <= 1.0E-8) {
               axis = new Vec3(1.0, 0.0, 0.0);
            } else {
               axis = axis.normalize();
            }

            poseStack.translate(0.0, 0.9, 0.0);
            poseStack.mulPose(new Quaternionf().fromAxisAngleRad((float)axis.x, (float)axis.y, (float)axis.z, (float)angle));
            poseStack.translate(0.0, -0.9, 0.0);
         }
      }
   }

   public static Vec3 getAutomaticAimDirection(LivingEntity player) {
      TuskWormholeClientState.WormholeState state = getFresh(player);
      if (state != null && state.targetId >= 0 && player.level() != null) {
         if (player.level().getEntity(state.targetId) instanceof LivingEntity living && living.isAlive()) {
            Vec3 direction = living.getEyePosition().subtract(player.getEyePosition());
            return direction.lengthSqr() <= 1.0E-8 ? Vec3.ZERO : direction.normalize();
         }

         return Vec3.ZERO;
      } else {
         return Vec3.ZERO;
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
         } else {
            long gameTime = minecraft.level.getGameTime();
            Iterator<Entry<Integer, TuskWormholeClientState.WormholeState>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               if (gameTime - iterator.next().getValue().updatedGameTime > 8L) {
                  iterator.remove();
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      ACTIVE.clear();
   }

   private static TuskWormholeClientState.WormholeState getFresh(LivingEntity entity) {
      if (entity != null && entity.level() != null) {
         TuskWormholeClientState.WormholeState state = ACTIVE.get(entity.getId());
         return state != null && entity.level().getGameTime() - state.updatedGameTime <= 8L ? state : null;
      } else {
         return null;
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static float smoothStep(float edge0, float edge1, float value) {
      if (edge0 == edge1) {
         return value < edge0 ? 0.0F : 1.0F;
      } else {
         float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }
   }

   public static record BodyClipPlane(Vec3 surfacePosition, Vec3 surfaceNormal, double clipRadius) {
   }

   private static record WormholeState(Vec3 surfaceNormal, int targetId, long updatedGameTime) {
   }
}
