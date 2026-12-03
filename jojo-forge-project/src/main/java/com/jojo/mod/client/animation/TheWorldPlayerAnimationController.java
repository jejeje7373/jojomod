package com.jojo.mod.client.animation;

import com.jojo.mod.client.camera.CombatShoulderCamera;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.stand.TheWorldClientData;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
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
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldPlayerAnimationController {
   private static final Map<UUID, String> LAST_ASSIGNED = new HashMap<>();

   private TheWorldPlayerAnimationController() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            LAST_ASSIGNED.clear();
         } else {
            Map<UUID, AbstractStandEntity> standsByOwner = new HashMap<>();

            for (Entity entity : minecraft.level.entitiesForRendering()) {
               if (entity instanceof TheWorldStandEntity) {
                  TheWorldStandEntity stand = (TheWorldStandEntity)entity;
                  if (stand.isAlive()) {
                     stand.getOwnerUuid().ifPresent(owner -> standsByOwner.putIfAbsent(owner, stand));
                  }
               }
            }

            Set<UUID> activeOwners = new HashSet<>();

            for (Player player : minecraft.level.players()) {
               if (!ClientPlayerAnimationHandler.isAnimationActive(player, "the_world_road_roller") && !RoadRollerClientMovement.isSequenceActiveFor(player)) {
                  AbstractStandEntity stand = standsByOwner.get(player.getUUID());
                  if (stand != null && (player != minecraft.player || !StoneMaskUseSequence.isActive() && !StandArrowUseSequence.isActive())) {
                     activeOwners.add(player.getUUID());
                     StandActionState state = stand.getActionState();
                     if (player == minecraft.player && shouldFaceShoulderCrosshair(state)) {
                        faceShoulderCrosshair(minecraft, player);
                     } else if (state == StandActionState.PUNCH_RUSH || state == StandActionState.KICK_RUSH) {
                        lockBodyForwardWithStand(player, stand);
                     }

                     String animation = animationFor(player, state);
                     String previous = LAST_ASSIGNED.get(player.getUUID());
                     if (animation == null) {
                        if (previous != null && ClientPlayerAnimationHandler.isAnimationActive(player, previous)) {
                           ClientPlayerAnimationHandler.stopJojoAnimation(player);
                        }

                        LAST_ASSIGNED.remove(player.getUUID());
                     } else if ((!animation.equals(previous) || !ClientPlayerAnimationHandler.isAnimationActive(player, animation))
                        && ClientPlayerAnimationHandler.playAnimationIfChanged(player, animation)) {
                        LAST_ASSIGNED.put(player.getUUID(), animation);
                     }
                  }
               } else {
                  activeOwners.add(player.getUUID());
                  LAST_ASSIGNED.remove(player.getUUID());
               }
            }

            Iterator<Entry<UUID, String>> iterator = LAST_ASSIGNED.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<UUID, String> entry = iterator.next();
               if (!activeOwners.contains(entry.getKey())) {
                  Player playerx = minecraft.level.getPlayerByUUID(entry.getKey());
                  if (playerx != null && ClientPlayerAnimationHandler.isAnimationActive(playerx, entry.getValue())) {
                     ClientPlayerAnimationHandler.stopJojoAnimation(playerx);
                  }

                  iterator.remove();
               }
            }
         }
      }
   }

   private static String animationFor(Player player, StandActionState state) {
      return switch (state) {
         case COUNTER_READY -> "the_world_checkmate_ready";
         case COUNTER_ATTACK -> "the_world_checkmate_hit";
         case TIME_STOP_CAST -> "the_world_time_stop_long";
         case TIME_STOP_SHORT -> "the_world_time_stop_short";
         case NORMAL_KNIFE_THROW_1 -> "the_world_knife_throw_1";
         case NORMAL_KNIFE_THROW_2 -> "the_world_knife_throw_2";
         case PUNCH_RUSH, KICK_RUSH -> "the_world_idle";
         case IDLE, FOLLOWING, SUMMONING, DESUMMONING -> isStationary(player) ? "the_world_idle" : null;
         default -> null;
      };
   }

   private static boolean shouldFaceShoulderCrosshair(StandActionState state) {
      boolean chargingNormalTimeStop = state == StandActionState.TIME_STOP_CAST
         && !TheWorldClientData.isTimeStopActive()
         && (TheWorldClientData.isTimeStopCharging() || TheWorldClientData.isSkillHeld(5));
      boolean usingNormalTimeStopKnife = TheWorldClientData.isLocalTimeStopOwner()
         && !TheWorldClientData.isCounterTimeStop()
         && (
            TheWorldClientData.isKnifeCharging()
               || TheWorldClientData.isSkillHeld(2)
               || state == StandActionState.NORMAL_KNIFE_THROW_1
               || state == StandActionState.NORMAL_KNIFE_THROW_2
         );
      return chargingNormalTimeStop || usingNormalTimeStopKnife;
   }

   private static void faceShoulderCrosshair(Minecraft minecraft, Player player) {
      if (minecraft != null && minecraft.level != null && player != null && CombatShoulderCamera.isActive()) {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         if (camera != null && camera.isInitialized()) {
            Vector3f cameraLook = camera.getLookVector();
            Vec3 direction = new Vec3((double)cameraLook.x(), (double)cameraLook.y(), (double)cameraLook.z());
            if (direction.lengthSqr() < 1.0E-6) {
               direction = player.getViewVector(1.0F);
            }

            if (!(direction.lengthSqr() < 1.0E-6)) {
               direction = direction.normalize();
               Vec3 rayStart = camera.getPosition();
               Vec3 rayEnd = rayStart.add(direction.scale(96.0));
               BlockHitResult blockHit = minecraft.level.clip(new ClipContext(rayStart, rayEnd, Block.COLLIDER, Fluid.NONE, player));
               Vec3 target = blockHit.getType() == Type.MISS ? rayEnd : blockHit.getLocation();
               Vec3 bodyOrigin = player.position().add(0.0, (double)player.getBbHeight() * 0.58, 0.0);
               Vec3 horizontal = target.subtract(bodyOrigin).multiply(1.0, 0.0, 1.0);
               if (horizontal.lengthSqr() < 1.0E-6) {
                  horizontal = direction.multiply(1.0, 0.0, 1.0);
               }

               if (!(horizontal.lengthSqr() < 1.0E-6)) {
                  float bodyYaw = (float)(Mth.atan2(-horizontal.x, horizontal.z) * 57.2957763671875);
                  player.setYBodyRot(bodyYaw);
                  player.yBodyRotO = bodyYaw;
               }
            }
         }
      }
   }

   private static void lockBodyForwardWithStand(Player player, AbstractStandEntity stand) {
      float forwardYaw = stand.yBodyRot;
      player.setYBodyRot(forwardYaw);
      player.yBodyRotO = forwardYaw;
   }

   private static boolean isStationary(Player player) {
      return player != null && !player.isSprinting() ? player.getDeltaMovement().horizontalDistanceSqr() < 1.0E-4 : false;
   }
}
