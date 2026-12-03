package com.jojo.mod.entity;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.network.NetworkHooks;

public final class TuskRotationHoleEntity extends Entity {
   public static final int ROLE_MOBILE = 0;
   public static final int ROLE_ORIGIN_VORTEX = 1;
   public static final int ROLE_ACT3_HEAD = 2;
   public static final int ROLE_ACT3_TRAVEL = 3;
   public static final int ROLE_ACT3_HAND_ENTRY = 4;
   public static final int ROLE_ACT3_HAND_EXIT = 5;
   public static final int LIFETIME = 160;
   public static final int ACT3_LIFETIME = 400;
   public static final int ACT4_V_CINEMATIC_SHRINK_START = 121;
   public static final int ACT4_V_CINEMATIC_LIFETIME = 141;
   public static final int TARGET_COLLAPSE_DURATION = 16;
   private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private static final EntityDataAccessor<Integer> TARGET_ID = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> SURFACE_COLOR = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> SURFACE_NORMAL_X = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> SURFACE_NORMAL_Y = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> SURFACE_NORMAL_Z = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> TRAVEL_X = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> TRAVEL_Y = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> TRAVEL_Z = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> ATTACHED_TO_TARGET = SynchedEntityData.defineId(
      TuskRotationHoleEntity.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Boolean> SEEKS_HEART = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> TARGET_COLLAPSE_TICKS = SynchedEntityData.defineId(
      TuskRotationHoleEntity.class, EntityDataSerializers.INT
   );
   private static final EntityDataAccessor<Float> ATTACH_LOCAL_X = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACH_LOCAL_Y = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACH_LOCAL_Z = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACH_NORMAL_X = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACH_NORMAL_Y = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACH_NORMAL_Z = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> FIRING_RIGHT = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> HAND_RELEASED = SynchedEntityData.defineId(TuskRotationHoleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> ACT4_V_RUSH_MARKER = SynchedEntityData.defineId(
      TuskRotationHoleEntity.class, EntityDataSerializers.BOOLEAN
   );
   private static final double SURFACE_SPEED = 0.4;
   private static final double SURFACE_OFFSET = 0.026;
   private static final double TARGET_CAPTURE_DISTANCE = 0.34;
   private static final double HEART_CRAWL_SPEED = 0.085;
   private static final double ACT3_MAX_SURFACE_STEP = 0.08;
   private static final double ACT3_TRANSITION_CAPTURE_DISTANCE = 0.16;
   private static final double ACT3_TRANSITION_APPROACH_DOT = 0.52;
   private static final double ACT3_SAME_FACE_SNAP_DISTANCE = 0.12;
   private static final double ACT3_FALLBACK_CAPTURE_DISTANCE = 0.28;
   private static final double ACT3_CONVEX_EDGE_INSET = 0.14;
   private static final double ACT3_MAX_CONTACT_CORRECTION = 0.16;
   private static final double ACT3_REVERSE_TRANSITION_UNLOCK_DISTANCE = 0.42;
   private static final double ACT3_CLIENT_POSITION_BLEND = 0.42;
   private static final double ACT3_CLIENT_NORMAL_BLEND = 0.26;
   private static final float HOLE_DAMAGE = 2.0F;
   private static final int HOLE_DAMAGE_INTERVAL = 10;
   private static final float ACT3_SURFACE_DAMAGE = 0.4F;
   private static final int ACT3_SURFACE_DAMAGE_INTERVAL = 2;
   private static final double ACT3_SURFACE_DAMAGE_RADIUS = 0.62;
   private static final double ACT3_SURFACE_DAMAGE_MAX_GAP = 0.18;
   private static final double ACT3_SURFACE_DAMAGE_BACK_TOLERANCE = 0.08;
   private static final int DEFAULT_SURFACE_COLOR = 7892834;
   private static final int MAX_CLIENT_TRAIL_SAMPLES = 96;
   private static final int CLIENT_TRAIL_LIFETIME = 120;
   private static final Vec3[] SURFACE_PROBES = new Vec3[]{
      new Vec3(0.0, 1.0, 0.0), new Vec3(0.0, -1.0, 0.0), new Vec3(1.0, 0.0, 0.0), new Vec3(-1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0), new Vec3(0.0, 0.0, -1.0)
   };
   private final ArrayDeque<TuskRotationHoleEntity.TrailSample> clientTrailSamples = new ArrayDeque<>();
   private Vec3 lastClientTrailPosition;
   private Vec3 clientPreviousVisualPosition;
   private Vec3 clientVisualPosition;
   private Vec3 clientPreviousVisualNormal;
   private Vec3 clientVisualNormal;
   private int attachedDamageTicks;
   private Vec3 act3BlockedReverseNormal;
   private double act3DistanceSinceTransition;
   private Vec3 act3MovementForward = Vec3.ZERO;
   private Vec3 act3MovementLeft = Vec3.ZERO;
   private int clientAct3HandReleaseTicks;

   public TuskRotationHoleEntity(EntityType<?> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   public TuskRotationHoleEntity(Level level, ServerPlayer owner, Vec3 position, LivingEntity target, Vec3 surfaceNormal, int role, int surfaceColor) {
      this((EntityType<?>)ModEntities.TUSK_ROTATION_HOLE.get(), level);
      Vec3 normal = safeNormal(surfaceNormal, target == null ? new Vec3(0.0, 1.0, 0.0) : position.subtract(target.getBoundingBox().getCenter()));
      this.setPos(position.add(normal.scale(0.026)));
      this.entityData.set(OWNER, Optional.of(owner.getUUID()));
      this.entityData.set(TARGET_ID, target == null ? -1 : target.getId());
      this.entityData.set(ROLE, sanitizeRole(role));
      this.entityData.set(SURFACE_COLOR, sanitizeSurfaceColor(surfaceColor, 7892834));
      this.setSurfaceNormal(normal);
      this.setTravelDirection(Vec3.ZERO);
      this.entityData.set(ATTACHED_TO_TARGET, (role == 0 || role == 2 || role == 4) && target != null);
      this.entityData.set(SEEKS_HEART, role == 0 && target == null);
      if ((role == 0 || role == 2 || role == 4) && target != null) {
         this.captureTargetAttachment(target, normal);
      }
   }

   protected void defineSynchedData() {
      this.entityData.define(OWNER, Optional.empty());
      this.entityData.define(TARGET_ID, -1);
      this.entityData.define(ROLE, 0);
      this.entityData.define(SURFACE_COLOR, 7892834);
      this.entityData.define(SURFACE_NORMAL_X, 0.0F);
      this.entityData.define(SURFACE_NORMAL_Y, 1.0F);
      this.entityData.define(SURFACE_NORMAL_Z, 0.0F);
      this.entityData.define(TRAVEL_X, 0.0F);
      this.entityData.define(TRAVEL_Y, 0.0F);
      this.entityData.define(TRAVEL_Z, 0.0F);
      this.entityData.define(ATTACHED_TO_TARGET, false);
      this.entityData.define(SEEKS_HEART, false);
      this.entityData.define(TARGET_COLLAPSE_TICKS, 0);
      this.entityData.define(ATTACH_LOCAL_X, 0.0F);
      this.entityData.define(ATTACH_LOCAL_Y, 0.0F);
      this.entityData.define(ATTACH_LOCAL_Z, 0.0F);
      this.entityData.define(ATTACH_NORMAL_X, 0.0F);
      this.entityData.define(ATTACH_NORMAL_Y, 0.0F);
      this.entityData.define(ATTACH_NORMAL_Z, 1.0F);
      this.entityData.define(FIRING_RIGHT, true);
      this.entityData.define(HAND_RELEASED, false);
      this.entityData.define(ACT4_V_RUSH_MARKER, false);
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         LivingEntity target = this.resolveTarget();
         if (this.isAttachedToTarget() && target != null) {
            this.followTargetAttachmentClient(target);
         }

         this.tickAct3ClientSmoothing();
         this.tickAct3HandReleaseAnimation();
         this.tickClientTrail();
      } else if (this.tickCount >= this.getVisualLifetime()) {
         this.discard();
      } else if (this.isCollapsing()) {
         this.tickTargetCollapse();
      } else if (this.isAct3HeadHole() || this.isAct3HandEntryHole()) {
         this.followAct3HeadAttachment();
      } else if (this.isAct3TravelHole()) {
         this.tickAct3SurfaceDamage();
      } else if (!this.isAct3HandExitHole()) {
         if (this.isOriginVortex()) {
            this.stopMoving();
         } else {
            ServerPlayer owner = this.resolveOwner();
            if (owner == null) {
               this.stopMoving();
            } else {
               LivingEntity target = this.resolveTarget();
               if (!isValidTarget(owner, target)) {
                  if (this.isAttachedToTarget()) {
                     this.beginTargetCollapse();
                     return;
                  }

                  if (!this.seeksHeart()) {
                     this.entityData.set(TARGET_ID, -1);
                     this.attachedDamageTicks = 0;
                     this.stopMoving();
                     return;
                  }

                  target = this.findNearestTarget(owner);
                  this.entityData.set(TARGET_ID, target == null ? -1 : target.getId());
                  this.entityData.set(ATTACHED_TO_TARGET, false);
                  this.attachedDamageTicks = 0;
               }

               if (target == null) {
                  this.stopMoving();
               } else if ((Boolean)this.entityData.get(ATTACHED_TO_TARGET)) {
                  this.followTargetAttachment(owner, target);
               } else if (distanceToBox(this.position(), target.getBoundingBox()) <= 0.34) {
                  this.attachToTarget(owner, target);
                  this.followTargetAttachment(owner, target);
               } else {
                  Vec3 targetSurface = target.position().add(0.0, Math.min(0.3, (double)target.getBbHeight() * 0.18), 0.0);
                  this.crawlAcrossSurface(targetSurface);
               }
            }
         }
      }
   }

   private void followAct3HeadAttachment() {
      ServerPlayer owner = this.resolveOwner();
      LivingEntity target = this.resolveTarget();
      if (owner != null && owner.isAlive() && target == owner && this.isAttachedToTarget()) {
         this.followTargetAttachmentClient(target);
         this.setTravelDirection(Vec3.ZERO);
         this.hasImpulse = true;
      } else {
         this.discard();
      }
   }

   private ServerPlayer resolveOwner() {
      return this.level() instanceof ServerLevel serverLevel
         ? ((Optional<UUID>)this.entityData.get(OWNER))
            .<Player>map(serverLevel::getPlayerByUUID)
            .filter(ServerPlayer.class::isInstance)
            .map(ServerPlayer.class::cast)
            .orElse(null)
         : null;
   }

   private LivingEntity resolveTarget() {
      return this.level().getEntity((Integer)this.entityData.get(TARGET_ID)) instanceof LivingEntity living ? living : null;
   }

   private LivingEntity findNearestTarget(ServerPlayer var1) {
      AABB var2 = new AABB(
         this.getX() - 12.0, this.getY() - 2.5, this.getZ() - 12.0, this.getX() + 12.0, this.getY() + 4.5, this.getZ() + 12.0
      );
      return this.level()
         .getEntitiesOfClass(LivingEntity.class, var2, candidate -> isValidTarget(var1, candidate))
         .stream()
         .min(Comparator.comparingDouble(this::distanceToSqr))
         .orElse(null);
   }

   private static boolean isValidTarget(ServerPlayer owner, LivingEntity candidate) {
      return candidate != null
         && candidate != owner
         && candidate.isAlive()
         && !candidate.isRemoved()
         && !(candidate instanceof AbstractStandEntity)
         && (!(candidate instanceof AbstractHorse horse) || !horse.isTamed())
         && !owner.isAlliedTo(candidate)
         && CombatTargetRules.canReceiveJojoAttack(owner, candidate);
   }

   private void crawlAcrossSurface(Vec3 destination) {
      Vec3 normal = this.getSurfaceNormal();
      Vec3 towardTarget = destination.subtract(this.position());
      Vec3 tangent = towardTarget.subtract(normal.scale(towardTarget.dot(normal)));
      if (tangent.lengthSqr() <= 1.0E-7) {
         tangent = fallbackTangent(normal);
      } else {
         tangent = tangent.normalize();
      }

      Vec3 lateral = safeNormal(normal.cross(tangent), fallbackTangent(normal));
      Vec3[] candidates = new Vec3[]{
         this.position().add(tangent.scale(0.4)),
         this.position().add(tangent.scale(0.22000000000000003)).subtract(normal.scale(0.288)),
         this.position().add(tangent.scale(0.22000000000000003)).add(normal.scale(0.288)),
         this.position().add(tangent.scale(0.264)).add(lateral.scale(0.23199999999999998)),
         this.position().add(tangent.scale(0.264)).subtract(lateral.scale(0.23199999999999998)),
         this.position().add(lateral.scale(0.34400000000000003)),
         this.position().subtract(lateral.scale(0.34400000000000003)),
         this.position().subtract(tangent.scale(0.18000000000000002))
      };
      TuskRotationHoleEntity.SurfaceContact best = null;
      double bestScore = 1.0 / 0.0;

      for (Vec3 candidate : candidates) {
         TuskRotationHoleEntity.SurfaceContact contact = this.findSurfaceContact(candidate, normal);
         if (contact != null) {
            Vec3 movement = contact.position().subtract(this.position());
            if (!(movement.lengthSqr() <= 4.0E-4) && !(movement.lengthSqr() > 1.44)) {
               double progress = movement.dot(tangent);
               double continuity = 1.0 - clampDot(contact.normal(), normal);
               double score = contact.position().distanceToSqr(destination) + continuity * 0.24 - progress * 0.38;
               if (score < bestScore) {
                  best = contact;
                  bestScore = score;
               }
            }
         }
      }

      if (best == null) {
         this.stopMoving();
      } else {
         Vec3 movement = best.position().subtract(this.position());
         this.setSurfaceNormal(best.normal());
         this.updateSurfaceColor(best.blockPos());
         this.moveHole(best.position(), movement);
      }
   }

   public boolean moveAct3AcrossSurface(float forwardInput, float leftInput, Vec3 viewForward, double speed) {
      float clampedForwardInput = Mth.clamp(forwardInput, -1.0F, 1.0F);
      float clampedLeftInput = Mth.clamp(leftInput, -1.0F, 1.0F);
      boolean hasMovementInput = Math.abs(clampedForwardInput) > 1.0E-4F || Math.abs(clampedLeftInput) > 1.0E-4F;
      Vec3 currentNormal = this.getSurfaceNormal();
      TuskRotationHoleEntity.SurfaceMovementFrame movementFrame = this.resolveAct3MovementFrame(currentNormal, viewForward);
      Vec3 forward = movementFrame.forward();
      Vec3 left = movementFrame.left();
      this.act3MovementForward = forward;
      this.act3MovementLeft = left;
      Vec3 cameraRelativeDirection = forward.scale((double)clampedForwardInput).add(left.scale((double)clampedLeftInput));
      if (this.isAct3TravelHole() && hasMovementInput && !(speed <= 0.0)) {
         return this.moveAct3AlongSurface(cameraRelativeDirection, speed);
      } else {
         this.stopMoving();
         return false;
      }
   }

   public boolean moveAct3HandAcrossSurface(Vec3 viewForward, double speed) {
      if (this.isAct3HandExitHole() && !(speed <= 0.0)) {
         Vec3 normal = this.getSurfaceNormal();
         Vec3 direction = this.getTravelDirection().subtract(normal.scale(this.getTravelDirection().dot(normal)));
         Vec3 requested = viewForward == null ? Vec3.ZERO : viewForward.subtract(normal.scale(viewForward.dot(normal)));
         if (normal.y >= 0.75 && requested.lengthSqr() > 1.0E-8) {
            direction = requested;
         } else if (direction.lengthSqr() <= 1.0E-8 && requested.lengthSqr() > 1.0E-8) {
            direction = requested;
         }

         if (direction.lengthSqr() <= 1.0E-8) {
            Vec3 horizontal = viewForward == null ? Vec3.ZERO : new Vec3(viewForward.x, 0.0, viewForward.z);
            direction = horizontal.subtract(normal.scale(horizontal.dot(normal)));
         }

         if (direction.lengthSqr() <= 1.0E-8) {
            direction = fallbackTangent(normal);
         }

         return this.moveAct3AlongSurface(direction, speed);
      } else {
         this.stopMoving();
         return false;
      }
   }

   private boolean moveAct3AlongSurface(Vec3 requestedDirection, double speed) {
      if (requestedDirection != null && !(requestedDirection.lengthSqr() <= 1.0E-8) && !(speed <= 0.0)) {
         Vec3 before = this.position();
         Vec3 transportedDirection = requestedDirection.normalize();
         boolean transitionLocked = false;
         int steps = Math.max(1, Mth.ceil(speed / 0.08));
         double stepDistance = speed / (double)steps;
         double movementBudget = speed + 0.16;

         for (int step = 0; step < steps; step++) {
            Vec3 previousNormal = this.getSurfaceNormal();
            Vec3 tangent = transportedDirection.subtract(previousNormal.scale(transportedDirection.dot(previousNormal)));
            if (tangent.lengthSqr() <= 1.0E-8) {
               break;
            }

            tangent = tangent.normalize();
            Vec3 candidate = this.position().add(tangent.scale(stepDistance));
            TuskRotationHoleEntity.SurfaceContact contact = this.findAct3SurfaceContact(candidate, previousNormal, tangent, !transitionLocked);
            if (contact == null) {
               contact = this.findAct3SurfaceContact(candidate.add(tangent.scale(stepDistance * 0.75)), previousNormal, tangent, !transitionLocked);
            }

            if (contact == null) {
               break;
            }

            Vec3 nextNormal = contact.normal();
            boolean surfaceChanged = clampDot(previousNormal, nextNormal) < 0.999;
            Vec3 nextDirection = surfaceChanged ? transportAcrossSurface(tangent, previousNormal, nextNormal) : tangent;
            Vec3 movement = contact.position().subtract(this.position());
            double movementLength = movement.length();
            if (movementLength > stepDistance + 0.16 || movementLength > movementBudget) {
               break;
            }

            this.setSurfaceNormal(nextNormal);
            this.updateSurfaceColor(contact.blockPos());
            this.moveHole(contact.position(), movement);
            movementBudget -= movementLength;
            if (surfaceChanged) {
               transitionLocked = true;
               this.act3BlockedReverseNormal = previousNormal;
               this.act3DistanceSinceTransition = 0.0;
               this.act3MovementForward = transportAcrossSurface(this.act3MovementForward, previousNormal, nextNormal);
               this.act3MovementLeft = transportAcrossSurface(this.act3MovementLeft, previousNormal, nextNormal);
               transportedDirection = nextDirection;
            } else {
               this.act3DistanceSinceTransition += movementLength;
               if (this.act3DistanceSinceTransition >= 0.42) {
                  this.act3BlockedReverseNormal = null;
               }

               transportedDirection = tangent;
            }
         }

         Vec3 totalMovement = this.position().subtract(before);
         if (totalMovement.lengthSqr() <= 1.0E-8) {
            this.stopMoving();
            return false;
         } else {
            this.setTravelDirection(totalMovement);
            this.setDeltaMovement(totalMovement);
            return true;
         }
      } else {
         this.stopMoving();
         return false;
      }
   }

   private TuskRotationHoleEntity.SurfaceMovementFrame resolveAct3MovementFrame(Vec3 surfaceNormal, Vec3 viewForward) {
      Vec3 normal = safeNormal(surfaceNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 horizontalView = viewForward == null ? Vec3.ZERO : new Vec3(viewForward.x, 0.0, viewForward.z);
      if (horizontalView.lengthSqr() <= 1.0E-8) {
         horizontalView = new Vec3(this.act3MovementForward.x, 0.0, this.act3MovementForward.z);
      }

      Vec3 cameraForward = safeNormal(horizontalView, new Vec3(0.0, 0.0, 1.0));
      Vec3 cameraLeft = safeNormal(worldUp.cross(cameraForward), new Vec3(1.0, 0.0, 0.0));
      if (normal.y >= 0.75) {
         return new TuskRotationHoleEntity.SurfaceMovementFrame(cameraForward, cameraLeft);
      } else if (normal.y <= -0.75) {
         return new TuskRotationHoleEntity.SurfaceMovementFrame(cameraForward.scale(-1.0), cameraLeft);
      } else {
         double cameraFacing = cameraForward.dot(normal);
         double verticalSign = Math.abs(cameraFacing) > 0.1 ? -Math.signum(cameraFacing) : 1.0;
         Vec3 forward = worldUp.scale(verticalSign);
         Vec3 left = safeNormal(normal.cross(worldUp), fallbackTangent(normal));
         Vec3 cameraLeftTangent = cameraLeft.subtract(normal.scale(cameraLeft.dot(normal)));
         Vec3 leftReference = cameraLeftTangent.lengthSqr() > 1.0E-4
            ? cameraLeftTangent
            : this.act3MovementLeft.subtract(normal.scale(this.act3MovementLeft.dot(normal)));
         if (leftReference.lengthSqr() > 1.0E-8 && left.dot(leftReference) < 0.0) {
            left = left.scale(-1.0);
         }

         return new TuskRotationHoleEntity.SurfaceMovementFrame(forward, left);
      }
   }

   private TuskRotationHoleEntity.SurfaceContact findAct3SurfaceContact(Vec3 candidate, Vec3 preferredNormal, Vec3 movementTangent, boolean allowTransition) {
      Vec3 currentNormal = safeNormal(preferredNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 tangent = safeNormal(movementTangent, fallbackTangent(currentNormal));
      TuskRotationHoleEntity.SurfaceContact preferred = this.probeSurface(candidate, currentNormal);
      double sameFaceDistanceSqr = 0.0144;
      if (preferred != null && (clampDot(preferred.normal(), currentNormal) < 0.999 || preferred.position().distanceToSqr(candidate) > sameFaceDistanceSqr)) {
         preferred = null;
      }

      if (!allowTransition) {
         return preferred;
      } else {
         TuskRotationHoleEntity.SurfaceContact bestTransition = null;
         double bestTransitionScore = 1.0 / 0.0;
         double captureDistanceSqr = 0.0256;

         for (Vec3 probeNormal : SURFACE_PROBES) {
            if (!(Math.abs(clampDot(probeNormal, currentNormal)) > 0.1)) {
               TuskRotationHoleEntity.SurfaceContact contact = this.probeSurface(candidate, probeNormal);
               if (contact != null
                  && !(Math.abs(clampDot(contact.normal(), currentNormal)) > 0.1)
                  && (this.act3BlockedReverseNormal == null || !(clampDot(contact.normal(), this.act3BlockedReverseNormal) > 0.999))) {
                  double approach = -tangent.dot(contact.normal());
                  if (!(approach < 0.52)) {
                     double distance = contact.position().distanceToSqr(candidate);
                     if (!(distance > captureDistanceSqr)) {
                        double score = distance - approach * 0.025;
                        if (score < bestTransitionScore) {
                           bestTransition = contact;
                           bestTransitionScore = score;
                        }
                     }
                  }
               }
            }
         }

         if (bestTransition != null) {
            return bestTransition;
         } else if (preferred != null) {
            return preferred;
         } else {
            TuskRotationHoleEntity.SurfaceContact bestFallback = null;
            double bestFallbackScore = 1.0 / 0.0;
            double fallbackDistanceSqr = 0.07840000000000001;

            for (Vec3 probeNormalx : SURFACE_PROBES) {
               if (!(Math.abs(clampDot(probeNormalx, currentNormal)) > 0.1)) {
                  TuskRotationHoleEntity.SurfaceContact contact = this.probeSurface(candidate, probeNormalx);
                  if (contact != null
                     && !(Math.abs(clampDot(contact.normal(), currentNormal)) > 0.1)
                     && (this.act3BlockedReverseNormal == null || !(clampDot(contact.normal(), this.act3BlockedReverseNormal) > 0.999))) {
                     double score = contact.position().distanceToSqr(candidate);
                     if (!(score > fallbackDistanceSqr) && score < bestFallbackScore) {
                        bestFallback = contact;
                        bestFallbackScore = score;
                     }
                  }
               }
            }

            if (bestFallback != null) {
               return bestFallback;
            } else {
               Vec3 insetCandidate = candidate.subtract(currentNormal.scale(0.14));
               double convexCapture = 0.42000000000000004;
               double convexCaptureSqr = convexCapture * convexCapture;

               for (Vec3 probeNormalxx : SURFACE_PROBES) {
                  if (!(Math.abs(clampDot(probeNormalxx, currentNormal)) > 0.1)) {
                     TuskRotationHoleEntity.SurfaceContact contact = this.probeSurface(insetCandidate, probeNormalxx);
                     if (contact != null
                        && !(Math.abs(clampDot(contact.normal(), currentNormal)) > 0.1)
                        && !(tangent.dot(contact.normal()) < 0.52)
                        && !(contact.position().distanceToSqr(candidate) > convexCaptureSqr)
                        && (this.act3BlockedReverseNormal == null || !(clampDot(contact.normal(), this.act3BlockedReverseNormal) > 0.999))) {
                        double score = contact.position().distanceToSqr(candidate);
                        if (score < bestFallbackScore) {
                           bestFallback = contact;
                           bestFallbackScore = score;
                        }
                     }
                  }
               }

               return bestFallback;
            }
         }
      }
   }

   public void updateAct3HeadAttachment(LivingEntity target, Vec3 surfacePosition, Vec3 surfaceNormal) {
      if (!this.level().isClientSide() && (this.isAct3HeadHole() || this.isAct3HandEntryHole()) && target != null && surfacePosition != null) {
         Vec3 normal = safeNormal(surfaceNormal, this.position().subtract(target.getBoundingBox().getCenter()));
         Vec3 nextPosition = surfacePosition.add(normal.scale(0.026));
         this.setDeltaMovement(nextPosition.subtract(this.position()));
         this.setPos(nextPosition);
         this.setSurfaceNormal(normal);
         this.setTravelDirection(Vec3.ZERO);
         this.entityData.set(TARGET_ID, target.getId());
         this.entityData.set(ATTACHED_TO_TARGET, true);
         this.captureTargetAttachment(target, normal);
         this.hasImpulse = true;
      }
   }

   public void beginAct3Collapse() {
      if (this.isAct3Hole() && !this.isCollapsing()) {
         this.entityData.set(TARGET_COLLAPSE_TICKS, 16);
         this.stopMoving();
         this.hasImpulse = true;
      }
   }

   private TuskRotationHoleEntity.SurfaceContact findSurfaceContact(Vec3 candidate, Vec3 preferredNormal) {
      TuskRotationHoleEntity.SurfaceContact best = this.probeSurface(candidate, preferredNormal);
      double bestScore = best == null ? 1.0 / 0.0 : contactScore(best, candidate, preferredNormal);

      for (Vec3 probeNormal : SURFACE_PROBES) {
         TuskRotationHoleEntity.SurfaceContact contact = this.probeSurface(candidate, probeNormal);
         if (contact != null) {
            double score = contactScore(contact, candidate, preferredNormal);
            if (score < bestScore) {
               best = contact;
               bestScore = score;
            }
         }
      }

      return best;
   }

   private TuskRotationHoleEntity.SurfaceContact probeSurface(Vec3 candidate, Vec3 probeNormal) {
      Vec3 direction = safeNormal(probeNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 start = candidate.add(direction.scale(0.62));
      Vec3 end = candidate.subtract(direction.scale(1.06));
      BlockHitResult result = this.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, this));
      if (result.getType() != Type.BLOCK) {
         return null;
      } else {
         Vec3 hitNormal = Vec3.atLowerCornerOf(result.getDirection().getNormal());
         Vec3 snappedPosition = result.getLocation().add(hitNormal.scale(0.026));
         return new TuskRotationHoleEntity.SurfaceContact(snappedPosition, hitNormal, result.getBlockPos());
      }
   }

   private static double contactScore(TuskRotationHoleEntity.SurfaceContact contact, Vec3 candidate, Vec3 preferredNormal) {
      double distance = contact.position().distanceToSqr(candidate);
      double continuity = 1.0 - clampDot(contact.normal(), preferredNormal);
      return distance + continuity * 0.1;
   }

   private void attachToTarget(ServerPlayer owner, LivingEntity target) {
      Vec3 horizontal = owner.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
      if (horizontal.lengthSqr() <= 1.0E-7) {
         horizontal = new Vec3(0.0, 0.0, 1.0);
      }

      Vec3 sideNormal = safeNormal(horizontal, new Vec3(0.0, 0.0, 1.0));
      double bodyRadius = Math.max(0.2, (double)target.getBbWidth() * 0.5 + 0.026);
      double attachmentY = Math.max(target.getY() + 0.04, Math.min(target.getY() + (double)target.getBbHeight() - 0.04, this.getY()));
      Vec3 attachmentPosition = new Vec3(
         target.getX() + sideNormal.x * bodyRadius, attachmentY, target.getZ() + sideNormal.z * bodyRadius
      );
      this.setPos(attachmentPosition);
      this.setSurfaceNormal(sideNormal);
      this.captureTargetAttachment(target, sideNormal);
      this.entityData.set(ATTACHED_TO_TARGET, true);
      this.attachedDamageTicks = 0;
      if (this.isAct4VRushMarker()) {
         TuskCombatHandler.beginAct4VRemoteRush(owner, target, this);
      } else {
         TuskCombatHandler.beginRemoteRush(owner, target, this);
      }
   }

   private void tickAct3SurfaceDamage() {
      if (this.tickCount % 2 == 0) {
         ServerPlayer owner = this.resolveOwner();
         if (owner != null) {
            Vec3 normal = this.getSurfaceNormal();
            Vec3 surfacePosition = this.position().subtract(normal.scale(0.026));
            AABB searchBox = new AABB(surfacePosition, surfacePosition).inflate(1.62);

            for (LivingEntity target : this.level().getEntitiesOfClass(LivingEntity.class, searchBox, candidate -> isValidTarget(owner, candidate))) {
               if (isTouchingAct3DamageDisc(target, surfacePosition, normal)) {
                  this.hurtWithoutKnockbackOrInvulnerability(owner, target, 0.4F);
               }
            }
         }
      }
   }

   private static boolean isTouchingAct3DamageDisc(LivingEntity target, Vec3 surfacePosition, Vec3 surfaceNormal) {
      AABB box = target.getBoundingBox();
      Vec3 center = box.getCenter();
      double halfX = box.getXsize() * 0.5;
      double halfY = box.getYsize() * 0.5;
      double halfZ = box.getZsize() * 0.5;
      double normalExtent = Math.abs(surfaceNormal.x) * halfX + Math.abs(surfaceNormal.y) * halfY + Math.abs(surfaceNormal.z) * halfZ;
      double centerPlaneDistance = center.subtract(surfacePosition).dot(surfaceNormal);
      double closestBodyDistance = centerPlaneDistance - normalExtent;
      if (!(closestBodyDistance < -0.08) && !(closestBodyDistance > 0.18)) {
         Vec3 closestBodyPoint = center.subtract(surfaceNormal.scale(normalExtent));
         Vec3 fromHole = closestBodyPoint.subtract(surfacePosition);
         Vec3 planarOffset = fromHole.subtract(surfaceNormal.scale(fromHole.dot(surfaceNormal)));
         double targetAllowance = Math.min(0.18, (double)target.getBbWidth() * 0.25);
         double allowedRadius = 0.62 + targetAllowance;
         return planarOffset.lengthSqr() <= allowedRadius * allowedRadius;
      } else {
         return false;
      }
   }

   private void followTargetAttachment(ServerPlayer owner, LivingEntity target) {
      if (!isValidTarget(owner, target)) {
         this.beginTargetCollapse();
      } else {
         Vec3 previousLocalOffset = this.getAttachmentLocalOffset();
         Vec3 localNormal = this.getAttachmentLocalNormal();
         Vec3 localOffset = this.seeksHeart() ? this.advanceAttachmentTowardHeart(target, previousLocalOffset, localNormal) : previousLocalOffset;
         Vec3 worldOffset = targetLocalToWorld(localOffset, target.yBodyRot);
         Vec3 worldNormal = safeNormal(targetLocalToWorld(localNormal, target.yBodyRot), this.getSurfaceNormal());
         Vec3 nextPosition = target.position().add(worldOffset);
         Vec3 movement = nextPosition.subtract(this.position());
         Vec3 surfaceMovement = targetLocalToWorld(localOffset.subtract(previousLocalOffset), target.yBodyRot);
         this.setSurfaceNormal(worldNormal);
         this.setTravelDirection(surfaceMovement);
         this.setDeltaMovement(movement);
         this.setPos(nextPosition);
         this.hasImpulse = true;
         this.attachedDamageTicks++;
         if (this.attachedDamageTicks >= 10) {
            this.attachedDamageTicks = 0;
            this.hurtWithoutKnockbackOrInvulnerability(owner, target);
         }
      }
   }

   private void beginTargetCollapse() {
      if (!this.isCollapsing()) {
         this.entityData.set(TARGET_COLLAPSE_TICKS, 16);
         this.entityData.set(ATTACHED_TO_TARGET, false);
         this.attachedDamageTicks = 0;
         this.stopMoving();
         this.hasImpulse = true;
      }
   }

   private void tickTargetCollapse() {
      int remaining = (Integer)this.entityData.get(TARGET_COLLAPSE_TICKS) - 1;
      if (remaining <= 0) {
         this.discard();
      } else {
         this.entityData.set(TARGET_COLLAPSE_TICKS, remaining);
         this.stopMoving();
      }
   }

   private void followTargetAttachmentClient(LivingEntity target) {
      Vec3 localOffset = this.getAttachmentLocalOffset();
      Vec3 localNormal = this.getAttachmentLocalNormal();
      Vec3 worldOffset = targetLocalToWorld(localOffset, target.yBodyRot);
      Vec3 worldNormal = safeNormal(targetLocalToWorld(localNormal, target.yBodyRot), this.getSurfaceNormal());
      Vec3 nextPosition = target.position().add(worldOffset);
      this.setSurfaceNormal(worldNormal);
      this.setDeltaMovement(nextPosition.subtract(this.position()));
      this.setPos(nextPosition);
   }

   private Vec3 advanceAttachmentTowardHeart(LivingEntity target, Vec3 localOffset, Vec3 localNormal) {
      Vec3 horizontalNormal = new Vec3(localNormal.x, 0.0, localNormal.z);
      if (horizontalNormal.lengthSqr() <= 1.0E-8) {
         horizontalNormal = new Vec3(localOffset.x, 0.0, localOffset.z);
      }

      horizontalNormal = safeNormal(horizontalNormal, new Vec3(0.0, 0.0, 1.0));
      double bodyRadius = Math.max(0.2, (double)target.getBbWidth() * 0.5 + 0.026);
      double heartHeight = Math.max(0.04, Math.min((double)target.getBbHeight() - 0.04, (double)target.getBbHeight() * 0.68));
      Vec3 heartSurface = new Vec3(horizontalNormal.x * bodyRadius, heartHeight, horizontalNormal.z * bodyRadius);
      Vec3 towardHeart = heartSurface.subtract(localOffset);
      if (towardHeart.lengthSqr() <= 0.007225000000000001) {
         this.setAttachmentLocalOffset(heartSurface);
         return heartSurface;
      } else {
         Vec3 nextOffset = localOffset.add(towardHeart.normalize().scale(0.085));
         this.setAttachmentLocalOffset(nextOffset);
         return nextOffset;
      }
   }

   private void captureTargetAttachment(LivingEntity target, Vec3 worldNormal) {
      Vec3 localOffset = worldToTargetLocal(this.position().subtract(target.position()), target.yBodyRot);
      Vec3 localNormal = worldToTargetLocal(safeNormal(worldNormal, new Vec3(0.0, 0.0, 1.0)), target.yBodyRot);
      this.setAttachmentLocalOffset(localOffset);
      this.entityData.set(ATTACH_NORMAL_X, (float)localNormal.x);
      this.entityData.set(ATTACH_NORMAL_Y, (float)localNormal.y);
      this.entityData.set(ATTACH_NORMAL_Z, (float)localNormal.z);
   }

   private void setAttachmentLocalOffset(Vec3 localOffset) {
      this.entityData.set(ATTACH_LOCAL_X, (float)localOffset.x);
      this.entityData.set(ATTACH_LOCAL_Y, (float)localOffset.y);
      this.entityData.set(ATTACH_LOCAL_Z, (float)localOffset.z);
   }

   private void hurtWithoutKnockbackOrInvulnerability(ServerPlayer owner, LivingEntity target) {
      this.hurtWithoutKnockbackOrInvulnerability(owner, target, 2.0F);
   }

   private void hurtWithoutKnockbackOrInvulnerability(ServerPlayer owner, LivingEntity target, float damage) {
      Vec3 previousMovement = target.getDeltaMovement();
      target.invulnerableTime = 0;
      target.hurt(owner.damageSources().indirectMagic(this, owner), damage);
      target.invulnerableTime = 0;
      target.setDeltaMovement(previousMovement);
      target.hurtMarked = true;
   }

   private void moveHole(Vec3 nextPosition, Vec3 movement) {
      this.setTravelDirection(movement);
      this.setDeltaMovement(movement);
      this.setPos(nextPosition);
      this.hasImpulse = true;
   }

   private void stopMoving() {
      this.setTravelDirection(Vec3.ZERO);
      this.setDeltaMovement(Vec3.ZERO);
   }

   public boolean isPushedByFluid() {
      return false;
   }

   private void updateSurfaceColor(BlockPos blockPos) {
      BlockState state = this.level().getBlockState(blockPos);
      int color = state.getMapColor(this.level(), blockPos).col;
      if (color != 0) {
         this.entityData.set(SURFACE_COLOR, sanitizeSurfaceColor(color, this.getSurfaceColor()));
      }
   }

   private void tickAct3ClientSmoothing() {
      if (!this.isAct3TravelHole() && !this.isAct3HandExitHole()) {
         this.clientPreviousVisualPosition = null;
         this.clientVisualPosition = null;
         this.clientPreviousVisualNormal = null;
         this.clientVisualNormal = null;
      } else {
         Vec3 targetPosition = this.position();
         Vec3 targetNormal = this.getSurfaceNormal();
         if (this.clientVisualPosition != null && !(this.clientVisualPosition.distanceToSqr(targetPosition) > 4.0)) {
            this.clientPreviousVisualPosition = this.clientVisualPosition;
            this.clientVisualPosition = this.clientVisualPosition.lerp(targetPosition, 0.42);
         } else {
            this.clientPreviousVisualPosition = targetPosition;
            this.clientVisualPosition = targetPosition;
         }

         if (this.clientVisualNormal == null) {
            this.clientPreviousVisualNormal = targetNormal;
            this.clientVisualNormal = targetNormal;
         } else {
            this.clientPreviousVisualNormal = this.clientVisualNormal;
            this.clientVisualNormal = safeNormal(this.clientVisualNormal.lerp(targetNormal, 0.26), targetNormal);
         }
      }
   }

   private void tickAct3HandReleaseAnimation() {
      if (this.isAct3HandExitHole() && this.isAct3HandReleased()) {
         this.clientAct3HandReleaseTicks = Math.min(20, this.clientAct3HandReleaseTicks + 1);
      } else {
         this.clientAct3HandReleaseTicks = 0;
      }
   }

   private void tickClientTrail() {
      while (!this.clientTrailSamples.isEmpty() && this.tickCount - this.clientTrailSamples.peekFirst().tick() > 120) {
         this.clientTrailSamples.removeFirst();
      }

      if (!this.isOriginVortex() && !this.isAttachedToTarget() && !(this.getTravelDirection().lengthSqr() <= 1.0E-8)) {
         Vec3 current = this.position();
         if (this.lastClientTrailPosition == null || current.distanceToSqr(this.lastClientTrailPosition) >= 0.0025) {
            Vec3 normal = this.getSurfaceNormal();
            boolean mobSurface = this.isAttachedToTarget() && this.resolveTarget() != null;
            BlockPos supportPos = BlockPos.containing(current.subtract(normal.scale(0.1)));
            this.clientTrailSamples
               .addLast(
                  new TuskRotationHoleEntity.TrailSample(
                     current, normal, supportPos, mobSurface ? (Integer)this.entityData.get(TARGET_ID) : -1, mobSurface, this.tickCount
                  )
               );
            this.lastClientTrailPosition = current;
         }

         while (this.clientTrailSamples.size() > 96) {
            this.clientTrailSamples.removeFirst();
         }
      }
   }

   public boolean isOriginVortex() {
      return (Integer)this.entityData.get(ROLE) == 1;
   }

   public boolean isAct3HeadHole() {
      return (Integer)this.entityData.get(ROLE) == 2;
   }

   public boolean isAct3TravelHole() {
      return (Integer)this.entityData.get(ROLE) == 3;
   }

   public boolean isAct3HandEntryHole() {
      return (Integer)this.entityData.get(ROLE) == 4;
   }

   public boolean isAct3HandExitHole() {
      return (Integer)this.entityData.get(ROLE) == 5;
   }

   public boolean isAct3HandHole() {
      return this.isAct3HandEntryHole() || this.isAct3HandExitHole();
   }

   public boolean isAct3Hole() {
      return this.isAct3HeadHole() || this.isAct3TravelHole() || this.isAct3HandHole();
   }

   public void configureAct3Hand(boolean firingRight) {
      this.entityData.set(FIRING_RIGHT, firingRight);
      this.entityData.set(HAND_RELEASED, false);
   }

   public boolean isFiringRight() {
      return (Boolean)this.entityData.get(FIRING_RIGHT);
   }

   public void setAct3HandReleased(boolean released) {
      if (this.isAct3HandExitHole()) {
         this.entityData.set(HAND_RELEASED, released);
         this.hasImpulse = true;
      }
   }

   public boolean isAct3HandReleased() {
      return this.isAct3HandExitHole() && (Boolean)this.entityData.get(HAND_RELEASED);
   }

   public float getAct3HandReleaseProgress(float partialTick) {
      return !this.isAct3HandReleased()
         ? 0.0F
         : Mth.clamp(((float)this.clientAct3HandReleaseTicks + Mth.clamp(partialTick, 0.0F, 1.0F)) / 4.0F, 0.0F, 1.0F);
   }

   public boolean isOwnedBy(Entity entity) {
      return entity != null && ((Optional<UUID>)this.entityData.get(OWNER)).map(entity.getUUID()::equals).orElse(false);
   }

   public void setAct4VRushMarker(boolean act4VMarker) {
      this.entityData.set(ACT4_V_RUSH_MARKER, act4VMarker);
   }

   public boolean isAct4VRushMarker() {
      return (Boolean)this.entityData.get(ACT4_V_RUSH_MARKER);
   }

   public int getVisualLifetime() {
      return this.isAct4VRushMarker() && this.isOriginVortex() ? 93 : (this.isAct3Hole() ? 400 : 160);
   }

   public int getSurfaceColor() {
      return (Integer)this.entityData.get(SURFACE_COLOR);
   }

   public Vec3 getSurfaceNormal() {
      return safeNormal(
         new Vec3(
            (double)((Float)this.entityData.get(SURFACE_NORMAL_X)).floatValue(),
            (double)((Float)this.entityData.get(SURFACE_NORMAL_Y)).floatValue(),
            (double)((Float)this.entityData.get(SURFACE_NORMAL_Z)).floatValue()
         ),
         new Vec3(0.0, 1.0, 0.0)
      );
   }

   public Vec3 getSmoothedAct3RenderPosition(float partialTick) {
      return (this.isAct3TravelHole() || this.isAct3HandExitHole()) && this.clientPreviousVisualPosition != null && this.clientVisualPosition != null
         ? this.clientPreviousVisualPosition.lerp(this.clientVisualPosition, (double)Mth.clamp(partialTick, 0.0F, 1.0F))
         : this.getPosition(partialTick);
   }

   public Vec3 getSmoothedAct3SurfaceNormal(float partialTick) {
      return (this.isAct3TravelHole() || this.isAct3HandExitHole()) && this.clientPreviousVisualNormal != null && this.clientVisualNormal != null
         ? safeNormal(
            this.clientPreviousVisualNormal.lerp(this.clientVisualNormal, (double)Mth.clamp(partialTick, 0.0F, 1.0F)), this.getSurfaceNormal()
         )
         : this.getSurfaceNormal();
   }

   public Vec3 getSmoothedAct3SurfacePosition(float partialTick) {
      Vec3 normal = this.getSmoothedAct3SurfaceNormal(partialTick);
      return this.getSmoothedAct3RenderPosition(partialTick).subtract(normal.scale(0.026));
   }

   public Vec3 getTravelDirection() {
      return new Vec3(
         (double)((Float)this.entityData.get(TRAVEL_X)).floatValue(),
         (double)((Float)this.entityData.get(TRAVEL_Y)).floatValue(),
         (double)((Float)this.entityData.get(TRAVEL_Z)).floatValue()
      );
   }

   public boolean isAttachedToTarget() {
      return (Boolean)this.entityData.get(ATTACHED_TO_TARGET);
   }

   public boolean isCollapsing() {
      return (Integer)this.entityData.get(TARGET_COLLAPSE_TICKS) > 0;
   }

   public float getCollapseScale(float partialTick) {
      return !this.isCollapsing()
         ? 1.0F
         : Mth.clamp(((float)((Integer)this.entityData.get(TARGET_COLLAPSE_TICKS)).intValue() - partialTick) / 16.0F, 0.0F, 1.0F);
   }

   private boolean seeksHeart() {
      return (Boolean)this.entityData.get(SEEKS_HEART);
   }

   public LivingEntity getTargetLivingEntity() {
      return this.resolveTarget();
   }

   public LivingEntity getOwnerLivingEntity() {
      if (this.level() == null) {
         return null;
      } else {
         Optional<UUID> owner = (Optional<UUID>)this.entityData.get(OWNER);
         return owner.isEmpty() ? null : this.level().getPlayerByUUID(owner.get());
      }
   }

   public Vec3 getAttachmentLocalOffset() {
      return new Vec3(
         (double)((Float)this.entityData.get(ATTACH_LOCAL_X)).floatValue(),
         (double)((Float)this.entityData.get(ATTACH_LOCAL_Y)).floatValue(),
         (double)((Float)this.entityData.get(ATTACH_LOCAL_Z)).floatValue()
      );
   }

   public Vec3 getAttachmentLocalNormal() {
      return safeNormal(
         new Vec3(
            (double)((Float)this.entityData.get(ATTACH_NORMAL_X)).floatValue(),
            (double)((Float)this.entityData.get(ATTACH_NORMAL_Y)).floatValue(),
            (double)((Float)this.entityData.get(ATTACH_NORMAL_Z)).floatValue()
         ),
         new Vec3(0.0, 0.0, 1.0)
      );
   }

   public Collection<TuskRotationHoleEntity.TrailSample> getClientTrailSamples() {
      return Collections.unmodifiableCollection(this.clientTrailSamples);
   }

   private void setSurfaceNormal(Vec3 normal) {
      Vec3 safe = safeNormal(normal, new Vec3(0.0, 1.0, 0.0));
      this.entityData.set(SURFACE_NORMAL_X, (float)safe.x);
      this.entityData.set(SURFACE_NORMAL_Y, (float)safe.y);
      this.entityData.set(SURFACE_NORMAL_Z, (float)safe.z);
   }

   private void setTravelDirection(Vec3 direction) {
      Vec3 safe = direction.lengthSqr() <= 1.0E-8 ? Vec3.ZERO : direction.normalize();
      this.entityData.set(TRAVEL_X, (float)safe.x);
      this.entityData.set(TRAVEL_Y, (float)safe.y);
      this.entityData.set(TRAVEL_Z, (float)safe.z);
   }

   private static Vec3 safeNormal(Vec3 value, Vec3 fallback) {
      if (value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z) && value.lengthSqr() > 1.0E-8) {
         return value.normalize();
      } else {
         return fallback != null && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(0.0, 1.0, 0.0);
      }
   }

   private static Vec3 fallbackTangent(Vec3 normal) {
      Vec3 reference = Math.abs(normal.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
      Vec3 tangent = reference.subtract(normal.scale(reference.dot(normal)));
      return safeNormal(tangent, new Vec3(1.0, 0.0, 0.0));
   }

   private static Vec3 worldToTargetLocal(Vec3 worldVector, float bodyYawDegrees) {
      double yaw = Math.toRadians((double)bodyYawDegrees);
      double cosine = Math.cos(yaw);
      double sine = Math.sin(yaw);
      Vec3 right = new Vec3(cosine, 0.0, sine);
      Vec3 forward = new Vec3(-sine, 0.0, cosine);
      return new Vec3(worldVector.dot(right), worldVector.y, worldVector.dot(forward));
   }

   private static Vec3 targetLocalToWorld(Vec3 localVector, float bodyYawDegrees) {
      double yaw = Math.toRadians((double)bodyYawDegrees);
      double cosine = Math.cos(yaw);
      double sine = Math.sin(yaw);
      Vec3 right = new Vec3(cosine, 0.0, sine);
      Vec3 forward = new Vec3(-sine, 0.0, cosine);
      return right.scale(localVector.x).add(0.0, localVector.y, 0.0).add(forward.scale(localVector.z));
   }

   private static double distanceToBox(Vec3 point, AABB box) {
      double nearestX = Math.max(box.minX, Math.min(box.maxX, point.x));
      double nearestY = Math.max(box.minY, Math.min(box.maxY, point.y));
      double nearestZ = Math.max(box.minZ, Math.min(box.maxZ, point.z));
      return point.distanceTo(new Vec3(nearestX, nearestY, nearestZ));
   }

   private static double clampDot(Vec3 first, Vec3 second) {
      return Math.max(-1.0, Math.min(1.0, first.dot(second)));
   }

   private static Vec3 transportAcrossSurface(Vec3 direction, Vec3 fromNormal, Vec3 toNormal) {
      Vec3 from = safeNormal(fromNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 to = safeNormal(toNormal, from);
      Vec3 axis = from.cross(to);
      double axisLength = axis.length();
      if (axisLength <= 1.0E-8) {
         Vec3 projected = direction.subtract(to.scale(direction.dot(to)));
         return safeNormal(projected, fallbackTangent(to));
      } else {
         axis = axis.scale(1.0 / axisLength);
         double cosine = clampDot(from, to);
         double sine = Math.sqrt(Math.max(0.0, 1.0 - cosine * cosine));
         Vec3 rotated = direction.scale(cosine)
            .add(axis.cross(direction).scale(sine))
            .add(axis.scale(axis.dot(direction) * (1.0 - cosine)));
         Vec3 tangent = rotated.subtract(to.scale(rotated.dot(to)));
         return safeNormal(tangent, fallbackTangent(to));
      }
   }

   private static int sanitizeSurfaceColor(int color, int fallback) {
      int rgb = color & 16777215;
      return rgb == 0 ? fallback & 16777215 : rgb;
   }

   private static int sanitizeRole(int role) {
      return role >= 0 && role <= 5 ? role : 0;
   }

   protected void readAdditionalSaveData(CompoundTag tag) {
      if (tag.hasUUID("Owner")) {
         this.entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
      }

      this.entityData.set(TARGET_ID, tag.getInt("TargetId"));
      this.entityData.set(ROLE, tag.getInt("Role"));
      this.entityData.set(SURFACE_COLOR, sanitizeSurfaceColor(tag.getInt("SurfaceColor"), 7892834));
      this.setSurfaceNormal(new Vec3(tag.getDouble("SurfaceNormalX"), tag.getDouble("SurfaceNormalY"), tag.getDouble("SurfaceNormalZ")));
      this.setTravelDirection(new Vec3(tag.getDouble("TravelX"), tag.getDouble("TravelY"), tag.getDouble("TravelZ")));
      this.entityData.set(ATTACHED_TO_TARGET, tag.getBoolean("AttachedToTarget"));
      this.entityData.set(SEEKS_HEART, tag.getBoolean("SeeksHeart"));
      this.entityData.set(TARGET_COLLAPSE_TICKS, tag.getInt("TargetCollapseTicks"));
      this.entityData.set(ATTACH_LOCAL_X, tag.getFloat("AttachLocalX"));
      this.entityData.set(ATTACH_LOCAL_Y, tag.getFloat("AttachLocalY"));
      this.entityData.set(ATTACH_LOCAL_Z, tag.getFloat("AttachLocalZ"));
      this.entityData.set(ATTACH_NORMAL_X, tag.getFloat("AttachNormalX"));
      this.entityData.set(ATTACH_NORMAL_Y, tag.getFloat("AttachNormalY"));
      this.entityData.set(ATTACH_NORMAL_Z, tag.getFloat("AttachNormalZ"));
      this.entityData.set(FIRING_RIGHT, !tag.contains("FiringRight") || tag.getBoolean("FiringRight"));
      this.entityData.set(HAND_RELEASED, tag.getBoolean("HandReleased"));
      this.entityData.set(ACT4_V_RUSH_MARKER, tag.getBoolean("Act4VRushMarker"));
   }

   protected void addAdditionalSaveData(CompoundTag tag) {
      ((Optional<UUID>)this.entityData.get(OWNER)).ifPresent(uuid -> tag.putUUID("Owner", uuid));
      tag.putInt("TargetId", (Integer)this.entityData.get(TARGET_ID));
      tag.putInt("Role", (Integer)this.entityData.get(ROLE));
      tag.putInt("SurfaceColor", (Integer)this.entityData.get(SURFACE_COLOR));
      Vec3 normal = this.getSurfaceNormal();
      Vec3 travel = this.getTravelDirection();
      tag.putDouble("SurfaceNormalX", normal.x);
      tag.putDouble("SurfaceNormalY", normal.y);
      tag.putDouble("SurfaceNormalZ", normal.z);
      tag.putDouble("TravelX", travel.x);
      tag.putDouble("TravelY", travel.y);
      tag.putDouble("TravelZ", travel.z);
      tag.putBoolean("AttachedToTarget", (Boolean)this.entityData.get(ATTACHED_TO_TARGET));
      tag.putBoolean("SeeksHeart", (Boolean)this.entityData.get(SEEKS_HEART));
      tag.putInt("TargetCollapseTicks", (Integer)this.entityData.get(TARGET_COLLAPSE_TICKS));
      tag.putFloat("AttachLocalX", (Float)this.entityData.get(ATTACH_LOCAL_X));
      tag.putFloat("AttachLocalY", (Float)this.entityData.get(ATTACH_LOCAL_Y));
      tag.putFloat("AttachLocalZ", (Float)this.entityData.get(ATTACH_LOCAL_Z));
      tag.putFloat("AttachNormalX", (Float)this.entityData.get(ATTACH_NORMAL_X));
      tag.putFloat("AttachNormalY", (Float)this.entityData.get(ATTACH_NORMAL_Y));
      tag.putFloat("AttachNormalZ", (Float)this.entityData.get(ATTACH_NORMAL_Z));
      tag.putBoolean("FiringRight", (Boolean)this.entityData.get(FIRING_RIGHT));
      tag.putBoolean("HandReleased", (Boolean)this.entityData.get(HAND_RELEASED));
      tag.putBoolean("Act4VRushMarker", (Boolean)this.entityData.get(ACT4_V_RUSH_MARKER));
   }

   public Packet<ClientGamePacketListener> getAddEntityPacket() {
      return NetworkHooks.getEntitySpawningPacket(this);
   }

   private static record SurfaceContact(Vec3 position, Vec3 normal, BlockPos blockPos) {
   }

   private static record SurfaceMovementFrame(Vec3 forward, Vec3 left) {
   }

   public static record TrailSample(Vec3 position, Vec3 normal, BlockPos supportPos, int targetEntityId, boolean mobSurface, int tick) {
   }
}
