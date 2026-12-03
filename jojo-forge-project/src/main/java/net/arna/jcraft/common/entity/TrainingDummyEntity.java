package net.arna.jcraft.common.entity;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.EnumSet;
import java.util.List;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.itfs.ICustomDamageHandler;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.common.entity.spec.BrawlerSpecUser;
import net.arna.jcraft.common.network.s2c.DamageNumberPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class TrainingDummyEntity extends Mob implements ICustomDamageHandler {
   public static final int HIT_ANIMATION_LENGTH = 6;
   private static final EntityDataAccessor<Boolean> HAS_KNOCKDOWN = SynchedEntityData.defineId(TrainingDummyEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> HIT_COUNTER = SynchedEntityData.defineId(TrainingDummyEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Long> HIT_START_TIME = SynchedEntityData.defineId(TrainingDummyEntity.class, EntityDataSerializers.LONG);
   private boolean invisible;
   private static final AzCommand DUMMY_HIT = AzCommand.create("base_controller", "animation.sandbag.hit", AzPlayBehaviors.PLAY_ONCE);
   private static final AzCommand DUMMY_IDLE = AzCommand.create("base_controller", "animation.sandbag.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand DUMMY_KNOCKDOWN = AzCommand.create("base_controller", "animation.sandbag.knockdown", AzPlayBehaviors.HOLD_ON_LAST_FRAME);
   private static final AzCommand DUMMY_KNOCKDOWN_IDLE = AzCommand.create("base_controller", "animation.sandbag.knockdownidle", AzPlayBehaviors.LOOP);
   private int lastHitCounter = -1;
   private boolean lastKnockdownState = false;

   public TrainingDummyEntity(EntityType<? extends TrainingDummyEntity> entityType, Level level) {
      super(entityType, level);
      this.setMaxUpStep(0.0F);
      this.setPersistenceRequired();
   }

   @NotNull
   public static Builder createLivingAttributes() {
      return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.ARMOR, 5.0);
   }

   public TrainingDummyEntity(Level level, double x, double y, double z) {
      this((EntityType<? extends TrainingDummyEntity>)JEntityTypeRegistry.TRAINING_DUMMY.get(), level);
      this.setPos(x, y, z);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(HAS_KNOCKDOWN, false);
      this.entityData.define(HIT_COUNTER, 0);
      this.entityData.define(HIT_START_TIME, 0L);
   }

   public void addAdditionalSaveData(@NotNull CompoundTag compound) {
      super.addAdditionalSaveData(compound);
      compound.putBoolean("Invisible", this.isInvisible());
   }

   public void readAdditionalSaveData(@NotNull CompoundTag compound) {
      super.readAdditionalSaveData(compound);
      this.setInvisible(compound.getBoolean("Invisible"));
   }

   private boolean isOnKnockbackDisablingBlock() {
      BlockPos center = this.blockPosition();

      for (int y = 0; y >= -1; y--) {
         BlockPos checkPos = center.offset(0, y, 0);
         if (this.level().getBlockState(checkPos).is(JTagRegistry.DUMMY_KNOCKBACK_BLOCKING)) {
            return true;
         }
      }

      return false;
   }

   public boolean isPushable() {
      return !this.isOnKnockbackDisablingBlock();
   }

   protected void doPush(@NotNull Entity entity) {
      if (!this.isOnKnockbackDisablingBlock()) {
         super.doPush(entity);
      }
   }

   public boolean canBeLeashed(Player player) {
      return !player.isSpectator();
   }

   @NotNull
   protected InteractionResult mobInteract(Player player, @NotNull InteractionHand hand) {
      ItemStack mainHand = player.getMainHandItem();
      ItemStack offHand = player.getOffhandItem();
      if (mainHand.isEmpty() && offHand.isEmpty()) {
         if (!player.level().isClientSide()) {
            ItemStack dummyItem = new ItemStack((ItemLike)JItemRegistry.TRAINING_DUMMY.get());
            player.getInventory().add(dummyItem);
            if (this.isLeashed()) {
               this.dropLeash(false, true);
            }

            for (Mob brawler : player.level().getEntitiesOfClass(BrawlerSpecUser.class, AABB.ofSize(this.position(), 100.0, 10.0, 100.0), Entity::isAlive)) {
               if (brawler.getTarget() == this) {
                  brawler.setTarget(null);
               }

               if (!player.isCreative()) {
                  brawler.setTarget(player);
               }
            }

            this.discard();
         }

         return InteractionResult.SUCCESS;
      } else {
         return InteractionResult.PASS;
      }
   }

   @Override
   public boolean reflectsDamage() {
      return false;
   }

   @Override
   public boolean handleDamage(
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelAttacks
   ) {
      if (!this.level().isClientSide() && !this.isRemoved()) {
         if (damage > 0.0F) {
            sendDamageNumberPacket(this, damage);
         }

         if (attacker != null) {
            double deltaX = attacker.getX() - this.getX();
            double deltaZ = attacker.getZ() - this.getZ();
            float yaw = (float)(Math.atan2(deltaZ, deltaX) * 180.0 / 3.141592653589793) - 90.0F;
            this.setYRot(yaw);
            this.setYHeadRot(yaw);
            this.setYBodyRot(yaw);
         }

         int currentCounter = (Integer)this.entityData.get(HIT_COUNTER);
         this.entityData.set(HIT_COUNTER, currentCounter + 1);
         this.entityData.set(HIT_START_TIME, this.level().getGameTime());
         this.level().broadcastEntityEvent(this, (byte)32);
         this.level().broadcastEntityEvent(this, (byte)2);
         if (!this.isOnKnockbackDisablingBlock() && kbVec != null) {
            this.push(kbVec.x, kbVec.y, kbVec.z);
            this.hasImpulse = true;
         }

         if (stunTicks > 0) {
            JCraft.stun(this, stunTicks, stunLevel);
         }

         return true;
      } else {
         return false;
      }
   }

   protected void actuallyHurt(@NotNull DamageSource damageSource, float damageAmount) {
      if (damageAmount >= 3.4028235E38F || this.position().y() < (double)this.level().getMinBuildHeight()) {
         super.actuallyHurt(damageSource, damageAmount);
      }
   }

   public boolean hurt(@NotNull DamageSource source, float amount) {
      if (!this.level().isClientSide() && !this.isRemoved() && !this.isInvulnerableTo(source) && !this.invisible) {
         if (amount > 0.0F && amount < 3.4028235E38F) {
            sendDamageNumberPacket(this, amount);
         }

         Entity directAttacker = source.getEntity();
         if (directAttacker != null && amount < 3.4028235E38F) {
            double deltaX = directAttacker.getX() - this.getX();
            double deltaZ = directAttacker.getZ() - this.getZ();
            float yaw = (float)(Math.atan2(deltaZ, deltaX) * 180.0 / 3.141592653589793) - 90.0F;
            this.setYRot(yaw);
            this.setYHeadRot(yaw);
            this.setYBodyRot(yaw);
         }

         int currentCounter = (Integer)this.entityData.get(HIT_COUNTER);
         this.entityData.set(HIT_COUNTER, currentCounter + 1);
         this.entityData.set(HIT_START_TIME, this.level().getGameTime());
         return super.hurt(source, amount);
      } else {
         return false;
      }
   }

   private static void sendDamageNumberPacket(TrainingDummyEntity entity, float damage) {
      if (entity.level() instanceof ServerLevel serverLevel) {
         Vec3 var6 = entity.position();
         List<ServerPlayer> nearbyPlayers = serverLevel.getEntitiesOfClass(ServerPlayer.class, new AABB(var6.add(64.0, 64.0, 64.0), var6.subtract(64.0, 64.0, 64.0)));
         if (!nearbyPlayers.isEmpty()) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            new DamageNumberPacket(entity.getId(), damage).write(buf);
            NetworkManager.sendToPlayers(nearbyPlayers, JPacketRegistry.S2C_DAMAGE_NUMBER, buf);
         }
      }
   }

   public void tick() {
      super.tick();
      if (!this.isDeadOrDying()) {
         this.setHealth(this.getMaxHealth());
      }

      if (!this.level().isClientSide()) {
         boolean hasKnockdown = this.hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get());
         boolean currentSyncValue = (Boolean)this.entityData.get(HAS_KNOCKDOWN);
         if (currentSyncValue != hasKnockdown) {
            this.entityData.set(HAS_KNOCKDOWN, hasKnockdown);
         }
      } else {
         boolean hasKnockdown = (Boolean)this.entityData.get(HAS_KNOCKDOWN);
         if (hasKnockdown) {
            if (!this.lastKnockdownState) {
               this.lastKnockdownState = true;
               DUMMY_KNOCKDOWN.sendForEntity(this);
            } else {
               DUMMY_KNOCKDOWN_IDLE.sendForEntity(this);
            }
         } else {
            this.lastKnockdownState = false;
            int currentHitCounter = (Integer)this.entityData.get(HIT_COUNTER);
            long hitStartTime = (Long)this.entityData.get(HIT_START_TIME);
            long currentTime = this.level().getGameTime();
            if (currentHitCounter != this.lastHitCounter && currentHitCounter > 0) {
               this.lastHitCounter = currentHitCounter;
               DUMMY_HIT.sendForEntity(this);
            }

            boolean stillInHitAnimation = currentTime - hitStartTime < 6L && hitStartTime > 0L;
            if (!stillInHitAnimation) {
               DUMMY_IDLE.sendForEntity(this);
            }
         }
      }

      if (this.isLeashed()) {
         Entity holder = this.getLeashHolder();
         if (holder != null) {
            this.enforceLeashDistance(holder);
         }
      }
   }

   private void enforceLeashDistance(Entity holder) {
      double targetDistance = 2.0;
      double currentDistance = (double)this.distanceTo(holder);
      if (currentDistance > targetDistance) {
         Vec3 holderPos = holder.position();
         Vec3 myPos = this.position();
         Vec3 direction = holderPos.subtract(myPos).normalize();
         double excess = currentDistance - targetDistance;
         double springForce = excess * 0.2;
         Vec3 currentVel = this.getDeltaMovement();
         Vec3 correction = direction.scale(springForce);
         this.setDeltaMovement(currentVel.add(correction));
         this.hasImpulse = true;
      }
   }

   public void handleEntityEvent(byte id) {
      if (id == 32) {
         if (this.level().isClientSide()) {
            this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), SoundEvents.WOOL_STEP, this.getSoundSource(), 0.3F, 1.0F, false);
         }
      } else if (id == 2) {
         if (this.level().isClientSide()) {
            this.hurtTime = this.hurtDuration = 10;
         }
      } else {
         super.handleEntityEvent(id);
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new Goal() {
         {
            this.setFlags(EnumSet.of(Flag.MOVE));
         }

         public boolean canUse() {
            if (!TrainingDummyEntity.this.isLeashed()) {
               return false;
            } else {
               Entity holder = TrainingDummyEntity.this.getLeashHolder();
               if (holder == null) {
                  return false;
               } else if (holder instanceof LeashFenceKnotEntity) {
                  return TrainingDummyEntity.this.distanceToSqr(holder) > 0.25;
               } else {
                  return holder instanceof LivingEntity ? TrainingDummyEntity.this.distanceToSqr(holder) > 1.0 : false;
               }
            }
         }

         public void tick() {
            Entity holder = TrainingDummyEntity.this.getLeashHolder();
            if (holder != null) {
               TrainingDummyEntity.this.getNavigation().moveTo(holder, 0.5);
            }
         }
      });
   }

   protected void customServerAiStep() {
      if (this.isLeashed()) {
         Entity holder = this.getLeashHolder();
         if (holder != null) {
            double requiredDistance;
            if (holder instanceof LeashFenceKnotEntity) {
               requiredDistance = 0.25;
            } else {
               if (!(holder instanceof LivingEntity)) {
                  return;
               }

               requiredDistance = 1.0;
            }

            if (this.distanceToSqr(holder) > requiredDistance) {
               this.getNavigation().moveTo(holder, 0.5);
            }
         }
      }
   }

   public boolean canBeSeenAsEnemy() {
      return true;
   }

   public boolean canBeSeenByAnyone() {
      return true;
   }

   public boolean canBeAffected(@NotNull MobEffectInstance effectInstance) {
      return super.canBeAffected(effectInstance);
   }

   public boolean isInvulnerableTo(DamageSource damageSource) {
      return false;
   }

   @NotNull
   public Iterable<ItemStack> getArmorSlots() {
      return List.of();
   }

   @NotNull
   public ItemStack getItemBySlot(@NotNull EquipmentSlot slot) {
      return ItemStack.EMPTY;
   }

   public void setItemSlot(@NotNull EquipmentSlot slot, @NotNull ItemStack stack) {
   }

   @NotNull
   public HumanoidArm getMainArm() {
      return HumanoidArm.RIGHT;
   }

   public boolean shouldShowName() {
      return false;
   }

   public boolean isCustomNameVisible() {
      return false;
   }

   public boolean hasCustomName() {
      return false;
   }

   @NotNull
   public Component getDisplayName() {
      return Component.empty();
   }

   @NotNull
   public Component getName() {
      return Component.empty();
   }

   public Component getCustomName() {
      return null;
   }

   public void setCustomNameVisible(boolean alwaysRenderNameTag) {
   }

   protected SoundEvent getHurtSound(@NotNull DamageSource damageSource) {
      return SoundEvents.WOOL_STEP;
   }

   protected SoundEvent getDeathSound() {
      return SoundEvents.ARMOR_STAND_BREAK;
   }

   public boolean isAffectedByPotions() {
      return true;
   }

   @NotNull
   public Pose getPose() {
      return this.hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get()) ? Pose.STANDING : super.getPose();
   }

   public boolean attackable() {
      return true;
   }

   public ItemStack getPickResult() {
      return new ItemStack((ItemLike)JItemRegistry.TRAINING_DUMMY.get());
   }

   protected void updateInvisibilityStatus() {
      this.setInvisible(this.invisible);
   }

   public void setInvisible(boolean invisible) {
      this.invisible = invisible;
      super.setInvisible(invisible);
   }

   @NotNull
   public PushReaction getPistonPushReaction() {
      return PushReaction.IGNORE;
   }
}
