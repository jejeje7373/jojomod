package com.jojo.mod.spin;

import com.jojo.mod.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class SpinHorseController {
   private static final int MAX_INPUT_AGE_TICKS = 5;
   private static final int STAMINA_RECOVERY_PER_TICK = 4;
   private static final Map<UUID, SpinHorseController.InputState> INPUTS = new HashMap<>();
   private static final Map<UUID, SpinHorseController.PendingDismount> PENDING_DISMOUNTS = new HashMap<>();

   private SpinHorseController() {
   }

   public static void acceptInput(ServerPlayer player, float forward, float strafe, boolean sprint, boolean jump) {
      if (SpinData.isSpinUser(player) && player.getVehicle() instanceof Horse horse && isControlledHorse(horse, player)) {
         INPUTS.put(
            player.getUUID(),
            new SpinHorseController.InputState(
               Float.isFinite(forward) ? Mth.clamp(forward, -1.0F, 1.0F) : 0.0F,
               Float.isFinite(strafe) ? Mth.clamp(strafe, -1.0F, 1.0F) : 0.0F,
               sprint,
               jump,
               player.serverLevel().getGameTime()
            )
         );
      } else {
         INPUTS.remove(player.getUUID());
      }
   }

   public static boolean prepareRiddenTick(Horse horse, Player rider) {
      if (rider instanceof ServerPlayer player && isControlledHorse(horse, player)) {
         SpinHorseController.InputState input = currentInput(player);
         SpinRuntime.State runtime = SpinRuntime.state(player);
         if (runtime.beginHorseControl(horse.getUUID(), horse.getYRot(), horse.onGround())) {
            runtime.setSmoothedHorseSpeed(SpinHorsePhysics.projectedSignedSpeed(horse.getDeltaMovement(), horse.getYRot()));
         }

         int previousStamina = SpinData.getHorseStamina(player);
         SpinHorsePhysics.StepResult step = SpinHorsePhysics.step(
            runtime.getHorseSteeringYaw(horse.getYRot()), runtime.getSmoothedHorseSpeed(), input.forward, input.strafe, input.sprint, previousStamina
         );
         double signedSpeed = step.signedSpeed();
         if (horse.horizontalCollision) {
            signedSpeed = SpinHorsePhysics.collisionBrake(signedSpeed);
         }

         runtime.setHorseSteeringYaw(step.yaw());
         runtime.setSmoothedHorseSpeed(signedSpeed);
         horse.setSprinting(step.sprinting() && Math.abs(signedSpeed) > 0.165);
         lockHorseAndRiderBody(horse, player, step.yaw());
         int stamina;
         if (step.sprinting() && Math.abs(signedSpeed) > 0.165) {
            stamina = Math.max(0, previousStamina - SpinHorsePhysics.sprintStaminaDrain(signedSpeed));
         } else {
            stamina = Math.min(1000, previousStamina + 4);
         }

         SpinData.setHorseStamina(player, stamina);
         syncStaminaIfNeeded(player, previousStamina, stamina);
         return true;
      }

      return false;
   }

   public static Vec3 riddenInput(ServerPlayer player) {
      SpinRuntime.State runtime = SpinRuntime.state(player);
      return new Vec3(0.0, 0.0, (double)SpinHorsePhysics.movementInput(runtime.getSmoothedHorseSpeed()));
   }

   public static Vec2 riddenRotation(ServerPlayer player, Horse horse) {
      return new Vec2(0.0F, SpinRuntime.state(player).getHorseSteeringYaw(horse.getYRot()));
   }

   public static float riddenSpeed(ServerPlayer player) {
      return SpinHorsePhysics.movementSpeed(SpinRuntime.state(player).getSmoothedHorseSpeed());
   }

   public static boolean isControlledHorse(Horse horse, LivingEntity rider) {
      if (rider instanceof ServerPlayer player && isControlledHorse(horse, player)) {
         return true;
      }

      return false;
   }

   public static boolean isNaturalSpinSprintActive(ServerPlayer player) {
      if (player != null && player.getVehicle() instanceof Horse horse && isControlledHorse(horse, player)) {
         SpinHorseController.InputState input = currentInput(player);
         return input.sprint && input.forward > 0.0F && SpinData.getHorseStamina(player) > 0;
      } else {
         return false;
      }
   }

   public static void beginDismount(ServerPlayer player, Horse horse) {
      if (player != null && horse != null && SpinData.isSpinUser(player)) {
         PENDING_DISMOUNTS.put(
            player.getUUID(),
            new SpinHorseController.PendingDismount(horse.getUUID(), horse.position(), horse.getYRot(), player.serverLevel().getGameTime() + 1L)
         );
      }
   }

   public static void cancelPendingDismount(ServerPlayer player) {
      if (player != null) {
         PENDING_DISMOUNTS.remove(player.getUUID());
      }
   }

   private static boolean isControlledHorse(Horse horse, ServerPlayer player) {
      return horse != null && player != null && SpinData.isSpinUser(player) && horse.getControllingPassenger() == player;
   }

   public static void tick(ServerPlayer player) {
      if (SpinData.isSpinUser(player)) {
         if (player.getVehicle() instanceof Horse horse && isControlledHorse(horse, player)) {
            return;
         }

         finishPendingDismount(player);
         SpinRuntime.State runtime = SpinRuntime.state(player);
         runtime.endHorseControl();
         int previousStamina = SpinData.getHorseStamina(player);
         int stamina = Math.min(1000, previousStamina + 4);
         SpinData.setHorseStamina(player, stamina);
         syncStaminaIfNeeded(player, previousStamina, stamina);
      }
   }

   private static void finishPendingDismount(ServerPlayer player) {
      SpinHorseController.PendingDismount pending = PENDING_DISMOUNTS.get(player.getUUID());
      if (pending != null && player.serverLevel().getGameTime() >= pending.readyGameTime) {
         PENDING_DISMOUNTS.remove(player.getUUID());
         if (!player.isPassenger() && player.isAlive()) {
            Vec3 horsePosition = pending.horsePosition;
            if (player.serverLevel().getEntity(pending.horseUuid) instanceof Horse horse && horse.isAlive()) {
               horsePosition = horse.position();
            }

            if (!(player.position().distanceToSqr(horsePosition) <= 12.25)) {
               Vec3 safe = findSafeDismount(player, horsePosition, pending.horseYaw);
               player.connection.teleport(safe.x, safe.y, safe.z, player.getYRot(), player.getXRot());
               player.setDeltaMovement(Vec3.ZERO);
               player.fallDistance = 0.0F;
            }
         }
      }
   }

   private static Vec3 findSafeDismount(ServerPlayer player, Vec3 horsePosition, float horseYaw) {
      ServerLevel level = player.serverLevel();
      float yawRadians = horseYaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      Vec3[] horizontalOffsets = new Vec3[]{right.scale(1.35), right.scale(-1.35), forward.scale(-1.45), forward.scale(1.45)};
      double[] verticalOffsets = new double[]{0.0, 0.5, 1.0, -0.5, -1.0, 1.5};

      for (Vec3 horizontal : horizontalOffsets) {
         for (double vertical : verticalOffsets) {
            Vec3 candidate = horsePosition.add(horizontal).add(0.0, vertical, 0.0);
            if (isSafeStandingPosition(level, player, candidate)) {
               return candidate;
            }
         }
      }

      return horsePosition.add(0.0, 0.35, 0.0);
   }

   private static boolean isSafeStandingPosition(ServerLevel level, ServerPlayer player, Vec3 candidate) {
      double halfWidth = (double)player.getBbWidth() * 0.5;
      AABB body = new AABB(
         candidate.x - halfWidth,
         candidate.y,
         candidate.z - halfWidth,
         candidate.x + halfWidth,
         candidate.y + (double)player.getBbHeight(),
         candidate.z + halfWidth
      );
      if (!level.noCollision(player, body)) {
         return false;
      } else {
         AABB supportProbe = body.move(0.0, -0.12, 0.0);
         return level.getBlockCollisions(player, supportProbe).iterator().hasNext();
      }
   }

   public static boolean isCompleteGoldenRotationActive(ServerPlayer player) {
      return player != null && SpinRuntime.state(player).isCompleteGoldenRotationActive();
   }

   private static void lockHorseAndRiderBody(Horse horse, ServerPlayer player, float yaw) {
      horse.setYRot(yaw);
      horse.setYHeadRot(yaw);
      horse.setYBodyRot(yaw);
      player.yBodyRot = yaw;
      player.yBodyRotO = horse.yRotO;
   }

   private static void syncStaminaIfNeeded(ServerPlayer player, int previousStamina, int stamina) {
      if (stamina != previousStamina && (player.tickCount % 3 == 0 || stamina == 0)) {
         ModNetwork.sendSpinSync(player);
      }
   }

   private static SpinHorseController.InputState currentInput(ServerPlayer player) {
      SpinHorseController.InputState state = INPUTS.get(player.getUUID());
      return state != null && player.serverLevel().getGameTime() - state.gameTime <= 5L ? state : SpinHorseController.InputState.NONE;
   }

   public static void clear(ServerPlayer player) {
      if (player != null) {
         INPUTS.remove(player.getUUID());
         PENDING_DISMOUNTS.remove(player.getUUID());
      }
   }

   private static record InputState(float forward, float strafe, boolean sprint, boolean jump, long gameTime) {
      private static final SpinHorseController.InputState NONE = new SpinHorseController.InputState(0.0F, 0.0F, false, false, -9223372036854775808L);
   }

   private static record PendingDismount(UUID horseUuid, Vec3 horsePosition, float horseYaw, long readyGameTime) {
   }
}
