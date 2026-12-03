package net.arna.jcraft.common.entity.vehicle;

import java.util.Collections;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity.MovementEmission;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractGroundVehicleEntity extends LivingEntity {
   public static final String DEATH_CONTROLLER = "death";
   public static final String SHAKE_CONTROLLER = "shake";
   public static final String MOVEMENT_CONTROLLER = "movement";
   public static final String STEERING_CONTROLLER = "steering";
   public static final String HIT_CONTROLLER = "hit";
   protected static final AzCommand DEATH_CMD = AzCommand.create("death", "explode", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand SHAKE_CMD = AzCommand.create("shake", "shake", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand MOVE_FORWARD_CMD = AzCommand.create("movement", "forward", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand MOVE_BACKWARD_CMD = AzCommand.create("movement", "back", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand STEER_NEUTRAL_CMD = AzCommand.create("steering", "steer_neutral", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand STEER_LEFT_CMD = AzCommand.create("steering", "steer_left", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand STEER_RIGHT_CMD = AzCommand.create("steering", "steer_right", AzPlayBehaviors.PLAY_ONCE);
   protected static final AzCommand HIT_CMD = AzCommand.create("hit", "hit", AzPlayBehaviors.PLAY_ONCE);
   protected boolean left = false;
   protected boolean right = false;
   protected boolean forward = false;
   protected boolean back = false;
   protected boolean space = false;
   protected boolean sneak = false;
   protected float oldYRot = 0.0F;
   private Entity owner;
   protected boolean stopsWithoutDriver = true;
   protected boolean pushBelow = true;
   private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(AbstractGroundVehicleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> HURT_TIME = SynchedEntityData.defineId(AbstractGroundVehicleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> TURN_LEFT = SynchedEntityData.defineId(AbstractGroundVehicleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> TURN_RIGHT = SynchedEntityData.defineId(AbstractGroundVehicleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> MOVE_FORWARD = SynchedEntityData.defineId(
      AbstractGroundVehicleEntity.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Boolean> MOVE_BACK = SynchedEntityData.defineId(AbstractGroundVehicleEntity.class, EntityDataSerializers.BOOLEAN);

   public AbstractGroundVehicleEntity(EntityType<? extends LivingEntity> entityType, Level level) {
      super(entityType, level);
   }

   @NonNull
   protected MovementEmission getMovementEmission() {
      return MovementEmission.EVENTS;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DAMAGE, 0.0F);
      this.entityData.define(TURN_LEFT, false);
      this.entityData.define(TURN_RIGHT, false);
      this.entityData.define(MOVE_FORWARD, false);
      this.entityData.define(MOVE_BACK, false);
      this.entityData.define(HURT_TIME, 0);
   }

   public boolean canCollideWith(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return Boat.canVehicleCollide(this, entity);
      }
   }

   public boolean canBeCollidedWith() {
      return true;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isPickable() {
      return this.isAlive();
   }

   public boolean isAlive() {
      return !this.isRemoved();
   }

   public void updateInputs(int forward, int left, boolean jump, boolean sneak) {
      if (forward == 0) {
         this.forward = false;
         this.back = false;
      }

      if (forward > 0) {
         this.forward = true;
         this.back = false;
      }

      if (forward < 0) {
         this.forward = false;
         this.back = true;
      }

      if (left == 0) {
         this.left = false;
         this.right = false;
      }

      if (left > 0) {
         this.left = true;
         this.right = false;
      }

      if (left < 0) {
         this.left = false;
         this.right = true;
      }

      this.entityData.set(TURN_LEFT, this.left);
      this.entityData.set(TURN_RIGHT, this.right);
      this.entityData.set(MOVE_FORWARD, this.forward);
      this.entityData.set(MOVE_BACK, this.back);
      this.space = jump;
      this.sneak = sneak;
   }

   public final boolean steeringLeft() {
      return (Boolean)this.entityData.get(TURN_LEFT);
   }

   public final boolean steeringRignt() {
      return (Boolean)this.entityData.get(TURN_RIGHT);
   }

   public final boolean movingForward() {
      return (Boolean)this.entityData.get(MOVE_FORWARD);
   }

   public final boolean movingBack() {
      return (Boolean)this.entityData.get(MOVE_BACK);
   }

   public final float getDamage() {
      return (Float)this.entityData.get(DAMAGE);
   }

   public final void setDamage(float damage) {
      this.entityData.set(DAMAGE, damage);
   }

   public final int getHurtTime() {
      return (Integer)this.entityData.get(HURT_TIME);
   }

   public final void setHurtTime(int time) {
      this.entityData.set(HURT_TIME, time);
   }

   public void tick() {
      super.tick();
      Level level = this.level();
      boolean client = level.isClientSide();
      if (this.stopsWithoutDriver && !this.isVehicle()) {
         this.updateInputs(0, 0, false, false);
      }

      if (client) {
         JCraft.getClientEntityHandler().vehicleMovementTick(this);
      } else {
         this.movementTick(this.forward, this.left, this.back, this.right, this.space, this.sneak);
      }

      if (this.isControlledByLocalInstance()) {
         this.move(MoverType.SELF, this.getDeltaMovement());
      }

      if (this.pushBelow && !client) {
         Direction gravity = GravityChangerAPI.getGravityDirection(this);
         Vec3 down = new Vec3((double)gravity.getStepX(), (double)gravity.getStepY(), (double)gravity.getStepZ());
         AABB beneathBox = this.getBoundingBox().move(down);

         for (Entity entity : level.getEntities(this, beneathBox)) {
            if (entity.isPushable()) {
               JUtils.addVelocity(entity, entity.position().subtract(this.position()).normalize().scale(0.1));
            }
         }
      }

      int hurtTime = this.getHurtTime();
      if (hurtTime > 0) {
         this.setHurtTime(hurtTime - 1);
      }
   }

   public abstract void movementTick(boolean var1, boolean var2, boolean var3, boolean var4, boolean var5, boolean var6);

   public boolean hurt(@NonNull DamageSource source, float amount) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else if (super.hurt(source, amount)) {
         this.setHurtTime(5);
         return true;
      } else {
         return false;
      }
   }

   public float getGroundFriction() {
      AABB aABB = this.getBoundingBox();
      AABB aABB2 = new AABB(aABB.minX, aABB.minY - 0.001, aABB.minZ, aABB.maxX, aABB.minY, aABB.maxZ);
      int i = Mth.floor(aABB2.minX) - 1;
      int j = Mth.ceil(aABB2.maxX) + 1;
      int k = Mth.floor(aABB2.minY) - 1;
      int l = Mth.ceil(aABB2.maxY) + 1;
      int m = Mth.floor(aABB2.minZ) - 1;
      int n = Mth.ceil(aABB2.maxZ) + 1;
      VoxelShape voxelShape = Shapes.create(aABB2);
      float f = 0.0F;
      int o = 0;
      MutableBlockPos mutableBlockPos = new MutableBlockPos();

      for (int p = i; p < j; p++) {
         for (int q = m; q < n; q++) {
            int r = (p != i && p != j - 1 ? 0 : 1) + (q != m && q != n - 1 ? 0 : 1);
            if (r != 2) {
               for (int s = k; s < l; s++) {
                  if (r <= 0 || s != k && s != l - 1) {
                     mutableBlockPos.set(p, s, q);
                     BlockState blockState = this.level().getBlockState(mutableBlockPos);
                     if (!(blockState.getBlock() instanceof WaterlilyBlock)
                        && Shapes.joinIsNotEmpty(
                           blockState.getCollisionShape(this.level(), mutableBlockPos).move((double)p, (double)s, (double)q), voxelShape, BooleanOp.AND
                        )) {
                        f += blockState.getBlock().getFriction();
                        o++;
                     }
                  }
               }
            }
         }
      }

      return f / (float)o;
   }

   @NonNull
   public Iterable<ItemStack> getArmorSlots() {
      return Collections.emptyList();
   }

   @NonNull
   public ItemStack getItemBySlot(@NonNull EquipmentSlot slot) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else {
         return ItemStack.EMPTY;
      }
   }

   public void setItemSlot(@NonNull EquipmentSlot slot, @NonNull ItemStack stack) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      }
   }

   @NonNull
   public HumanoidArm getMainArm() {
      return HumanoidArm.RIGHT;
   }

   public boolean shouldShowName() {
      return false;
   }

   @Nullable
   public LivingEntity getControllingPassenger() {
      Entity var2 = this.getFirstPassenger();
      return var2 instanceof LivingEntity ? (LivingEntity)var2 : null;
   }

   public float getOldYRot() {
      return this.oldYRot;
   }

   public Entity getOwner() {
      return this.owner;
   }

   public void setOwner(Entity owner) {
      this.owner = owner;
   }
}
