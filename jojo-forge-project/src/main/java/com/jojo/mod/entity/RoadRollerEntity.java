package com.jojo.mod.entity;

import com.jojo.mod.stand.theworld.TheWorldRoadRollerMotion;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class RoadRollerEntity extends Entity implements GeoEntity, IEntityAdditionalSpawnData {
   private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(RoadRollerEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private static final EntityDataAccessor<Integer> SEQUENCE_AGE = SynchedEntityData.defineId(RoadRollerEntity.class, EntityDataSerializers.INT);
   private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
   private TheWorldRoadRollerMotion.MotionPlan motionPlan = new TheWorldRoadRollerMotion.MotionPlan(Vec3.ZERO, Vec3.ZERO, 0.0, 0.0, 0.0, 0.0F);
   private boolean restoreNoGravity;
   private boolean restoreNoPhysics;
   private float clientVisualAge = -1.0F;
   private float clientPreviousVisualAge = -1.0F;

   public RoadRollerEntity(EntityType<? extends RoadRollerEntity> entityType, Level level) {
      super(entityType, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   public void configure(UUID ownerUuid, TheWorldRoadRollerMotion.MotionPlan plan, boolean restoreNoGravity, boolean restoreNoPhysics) {
      this.entityData.set(OWNER_UUID, Optional.ofNullable(ownerUuid));
      this.motionPlan = plan == null ? this.motionPlan : plan;
      this.restoreNoGravity = restoreNoGravity;
      this.restoreNoPhysics = restoreNoPhysics;
      this.setYRot(this.motionPlan.yaw());
      this.yRotO = this.motionPlan.yaw();
   }

   public Optional<UUID> getOwnerUuid() {
      return (Optional<UUID>)this.entityData.get(OWNER_UUID);
   }

   public boolean isOwnedBy(UUID ownerUuid) {
      return ownerUuid != null && this.getOwnerUuid().map(ownerUuid::equals).orElse(false);
   }

   public int getSequenceAge() {
      return (Integer)this.entityData.get(SEQUENCE_AGE);
   }

   public void setSequenceAge(int age) {
      this.entityData.set(SEQUENCE_AGE, Math.max(0, age));
   }

   public boolean isSequenceActive() {
      int age = this.getSequenceAge();
      return age > 0 && age <= 460;
   }

   public boolean isModelVisible() {
      float age = this.level().isClientSide() ? this.getVisualSequenceAge(0.0F) : (float)this.getSequenceAge();
      return age >= 88.0F;
   }

   public float getVisualSequenceAge(float partialTick) {
      if (!this.level().isClientSide()) {
         float current = Math.max(0.0F, (float)this.getSequenceAge());
         float previous = Math.max(0.0F, current - 1.0F);
         return Mth.clamp(Mth.lerp(Math.max(0.0F, partialTick), previous, current), 0.0F, 460.0F);
      } else {
         this.ensureClientVisualAge();
         return Mth.clamp(Mth.lerp(Math.max(0.0F, partialTick), this.clientPreviousVisualAge, this.clientVisualAge), 0.0F, 460.0F);
      }
   }

   public float getCurrentVisualSequenceAge() {
      if (!this.level().isClientSide()) {
         return (float)this.getSequenceAge();
      } else {
         this.ensureClientVisualAge();
         return Math.min(460.0F, this.clientVisualAge);
      }
   }

   public float getPreviousVisualSequenceAge() {
      if (!this.level().isClientSide()) {
         return Math.max(0.0F, (float)this.getSequenceAge() - 1.0F);
      } else {
         this.ensureClientVisualAge();
         return Math.max(0.0F, this.clientPreviousVisualAge);
      }
   }

   private void ensureClientVisualAge() {
      if (this.clientVisualAge < 0.0F) {
         this.clientVisualAge = Math.max(0.0F, (float)this.getSequenceAge());
         this.clientPreviousVisualAge = Math.max(0.0F, this.clientVisualAge - 1.0F);
      }
   }

   public void applyClientVisualTimeline(float previousAge, float currentAge) {
      this.applyClientVisualTimeline(previousAge, currentAge, this.motionPlan.yaw(), this.motionPlan.yaw());
   }

   public void applyClientVisualTimeline(float previousAge, float currentAge, float previousVisualYaw, float currentVisualYaw) {
      if (this.level().isClientSide()) {
         this.clientPreviousVisualAge = Mth.clamp(previousAge, 0.0F, 460.0F);
         this.clientVisualAge = Mth.clamp(currentAge, 0.0F, 460.0F);
         Vec3 previousPlayerPosition = this.getAuthoredPlayerPosition(this.clientPreviousVisualAge);
         Vec3 currentPlayerPosition = this.getAuthoredPlayerPosition(this.clientVisualAge);
         Vec3 previousPosition = TheWorldRoadRollerMotion.roadRollerForPlayerFeetAtYaw(
            this.motionPlan, previousPlayerPosition, this.clientPreviousVisualAge, previousVisualYaw
         );
         Vec3 currentPosition = TheWorldRoadRollerMotion.roadRollerForPlayerFeetAtYaw(
            this.motionPlan, currentPlayerPosition, this.clientVisualAge, currentVisualYaw
         );
         this.xo = previousPosition.x;
         this.yo = previousPosition.y;
         this.zo = previousPosition.z;
         this.xOld = previousPosition.x;
         this.yOld = previousPosition.y;
         this.zOld = previousPosition.z;
         this.setPos(currentPosition.x, currentPosition.y, currentPosition.z);
         this.yRotO = previousVisualYaw;
         this.setYRot(currentVisualYaw);
      }
   }

   public TheWorldRoadRollerMotion.MotionPlan getMotionPlan() {
      return this.motionPlan;
   }

   public boolean restoreNoGravity() {
      return this.restoreNoGravity;
   }

   public boolean restoreNoPhysics() {
      return this.restoreNoPhysics;
   }

   public Vec3 getAuthoredRoadRollerPosition(float age) {
      return TheWorldRoadRollerMotion.roadRollerPosition(this.motionPlan, age);
   }

   public Vec3 getAuthoredPlayerPosition(float age) {
      return TheWorldRoadRollerMotion.playerPosition(this.motionPlan, age);
   }

   protected void defineSynchedData() {
      this.entityData.define(OWNER_UUID, Optional.empty());
      this.entityData.define(SEQUENCE_AGE, 0);
   }

   public void tick() {
      super.tick();
      this.noPhysics = true;
      this.setNoGravity(true);
      this.setDeltaMovement(Vec3.ZERO);
      if (!this.level().isClientSide()) {
         this.setYRot(this.motionPlan.yaw());
         this.yRotO = this.motionPlan.yaw();
      }

      if (this.level().isClientSide() && this.isSequenceActive()) {
         float currentAge = Math.max(0.0F, (float)this.getSequenceAge());
         float previousAge = Math.max(0.0F, currentAge - 1.0F);
         this.applyClientVisualTimeline(previousAge, currentAge);
      }
   }

   public void lerpTo(double x, double y, double z, float yRot, float xRot, int lerpSteps, boolean teleport) {
      if (this.level().isClientSide() && this.isSequenceActive()) {
         this.setXRot(0.0F);
         this.xRotO = 0.0F;
      } else {
         super.lerpTo(x, y, z, yRot, xRot, lerpSteps, teleport);
      }
   }

   public void lerpMotion(double x, double y, double z) {
      if (!this.level().isClientSide() || !this.isSequenceActive()) {
         super.lerpMotion(x, y, z);
      }
   }

   public void writeSpawnData(FriendlyByteBuf buffer) {
      writeVec3(buffer, this.motionPlan.start());
      writeVec3(buffer, this.motionPlan.target());
      buffer.writeDouble(this.motionPlan.leapY());
      buffer.writeDouble(this.motionPlan.apexY());
      buffer.writeDouble(this.motionPlan.revealRollerY());
      buffer.writeFloat(this.motionPlan.yaw());
      buffer.writeBoolean(this.restoreNoGravity);
      buffer.writeBoolean(this.restoreNoPhysics);
   }

   public void readSpawnData(FriendlyByteBuf buffer) {
      this.motionPlan = new TheWorldRoadRollerMotion.MotionPlan(
         readVec3(buffer), readVec3(buffer), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat()
      );
      this.restoreNoGravity = buffer.readBoolean();
      this.restoreNoPhysics = buffer.readBoolean();
      this.setYRot(this.motionPlan.yaw());
      this.yRotO = this.motionPlan.yaw();
      this.clientVisualAge = Math.max(0.0F, (float)this.getSequenceAge());
      this.clientPreviousVisualAge = Math.max(0.0F, this.clientVisualAge - 1.0F);
      Vec3 previousPosition = this.getAuthoredRoadRollerPosition(this.clientPreviousVisualAge);
      Vec3 currentPosition = this.getAuthoredRoadRollerPosition(this.clientVisualAge);
      this.xo = previousPosition.x;
      this.yo = previousPosition.y;
      this.zo = previousPosition.z;
      this.xOld = previousPosition.x;
      this.yOld = previousPosition.y;
      this.zOld = previousPosition.z;
      this.setPos(currentPosition.x, currentPosition.y, currentPosition.z);
   }

   private static void writeVec3(FriendlyByteBuf buffer, Vec3 value) {
      buffer.writeDouble(value.x);
      buffer.writeDouble(value.y);
      buffer.writeDouble(value.z);
   }

   private static Vec3 readVec3(FriendlyByteBuf buffer) {
      return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
   }

   protected void readAdditionalSaveData(CompoundTag tag) {
      if (tag.hasUUID("Owner")) {
         this.entityData.set(OWNER_UUID, Optional.of(tag.getUUID("Owner")));
      }

      this.setSequenceAge(tag.getInt("SequenceAge"));
      this.motionPlan = new TheWorldRoadRollerMotion.MotionPlan(
         new Vec3(tag.getDouble("StartX"), tag.getDouble("StartY"), tag.getDouble("StartZ")),
         new Vec3(tag.getDouble("TargetX"), tag.getDouble("TargetY"), tag.getDouble("TargetZ")),
         tag.getDouble("LeapY"),
         tag.getDouble("ApexY"),
         tag.getDouble("RevealRollerY"),
         tag.getFloat("AuthoredYaw")
      );
      this.restoreNoGravity = tag.getBoolean("RestoreNoGravity");
      this.restoreNoPhysics = tag.getBoolean("RestoreNoPhysics");
   }

   protected void addAdditionalSaveData(CompoundTag tag) {
      this.getOwnerUuid().ifPresent(uuid -> tag.putUUID("Owner", uuid));
      tag.putInt("SequenceAge", this.getSequenceAge());
      tag.putDouble("StartX", this.motionPlan.start().x);
      tag.putDouble("StartY", this.motionPlan.start().y);
      tag.putDouble("StartZ", this.motionPlan.start().z);
      tag.putDouble("TargetX", this.motionPlan.target().x);
      tag.putDouble("TargetY", this.motionPlan.target().y);
      tag.putDouble("TargetZ", this.motionPlan.target().z);
      tag.putDouble("LeapY", this.motionPlan.leapY());
      tag.putDouble("ApexY", this.motionPlan.apexY());
      tag.putDouble("RevealRollerY", this.motionPlan.revealRollerY());
      tag.putFloat("AuthoredYaw", this.motionPlan.yaw());
      tag.putBoolean("RestoreNoGravity", this.restoreNoGravity);
      tag.putBoolean("RestoreNoPhysics", this.restoreNoPhysics);
   }

   public Packet<ClientGamePacketListener> getAddEntityPacket() {
      return NetworkHooks.getEntitySpawningPacket(this);
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController[]{new AnimationController(this, "road_roller_static", 0, animationState -> PlayState.STOP)});
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.animationCache;
   }

   public boolean isPickable() {
      return false;
   }

   public boolean canBeCollidedWith() {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isInvulnerableTo(DamageSource source) {
      return true;
   }

   public boolean shouldBeSaved() {
      return false;
   }
}
