package com.jojo.mod.stand.theworld;

import com.jojo.mod.entity.RoadRollerEntity;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class TheWorldRoadRollerSequence {
   private static final Map<UUID, TheWorldRoadRollerSequence.State> ACTIVE = new HashMap<>();

   private TheWorldRoadRollerSequence() {
   }

   public static boolean start(ServerPlayer player) {
      if (player != null && !isActive(player) && TheWorldTimeStopManager.isOwner(player)) {
         repairStalePlayerPhysics(player);
         Vec3 start = player.position();
         float yaw = Mth.wrapDegrees(player.getYRot());
         Vec3 target = resolveImpactTarget(player);
         double apexY = start.y + 128.0;
         TheWorldRoadRollerMotion.MotionPlan plan = new TheWorldRoadRollerMotion.MotionPlan(start, target, apexY, apexY, apexY, yaw);
         RoadRollerEntity roadRoller = (RoadRollerEntity)((EntityType)ModEntities.ROAD_ROLLER.get()).create(player.serverLevel());
         if (roadRoller == null) {
            return false;
         } else {
            boolean previousNoGravity = player.isNoGravity();
            boolean previousNoPhysics = player.noPhysics;
            roadRoller.configure(player.getUUID(), plan, previousNoGravity, previousNoPhysics);
            roadRoller.setSequenceAge(1);
            Vec3 initialRoadRollerPosition = roadRoller.getAuthoredRoadRollerPosition(0.0F);
            roadRoller.moveTo(initialRoadRollerPosition.x, initialRoadRollerPosition.y, initialRoadRollerPosition.z, yaw, 0.0F);
            if (!player.serverLevel().addFreshEntity(roadRoller)) {
               roadRoller.discard();
               return false;
            } else {
               AbstractStandEntity stand = StandManager.findOwnedStand(player);
               UUID standUuid = stand == null ? null : stand.getUUID();
               boolean previousStandHidden = stand != null && stand.isVisuallyHidden();
               if (stand != null) {
                  stand.setVisuallyHidden(true);
               }

               ModNetwork.sendPlayerAnimationToTracking(player, "the_world_road_roller");
               Set<UUID> forcedViewers = startForcedCinematics(player, plan);
               TheWorldRoadRollerSequence.State state = new TheWorldRoadRollerSequence.State(
                  0, roadRoller.getUUID(), plan, previousNoGravity, previousNoPhysics, standUuid, previousStandHidden, forcedViewers
               );
               ACTIVE.put(player.getUUID(), state);
               TheWorldTimeStopManager.ensureRemaining(player, 465);
               applyPlayerPhysicsLock(player);
               applyAuthoredMovement(player, roadRoller, state);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public static void tick(ServerPlayer player) {
      if (player != null) {
         TheWorldRoadRollerSequence.State state = ACTIVE.get(player.getUUID());
         if (state != null) {
            RoadRollerEntity roadRoller = findRoadRoller(player.serverLevel(), state.roadRollerUuid);
            if (roadRoller != null && player.isAlive()) {
               state.age = Math.min(460, state.age + 1);
               roadRoller.setSequenceAge(state.age);
               applyPlayerPhysicsLock(player);
               applyAuthoredMovement(player, roadRoller, state);
               if (!state.explosionDamageApplied && state.age >= 420) {
                  state.explosionDamageApplied = true;
                  applyExplosionDamage(player, state.plan);
               }

               if (state.age >= 460) {
                  finish(player, roadRoller, state);
               }
            } else {
               cancel(player);
            }
         }
      }
   }

   public static boolean isActive(ServerPlayer player) {
      return player != null && ACTIVE.containsKey(player.getUUID());
   }

   public static void cancel(ServerPlayer player) {
      if (player != null) {
         TheWorldRoadRollerSequence.State state = ACTIVE.remove(player.getUUID());
         if (state != null) {
            RoadRollerEntity roadRoller = findRoadRoller(player.serverLevel(), state.roadRollerUuid);
            if (roadRoller != null) {
               roadRoller.discard();
            }

            ModNetwork.sendPlayerAnimationToTracking(player, "the_world_road_roller_stop");
            stopForcedCinematics(player, state);
            restoreStandPresentation(player, state);
            restorePlayerPhysics(player, state);
         }
      }
   }

   private static void finish(ServerPlayer player, RoadRollerEntity roadRoller, TheWorldRoadRollerSequence.State state) {
      ACTIVE.remove(player.getUUID());
      roadRoller.discard();
      ModNetwork.sendPlayerAnimationToTracking(player, "the_world_road_roller_stop");
      stopForcedCinematics(player, state);
      restoreStandPresentation(player, state);
      restorePlayerPhysics(player, state);
      TheWorldTimeStopManager.finish(player);
   }

   private static Set<UUID> startForcedCinematics(ServerPlayer caster, TheWorldRoadRollerMotion.MotionPlan plan) {
      Set<UUID> viewers = new HashSet<>();
      if (caster != null && plan != null) {
         Vec3 center = explosionCenter(plan);
         double radiusSqr = 144.0;

         for (ServerPlayer viewer : caster.serverLevel().players()) {
            if (viewer != caster && !viewer.isSpectator() && viewer.isAlive() && !(viewer.getBoundingBox().getCenter().distanceToSqr(center) > radiusSqr)) {
               viewers.add(viewer.getUUID());
               ModNetwork.sendRoadRollerCinematicStart(viewer, caster, plan, 0);
            }
         }

         return viewers;
      } else {
         return viewers;
      }
   }

   private static void stopForcedCinematics(ServerPlayer caster, TheWorldRoadRollerSequence.State state) {
      if (caster != null && state != null && !state.forcedViewerUuids.isEmpty()) {
         MinecraftServer server = caster.getServer();
         if (server != null) {
            for (UUID viewerUuid : state.forcedViewerUuids) {
               ServerPlayer viewer = server.getPlayerList().getPlayer(viewerUuid);
               if (viewer != null) {
                  ModNetwork.sendRoadRollerCinematicStop(viewer, caster.getUUID());
               }
            }
         }
      }
   }

   private static void applyExplosionDamage(ServerPlayer caster, TheWorldRoadRollerMotion.MotionPlan plan) {
      if (caster != null && plan != null) {
         ServerLevel level = caster.serverLevel();
         Vec3 center = explosionCenter(plan);
         double radius = 12.0;
         double radiusSqr = radius * radius;
         AABB searchBox = new AABB(center, center).inflate(radius);

         for (LivingEntity target : level.getEntitiesOfClass(
            LivingEntity.class, searchBox, living -> living != caster && living.isAlive() && !living.isRemoved() && !(living instanceof AbstractStandEntity)
         )) {
            if (!(target.getBoundingBox().getCenter().distanceToSqr(center) > radiusSqr)) {
               target.setSecondsOnFire(10);
               target.invulnerableTime = 0;
               target.hurt(target.damageSources().genericKill(), 200.0F);
            }
         }
      }
   }

   private static Vec3 explosionCenter(TheWorldRoadRollerMotion.MotionPlan plan) {
      return plan.target().add(0.0, 1.0, 0.0);
   }

   private static void restoreStandPresentation(ServerPlayer player, TheWorldRoadRollerSequence.State state) {
      if (player != null && state != null && state.standUuid != null) {
         if (player.serverLevel().getEntity(state.standUuid) instanceof AbstractStandEntity stand) {
            stand.setVisuallyHidden(state.previousStandHidden);
         }
      }
   }

   private static void applyAuthoredMovement(ServerPlayer player, RoadRollerEntity roadRoller, TheWorldRoadRollerSequence.State state) {
      Vec3 roadRollerPosition = TheWorldRoadRollerMotion.roadRollerPosition(state.plan, (float)state.age);
      roadRoller.setPos(roadRollerPosition.x, roadRollerPosition.y, roadRollerPosition.z);
      roadRoller.setYRot(state.plan.yaw());
      roadRoller.yRotO = state.plan.yaw();
      roadRoller.setDeltaMovement(Vec3.ZERO);
      Vec3 playerPosition = TheWorldRoadRollerMotion.playerPosition(state.plan, (float)state.age);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      player.hasImpulse = true;
      player.hurtMarked = true;
      player.setPos(playerPosition.x, playerPosition.y, playerPosition.z);
      float bodyYaw = TheWorldRoadRollerMotion.playerBodyYaw(state.plan);
      lockPlayerRenderFacing(player, bodyYaw);
   }

   private static void applyPlayerPhysicsLock(ServerPlayer player) {
      player.noPhysics = true;
      player.setNoGravity(true);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
   }

   private static void restorePlayerPhysics(ServerPlayer player, TheWorldRoadRollerSequence.State state) {
      boolean preserveNoGravity = state.previousNoGravity && (player.isSpectator() || player.getAbilities().flying);
      boolean preserveNoPhysics = state.previousNoPhysics && player.isSpectator();
      player.noPhysics = preserveNoPhysics;
      player.setNoGravity(preserveNoGravity);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      player.hasImpulse = true;
      player.hurtMarked = true;
   }

   private static void lockPlayerRenderFacing(ServerPlayer player, float yaw) {
      float locked = Mth.wrapDegrees(yaw);
      player.setYBodyRot(locked);
      player.yBodyRotO = locked;
      player.setYHeadRot(locked);
      player.yHeadRotO = locked;
   }

   public static void repairStalePlayerPhysics(ServerPlayer player) {
      if (player != null && !isActive(player) && !player.isSpectator() && !player.getAbilities().flying) {
         boolean changed = false;
         if (player.isNoGravity()) {
            player.setNoGravity(false);
            changed = true;
         }

         if (player.noPhysics) {
            player.noPhysics = false;
            changed = true;
         }

         if (changed) {
            Vec3 motion = player.getDeltaMovement();
            double y = player.onGround() ? motion.y : Math.min(motion.y, -0.08);
            player.setDeltaMovement(motion.x, y, motion.z);
            player.fallDistance = 0.0F;
            player.hasImpulse = true;
            player.hurtMarked = true;
         }
      }
   }

   private static RoadRollerEntity findRoadRoller(ServerLevel level, UUID uuid) {
      if (level != null && uuid != null) {
         return level.getEntity(uuid) instanceof RoadRollerEntity roadRoller ? roadRoller : null;
      } else {
         return null;
      }
   }

   private static Vec3 resolveImpactTarget(ServerPlayer player) {
      ServerLevel level = player.serverLevel();
      Vec3 start = player.position();
      double scanTopY = Math.min((double)level.getMaxBuildHeight() - 1.0, Math.max(start.y + 0.25, (double)level.getMinBuildHeight() + 2.0));
      double scanBottomY = (double)level.getMinBuildHeight() + 1.0;
      Vec3 scanStart = new Vec3(start.x, scanTopY, start.z);
      Vec3 scanEnd = new Vec3(start.x, scanBottomY, start.z);
      BlockHitResult groundHit = level.clip(new ClipContext(scanStart, scanEnd, Block.COLLIDER, Fluid.NONE, player));
      double groundY = groundHit.getType() == Type.MISS ? start.y : groundHit.getLocation().y;
      return new Vec3(start.x, groundY, start.z);
   }

   private static final class State {
      private int age;
      private final UUID roadRollerUuid;
      private final TheWorldRoadRollerMotion.MotionPlan plan;
      private final boolean previousNoGravity;
      private final boolean previousNoPhysics;
      private final UUID standUuid;
      private final boolean previousStandHidden;
      private final Set<UUID> forcedViewerUuids;
      private boolean explosionDamageApplied;

      private State(
         int age,
         UUID roadRollerUuid,
         TheWorldRoadRollerMotion.MotionPlan plan,
         boolean previousNoGravity,
         boolean previousNoPhysics,
         UUID standUuid,
         boolean previousStandHidden,
         Set<UUID> forcedViewerUuids
      ) {
         this.age = age;
         this.roadRollerUuid = roadRollerUuid;
         this.plan = plan;
         this.previousNoGravity = previousNoGravity;
         this.previousNoPhysics = previousNoPhysics;
         this.standUuid = standUuid;
         this.previousStandHidden = previousStandHidden;
         this.forcedViewerUuids = forcedViewerUuids == null ? new HashSet<>() : new HashSet<>(forcedViewerUuids);
      }
   }
}
