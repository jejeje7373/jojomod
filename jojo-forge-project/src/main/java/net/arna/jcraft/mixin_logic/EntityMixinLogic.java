package net.arna.jcraft.mixin_logic;

import com.google.common.collect.ImmutableList.Builder;
import java.util.List;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public class EntityMixinLogic {
   public static void jcraft$updatePassengerPosition(Entity thisEntity, Entity passenger, MoveFunction positionUpdater, CallbackInfo info) {
      if (passenger instanceof StandEntity<?, ?> stand) {
         if (stand.isFree() && !stand.isRemote()) {
            Vector3f freePos = stand.getFreePos();
            positionUpdater.accept(passenger, (double)freePos.x(), (double)freePos.y(), (double)freePos.z());
            info.cancel();
            return;
         }

         double dist = (double)stand.getDistanceOffset();
         float y = thisEntity.getYRot() + stand.getRotationOffset();
         y *= 0.017453292F;
         Direction gravity = GravityChangerAPI.getGravityDirection(thisEntity);
         Axis axis = gravity.getAxis();
         float pitch = stand.shouldOffsetHeight() ? thisEntity.getXRot() * 0.017453292F : 0.0F;
         if (axis != Axis.Y) {
            y *= -1.0F;
            pitch = (float)((double)pitch + 3.141592653589793);
            if (axis == Axis.Z) {
               y = (float)((double)y + 3.141592653589793);
            }
         }

         double horizontalDist = dist * (double)Mth.cos(pitch);
         double heightOffset = -dist * (double)Mth.sin(pitch);
         Vec3 adjustedOffset = RotationUtil.vecWorldToPlayer(
            (double)Mth.cos(y) * horizontalDist,
            passenger.getMyRidingOffset() + heightOffset + (double)stand.getYDistanceOffset(),
            (double)Mth.sin(y) * horizontalDist,
            gravity
         );
         positionUpdater.accept(
            passenger,
            thisEntity.getX() + adjustedOffset.x,
            thisEntity.getY() + adjustedOffset.y,
            thisEntity.getZ() + adjustedOffset.z
         );
         info.cancel();
      }
   }

   public static void doNotPlayDesummonSoundWhenMovingWorld(Entity entity) {
      if (entity instanceof LivingEntity living) {
         StandEntity<?, ?> stand = JUtils.getStand(living);
         if (stand != null) {
            stand.setPlayDesummonSound(false);
         }
      }
   }

   public static void inject_calculateBoundingBox(Entity entity, CallbackInfoReturnable<AABB> cir) {
      if (!(entity instanceof Projectile)) {
         Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
         if (gravityDirection != Direction.DOWN) {
            AABB box = ((AABB)cir.getReturnValue()).move(entity.position().reverse());
            if (gravityDirection.getAxisDirection() == AxisDirection.POSITIVE) {
               box = box.move(0.0, -1.0E-6, 0.0);
            }

            cir.setReturnValue(RotationUtil.boxPlayerToWorld(box, gravityDirection).move(entity.position()));
         }
      }
   }

   public static void inject_calculateBoundsForPose(Entity entity, CallbackInfoReturnable<AABB> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         AABB box = ((AABB)cir.getReturnValue()).move(entity.position().reverse());
         if (gravityDirection.getAxisDirection() == AxisDirection.POSITIVE) {
            box = box.move(0.0, -1.0E-6, 0.0);
         }

         cir.setReturnValue(RotationUtil.boxPlayerToWorld(box, gravityDirection).move(entity.position()));
      }
   }

   public static void inject_getRotationVector(Entity entity, CallbackInfoReturnable<Vec3> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         cir.setReturnValue(RotationUtil.vecPlayerToWorld((Vec3)cir.getReturnValue(), gravityDirection));
      }
   }

   public static void inject_getVelocityAffectingPos(Entity entity, CallbackInfoReturnable<BlockPos> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         cir.setReturnValue(BlockPos.containing(entity.position().add(Vec3.atLowerCornerOf(gravityDirection.getNormal()).scale(0.5000001))));
      }
   }

   public static void inject_getEyePos(Entity entity, CallbackInfoReturnable<Vec3> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         cir.setReturnValue(RotationUtil.vecPlayerToWorld(0.0, (double)entity.getEyeHeight(), 0.0, gravityDirection).add(entity.position()));
      }
   }

   public static void inject_getCameraPosVec(Entity entity, float tickDelta, CallbackInfoReturnable<Vec3> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         Vec3 vec3d = RotationUtil.vecPlayerToWorld(0.0, (double)entity.getEyeHeight(), 0.0, gravityDirection);
         double d = Mth.lerp((double)tickDelta, entity.xo, entity.getX()) + vec3d.x;
         double e = Mth.lerp((double)tickDelta, entity.yo, entity.getY()) + vec3d.y;
         double f = Mth.lerp((double)tickDelta, entity.zo, entity.getZ()) + vec3d.z;
         cir.setReturnValue(new Vec3(d, e, f));
      }
   }

   public static void inject_getBrightnessAtFEyes(Entity entity, CallbackInfoReturnable<Float> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         cir.setReturnValue(
            entity.level().hasChunkAt(entity.getBlockX(), entity.getBlockZ()) ? entity.level().getLightLevelDependentMagicValue(BlockPos.containing(entity.getEyePosition())) : 0.0F
         );
      }
   }

   public static void inject_pushAwayFrom(Entity thisEntity, Entity entity, CallbackInfo ci) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(thisEntity);
      Direction otherGravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN || otherGravityDirection != Direction.DOWN) {
         ci.cancel();
         if (!thisEntity.isPassengerOfSameVehicle(entity) && !entity.noPhysics && !thisEntity.noPhysics) {
            Vec3 entityOffset = entity.getBoundingBox().getCenter().subtract(thisEntity.getBoundingBox().getCenter());
            Vec3 playerEntityOffset = RotationUtil.vecWorldToPlayer(entityOffset, gravityDirection);
            double dx = playerEntityOffset.x;
            double dz = playerEntityOffset.z;
            double f = Mth.absMax(dx, dz);
            if (f >= 0.009999999776482582) {
               f = Math.sqrt(f);
               dx /= f;
               dz /= f;
               double g = 1.0 / f;
               if (g > 1.0) {
                  g = 1.0;
               }

               dx *= g;
               dz *= g;
               dx *= 0.05000000074505806;
               dz *= 0.05000000074505806;
               if (!thisEntity.isVehicle()) {
                  thisEntity.push(-dx, 0.0, -dz);
               }
            }

            playerEntityOffset = RotationUtil.vecWorldToPlayer(entityOffset, otherGravityDirection);
            dx = playerEntityOffset.x;
            dz = playerEntityOffset.z;
            f = Mth.absMax(dx, dz);
            if (f >= 0.009999999776482582) {
               f = Math.sqrt(f);
               dx /= f;
               dz /= f;
               double gx = 1.0 / f;
               if (gx > 1.0) {
                  gx = 1.0;
               }

               dx *= gx;
               dz *= gx;
               dx *= 0.05000000074505806;
               dz *= 0.05000000074505806;
               if (!entity.isVehicle()) {
                  entity.push(dx, 0.0, dz);
               }
            }
         }
      }
   }

   public static void redirect_adjustMovementForCollisions_adjustMovementForCollisions_0(
      @Nullable Entity entity, Vec3 movement, AABB entityBoundingBox, Level world, Builder<VoxelShape> shapeListBuilder, CallbackInfoReturnable<Vec3> cir
   ) {
      redirect_adjustMovementForCollisions_adjustMovementForCollisions_0(entity, movement, entityBoundingBox, world, shapeListBuilder.build(), cir);
   }

   public static void redirect_adjustMovementForCollisions_adjustMovementForCollisions_0(
      @Nullable Entity entity, Vec3 movement, AABB entityBoundingBox, Level world, List<VoxelShape> collisions, CallbackInfoReturnable<Vec3> cir
   ) {
      Direction gravityDirection;
      if (entity != null && (gravityDirection = GravityChangerAPI.getGravityDirection(entity)) != Direction.DOWN) {
         Vec3 playerMovement = RotationUtil.vecWorldToPlayer(movement, gravityDirection);
         double playerMovementX = playerMovement.x;
         double playerMovementY = playerMovement.y;
         double playerMovementZ = playerMovement.z;
         Direction directionX = RotationUtil.dirPlayerToWorld(Direction.EAST, gravityDirection);
         Direction directionY = RotationUtil.dirPlayerToWorld(Direction.UP, gravityDirection);
         Direction directionZ = RotationUtil.dirPlayerToWorld(Direction.SOUTH, gravityDirection);
         if (playerMovementY != 0.0) {
            playerMovementY = Shapes.collide(
                  directionY.getAxis(), entityBoundingBox, collisions, playerMovementY * (double)directionY.getAxisDirection().getStep()
               )
               * (double)directionY.getAxisDirection().getStep();
            if (playerMovementY != 0.0) {
               entityBoundingBox = entityBoundingBox.move(RotationUtil.vecPlayerToWorld(0.0, playerMovementY, 0.0, gravityDirection));
            }
         }

         boolean isZLargerThanX = Math.abs(playerMovementX) < Math.abs(playerMovementZ);
         if (isZLargerThanX && playerMovementZ != 0.0) {
            playerMovementZ = Shapes.collide(
                  directionZ.getAxis(), entityBoundingBox, collisions, playerMovementZ * (double)directionZ.getAxisDirection().getStep()
               )
               * (double)directionZ.getAxisDirection().getStep();
            if (playerMovementZ != 0.0) {
               entityBoundingBox = entityBoundingBox.move(RotationUtil.vecPlayerToWorld(0.0, 0.0, playerMovementZ, gravityDirection));
            }
         }

         if (playerMovementX != 0.0) {
            playerMovementX = Shapes.collide(
                  directionX.getAxis(), entityBoundingBox, collisions, playerMovementX * (double)directionX.getAxisDirection().getStep()
               )
               * (double)directionX.getAxisDirection().getStep();
            if (!isZLargerThanX && playerMovementX != 0.0) {
               entityBoundingBox = entityBoundingBox.move(RotationUtil.vecPlayerToWorld(playerMovementX, 0.0, 0.0, gravityDirection));
            }
         }

         if (!isZLargerThanX && playerMovementZ != 0.0) {
            playerMovementZ = Shapes.collide(
                  directionZ.getAxis(), entityBoundingBox, collisions, playerMovementZ * (double)directionZ.getAxisDirection().getStep()
               )
               * (double)directionZ.getAxisDirection().getStep();
         }

         cir.setReturnValue(RotationUtil.vecPlayerToWorld(playerMovementX, playerMovementY, playerMovementZ, gravityDirection));
      }
   }

   public static void inject_spawnSprintingParticles(Entity entity, RandomSource random, EntityDimensions dimensions, CallbackInfo ci) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection != Direction.DOWN) {
         ci.cancel();
         Vec3 floorPos = entity.position().subtract(RotationUtil.vecPlayerToWorld(0.0, 0.20000000298023224, 0.0, gravityDirection));
         BlockPos blockPos = BlockPos.containing(floorPos);
         BlockState blockState = entity.level().getBlockState(blockPos);
         if (blockState.getRenderShape() != RenderShape.INVISIBLE) {
            Vec3 particlePos = entity.position()
               .add(
                  RotationUtil.vecPlayerToWorld(
                     (random.nextDouble() - 0.5) * (double)dimensions.width, 0.1, (random.nextDouble() - 0.5) * (double)dimensions.width, gravityDirection
                  )
               );
            Vec3 playerVelocity = entity.getDeltaMovement();
            Vec3 particleVelocity = RotationUtil.vecPlayerToWorld(playerVelocity.x * -4.0, 1.5, playerVelocity.z * -4.0, gravityDirection);
            entity.level()
               .addParticle(
                  new BlockParticleOption(ParticleTypes.BLOCK, blockState),
                  particlePos.x,
                  particlePos.y,
                  particlePos.z,
                  particleVelocity.x,
                  particleVelocity.y,
                  particleVelocity.z
               );
         }
      }
   }
}
