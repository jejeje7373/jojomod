package net.arna.jcraft.common.component.impl.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.NonNull;
import net.arna.jcraft.api.component.entity.CommonGravityComponent;
import net.arna.jcraft.common.gravity.RotationAnimation;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.arna.jcraft.common.gravity.util.EntityTags;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.arna.jcraft.common.gravity.util.GravityChannel;
import net.arna.jcraft.common.gravity.util.NetworkUtil;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class CommonGravityComponentImpl implements CommonGravityComponent {
   private Direction gravityDirection = Direction.DOWN;
   private Direction defaultGravityDirection = Direction.DOWN;
   private Direction prevGravityDirection = Direction.DOWN;
   private boolean isInverted = false;
   private final RotationAnimation animation = new RotationAnimation();
   private boolean needsInitialSync = false;
   private List<Gravity> gravityList = new ArrayList<>();
   private final Entity entity;

   public CommonGravityComponentImpl(Entity entity) {
      this.entity = entity;
   }

   @Override
   public void onGravityChanged(Direction oldGravity, Direction newGravity, RotationParameters rotationParameters, boolean initialGravity) {
      this.entity.fallDistance = 0.0F;
      this.entity.setPos(this.entity.position());
      if (!initialGravity) {
         if (!(this.entity instanceof ServerPlayer)) {
            Vec3 relativeRotationCentre = this.getCentreOfRotation(oldGravity, newGravity, rotationParameters);
            Vec3 translation = RotationUtil.vecPlayerToWorld(relativeRotationCentre, oldGravity)
               .subtract(RotationUtil.vecPlayerToWorld(relativeRotationCentre, newGravity));
            Direction relativeDirection = RotationUtil.dirWorldToPlayer(newGravity, oldGravity);
            Vec3 smidge = new Vec3(
               relativeDirection == Direction.EAST ? -1.0E-6 : 0.0,
               relativeDirection == Direction.UP ? -1.0E-6 : 0.0,
               relativeDirection == Direction.SOUTH ? -1.0E-6 : 0.0
            );
            smidge = RotationUtil.vecPlayerToWorld(smidge, oldGravity);
            this.entity.setPos(this.entity.position().add(translation).add(smidge));
            if (this.shouldChangeVelocity() && !rotationParameters.alternateCenter()) {
               this.adjustEntityPosition(oldGravity);
            }
         }

         if (this.shouldChangeVelocity()) {
            Vec3 realWorldVelocity = this.getRealWorldVelocity(this.entity, this.prevGravityDirection);
            if (rotationParameters.rotateVelocity()) {
               Vector3f worldSpaceVec = realWorldVelocity.toVector3f();
               worldSpaceVec.rotate(RotationUtil.getRotationBetween(this.prevGravityDirection, this.gravityDirection));
               this.entity.setDeltaMovement(RotationUtil.vecWorldToPlayer(new Vec3(worldSpaceVec), this.gravityDirection));
            } else {
               this.entity.setDeltaMovement(RotationUtil.vecWorldToPlayer(realWorldVelocity, this.gravityDirection));
            }
         }
      }
   }

   private Vec3 getRealWorldVelocity(Entity entity, Direction prevGravityDirection) {
      return entity.isControlledByLocalInstance()
         ? new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo)
         : RotationUtil.vecPlayerToWorld(entity.getDeltaMovement(), prevGravityDirection);
   }

   private boolean shouldChangeVelocity() {
      if (this.entity instanceof FishingHook) {
         return true;
      } else {
         return this.entity instanceof FireworkRocketEntity ? true : !(this.entity instanceof Projectile);
      }
   }

   @NonNull
   private Vec3 getCentreOfRotation(Direction oldGravity, Direction newGravity, RotationParameters rotationParameters) {
      Vec3 relativeRotationCentre = Vec3.ZERO;
      if (this.entity instanceof EndCrystal) {
         relativeRotationCentre = new Vec3(0.0, -0.5, 0.0);
      } else if (rotationParameters.alternateCenter()) {
         EntityDimensions dimensions = this.entity.getDimensions(this.entity.getPose());
         if (newGravity.getOpposite() == oldGravity) {
            relativeRotationCentre = new Vec3(0.0, (double)(dimensions.height / 2.0F), 0.0);
         } else {
            relativeRotationCentre = new Vec3(0.0, (double)(dimensions.width / 2.0F), 0.0);
         }
      }

      return relativeRotationCentre;
   }

   private void adjustEntityPosition(Direction oldGravity) {
      if (!(this.entity instanceof AreaEffectCloud) && !(this.entity instanceof AbstractArrow) && !(this.entity instanceof EndCrystal)) {
         AABB entityBoundingBox = this.entity.getBoundingBox();
         Direction movingDirection = oldGravity.getOpposite();
         Iterable<VoxelShape> collisions = this.entity.level().getCollisions(this.entity, entityBoundingBox);
         AABB totalCollisionBox = null;

         for (VoxelShape collision : collisions) {
            if (!collision.isEmpty()) {
               AABB boundingBox = collision.bounds();
               if (totalCollisionBox == null) {
                  totalCollisionBox = boundingBox;
               } else {
                  totalCollisionBox = totalCollisionBox.minmax(boundingBox);
               }
            }
         }

         if (totalCollisionBox != null) {
            this.entity.setPos(this.entity.position().add(getPositionAdjustmentOffset(entityBoundingBox, totalCollisionBox, movingDirection)));
         }
      }
   }

   private static Vec3 getPositionAdjustmentOffset(AABB entityBoundingBox, AABB nearbyCollisionUnion, Direction movingDirection) {
      Axis axis = movingDirection.getAxis();
      double offset = 0.0;
      if (movingDirection.getAxisDirection() == AxisDirection.POSITIVE) {
         double pushing = nearbyCollisionUnion.max(axis);
         double pushed = entityBoundingBox.min(axis);
         if (pushing > pushed) {
            offset = pushing - pushed;
         }
      } else {
         double pushing = nearbyCollisionUnion.min(axis);
         double pushed = entityBoundingBox.max(axis);
         if (pushing < pushed) {
            offset = pushed - pushing;
         }
      }

      return new Vec3(movingDirection.step()).scale(offset);
   }

   @Override
   public Direction getGravityDirection() {
      return this.canChangeGravity() ? this.gravityDirection : Direction.DOWN;
   }

   private boolean canChangeGravity() {
      return EntityTags.canChangeGravity(this.entity);
   }

   @Override
   public Direction getPrevGravityDirection() {
      return this.canChangeGravity() ? this.prevGravityDirection : Direction.DOWN;
   }

   @Override
   public Direction getDefaultGravityDirection() {
      return this.canChangeGravity() ? this.defaultGravityDirection : Direction.DOWN;
   }

   @Override
   public void updateGravity(RotationParameters rotationParameters, boolean initialGravity) {
      if (this.canChangeGravity()) {
         Direction newGravity = this.getActualGravityDirection();
         Direction oldGravity = this.gravityDirection;
         if (oldGravity != newGravity) {
            long timeMs = this.entity.level().getGameTime() * 50L;
            if (this.entity.level().isClientSide) {
               this.animation
                  .applyRotationAnimation(
                     newGravity,
                     oldGravity,
                     initialGravity ? 0L : (long)rotationParameters.rotationTime(),
                     this.entity,
                     timeMs,
                     rotationParameters.rotateView()
                  );
            }

            this.prevGravityDirection = oldGravity;
            this.gravityDirection = newGravity;
            this.onGravityChanged(oldGravity, newGravity, rotationParameters, initialGravity);
         }
      }
   }

   @Override
   public Direction getActualGravityDirection() {
      Direction newGravity = this.getDefaultGravityDirection();
      Gravity highestPriority = this.getHighestPriority();
      if (highestPriority != null) {
         newGravity = highestPriority.direction();
      }

      if (this.isInverted) {
         newGravity = newGravity.getOpposite();
      }

      return newGravity;
   }

   @Nullable
   private Gravity getHighestPriority() {
      return !this.gravityList.isEmpty() ? Collections.max(this.gravityList, Comparator.comparingInt(Gravity::priority)) : null;
   }

   @Override
   public void setDefaultGravityDirection(Direction gravityDirection, RotationParameters rotationParameters, boolean initialGravity) {
      if (this.canChangeGravity()) {
         this.defaultGravityDirection = gravityDirection;
         this.updateGravity(rotationParameters, initialGravity);
      }
   }

   @Override
   public void addGravity(Gravity gravity, boolean initialGravity) {
      if (this.canChangeGravity()) {
         this.gravityList.removeIf(g -> Objects.equals(g.source(), gravity.source()));
         if (gravity.direction() != null) {
            this.gravityList.add(new Gravity(gravity));
         }

         this.updateGravity(gravity.rotationParameters(), initialGravity);
      }
   }

   @Override
   public List<Gravity> getGravity() {
      return this.gravityList;
   }

   @Override
   public void setGravity(List<Gravity> _gravityList, boolean initialGravity) {
      Gravity highestBefore = this.getHighestPriority();
      this.gravityList = new ArrayList<>(_gravityList);
      Gravity highestAfter = this.getHighestPriority();
      if (highestBefore != highestAfter) {
         if (highestBefore == null) {
            this.updateGravity(highestAfter.rotationParameters(), initialGravity);
         } else if (highestAfter == null) {
            this.updateGravity(highestBefore.rotationParameters(), initialGravity);
         } else if (highestBefore.priority() > highestAfter.priority()) {
            this.updateGravity(highestBefore.rotationParameters(), initialGravity);
         } else {
            this.updateGravity(highestAfter.rotationParameters(), initialGravity);
         }
      }
   }

   @Override
   public void invertGravity(boolean _isInverted, RotationParameters rotationParameters, boolean initialGravity) {
      this.isInverted = _isInverted;
      this.updateGravity(rotationParameters, initialGravity);
   }

   @Override
   public boolean getInvertGravity() {
      return this.isInverted;
   }

   @Override
   public void clearGravity(RotationParameters rotationParameters, boolean initialGravity) {
      this.gravityList.clear();
      this.updateGravity(rotationParameters, initialGravity);
   }

   @Override
   public RotationAnimation getGravityAnimation() {
      return this.animation;
   }

   public void readFromNbt(CompoundTag nbt) {
      Direction oldDefaultGravity = this.defaultGravityDirection;
      List<Gravity> oldList = this.gravityList;
      boolean oldIsInverted = this.isInverted;
      if (nbt.contains("ListSize", 3)) {
         int listSize = nbt.getInt("ListSize");
         List<Gravity> newGravityList = new ArrayList<>();
         if (listSize != 0) {
            for (int index = 0; index < listSize; index++) {
               Gravity newGravity = new Gravity(
                  Direction.from3DDataValue(nbt.getInt("GravityDirection " + index)),
                  nbt.getInt("GravityPriority " + index),
                  nbt.getInt("GravityDuration " + index),
                  nbt.getString("GravitySource " + index)
               );
               newGravityList.add(newGravity);
            }
         }

         this.gravityList = newGravityList;
      }

      this.prevGravityDirection = Direction.from3DDataValue(nbt.getInt("PrevGravityDirection"));
      this.defaultGravityDirection = Direction.from3DDataValue(nbt.getInt("DefaultGravityDirection"));
      this.isInverted = nbt.getBoolean("IsGravityInverted");
      RotationParameters rp = new RotationParameters(false, false, false, 0);
      this.updateGravity(rp, true);
      if (oldDefaultGravity != this.defaultGravityDirection) {
         this.needsInitialSync = true;
      }

      if (oldList.isEmpty() != this.gravityList.isEmpty()) {
         this.needsInitialSync = true;
      }

      if (oldIsInverted != this.isInverted) {
         this.needsInitialSync = true;
      }
   }

   public void writeToNbt(@NonNull CompoundTag nbt) {
      if (nbt == null) {
         throw new NullPointerException("nbt is marked non-null but is null");
      } else {
         int index = 0;

         for (Gravity temp : this.getGravity()) {
            if (temp.direction() != null && temp.source() != null) {
               nbt.putInt("GravityDirection " + index, temp.direction().get3DDataValue());
               nbt.putInt("GravityPriority " + index, temp.priority());
               nbt.putInt("GravityDuration " + index, temp.duration());
               nbt.putString("GravitySource " + index, temp.source());
               index++;
            }
         }

         nbt.putInt("ListSize", index);
         nbt.putInt("PrevGravityDirection", this.getPrevGravityDirection().get3DDataValue());
         nbt.putInt("DefaultGravityDirection", this.getDefaultGravityDirection().get3DDataValue());
         nbt.putBoolean("IsGravityInverted", this.getInvertGravity());
      }
   }

   public void tick() {
      Entity vehicle = this.entity.getVehicle();
      if (vehicle != null) {
         this.addGravity(new Gravity(GravityChangerAPI.getGravityDirection(vehicle), 99999999, 2, "vehicle"), true);
      }

      List<Gravity> gravityList = this.getGravity();
      Gravity highestBefore = this.getHighestPriority();
      if (gravityList.removeIf(g -> g.duration() == 0)) {
         if (highestBefore != null) {
            this.updateGravity(highestBefore.rotationParameters(), false);
         } else {
            this.updateGravity(new RotationParameters(false, false, false, 0), true);
         }
      }

      for (Gravity temp : gravityList) {
         if (temp.duration() > 0) {
            temp.decrementDuration();
         }
      }

      if (!this.entity.level().isClientSide && this.needsInitialSync) {
         this.needsInitialSync = false;
         RotationParameters rotationParameters = new RotationParameters(false, false, false, 0);
         GravityChannel.sendFullStatePacket(this.entity, NetworkUtil.PacketMode.EVERYONE, rotationParameters, true);
      }
   }
}
