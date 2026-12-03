package net.arna.jcraft.common.entity;

import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.ai.goal.CloneAttackGoal;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class PlayerCloneEntity extends Monster implements RangedAttackMob, IOwnable {
   private static final EntityDataAccessor<Optional<UUID>> MASTER = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private static final EntityDataAccessor<String> MASTER_NAME = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Boolean> SAND = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> RENDER_FOR_MASTER = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Byte> PART_MASK = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.BYTE);
   private final RangedBowAttackGoal<PlayerCloneEntity> bowAttackGoal = new RangedBowAttackGoal(this, 1.0, 30, 15.0F);
   private final CloneAttackGoal cloneAttackGoal = new CloneAttackGoal(this, 1.0) {
      @Override
      public void stop() {
         super.stop();
         PlayerCloneEntity.this.setAggressive(false);
      }

      @Override
      public void start() {
         super.start();
         PlayerCloneEntity.this.setAggressive(true);
      }
   };
   private boolean allowItemExchange = true;
   private GameProfile gameProfile;
   private LivingEntity persistTarget = null;
   private LivingEntity master;
   private int cooldown;
   private int maxCooldown;
   private final PathNavigation navigation;
   private int disabledSlots;
   private PlayerCloneEntity.CloneKind kind = PlayerCloneEntity.CloneKind.NORMAL;

   public PlayerCloneEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.PLAYER_CLONE.get(), world);
      Arrays.fill(this.armorDropChances, 2.0F);
      Arrays.fill(this.handDropChances, 2.0F);
      this.updateAttackType();
      this.navigation = this.getNavigation();
      this.cooldown = 0;
      this.maxCooldown = 10;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(MASTER, Optional.empty());
      this.entityData.define(MASTER_NAME, "");
      this.entityData.define(SAND, false);
      this.entityData.define(RENDER_FOR_MASTER, true);
      this.entityData.define(PART_MASK, (byte)0);
   }

   public void disableDrops() {
      Arrays.fill(this.armorDropChances, 0.0F);
      Arrays.fill(this.handDropChances, 0.0F);
   }

   public void disableItemExchange() {
      this.allowItemExchange = false;
   }

   public void disableExperience() {
      this.xpReward = 0;
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   public GameProfile getGameProfile() {
      if ((
            this.gameProfile == null
               || this.gameProfile.getId() == null
               || this.gameProfile.getName() == null
               || !this.gameProfile.getId().equals(this.getMasterId())
               || !this.gameProfile.getName().equals(this.getMasterName())
         )
         && this.getMasterId() != null) {
         this.gameProfile = new GameProfile(this.getMasterId(), this.getMasterName());
      }

      return this.gameProfile;
   }

   @Override
   public void setMaster(LivingEntity m) {
      this.master = m;
      Component mName = m.getName();
      this.setCustomName(mName);
      this.entityData.set(MASTER, Optional.of(m.getUUID()));
      this.entityData.set(MASTER_NAME, m.getScoreboardName());
      if (m instanceof ServerPlayer player) {
         byte partMask = 0;

         for (PlayerModelPart part : PlayerModelPart.values()) {
            if (player.isModelPartShown(part)) {
               partMask |= (byte)part.getMask();
            }
         }

         this.entityData.set(PART_MASK, partMask);
         this.setLeftHanded(player.getMainArm() == HumanoidArm.LEFT);
      }
   }

   public UUID getMasterId() {
      return (UUID)((Optional)this.entityData.get(MASTER)).orElse(null);
   }

   @NonNull
   public String getMasterName() {
      return (String)this.entityData.get(MASTER_NAME);
   }

   public boolean shouldRenderForMaster() {
      return (Boolean)this.entityData.get(RENDER_FOR_MASTER);
   }

   public void setShouldRenderForMaster(boolean shouldRenderForMaster) {
      this.entityData.set(RENDER_FOR_MASTER, shouldRenderForMaster);
   }

   public boolean isSand() {
      return (Boolean)this.entityData.get(SAND);
   }

   public void markSand() {
      this.entityData.set(SAND, true);
   }

   public byte getPartMask() {
      return (Byte)this.entityData.get(PART_MASK);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(1, new FloatGoal(this));
      this.goalSelector.addGoal(5, new RandomStrollGoal(this, 1.0));
      this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, LivingEntity.class, 32.0F));
      this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
   }

   protected boolean shouldDespawnInPeaceful() {
      return false;
   }

   public boolean canPickUpLoot() {
      return true;
   }

   public void addAdditionalSaveData(CompoundTag nbt) {
      super.addAdditionalSaveData(nbt);
      if (this.getMasterId() != null) {
         nbt.putUUID("Master", this.getMasterId());
         nbt.putString("MasterName", this.getMasterName());
         nbt.putByte("PartMask", this.getPartMask());
         this.disabledSlots = nbt.getInt("DisabledSlots");
      }
   }

   public void readAdditionalSaveData(CompoundTag nbt) {
      super.readAdditionalSaveData(nbt);
      if (nbt.hasUUID("Master")) {
         this.entityData.set(MASTER, Optional.of(nbt.getUUID("Master")));
         this.entityData.set(MASTER_NAME, nbt.getString("MasterName"));
         this.entityData.set(PART_MASK, nbt.getByte("PartMask"));
         this.disabledSlots = nbt.getInt("DisabledSlots");
      }

      this.updateAttackType();
   }

   private EquipmentSlot getSlotFromPosition(Vec3 hitPos) {
      EquipmentSlot equipmentSlot = EquipmentSlot.MAINHAND;
      double d = hitPos.y;
      EquipmentSlot equipmentSlot2 = EquipmentSlot.FEET;
      if (d >= 0.1 && d < 0.55 && this.hasItemInSlot(equipmentSlot2)) {
         equipmentSlot = EquipmentSlot.FEET;
      } else if (d >= 0.9 && d < 1.6 && this.hasItemInSlot(EquipmentSlot.CHEST)) {
         equipmentSlot = EquipmentSlot.CHEST;
      } else if (d >= 0.4 && d < 1.2 && this.hasItemInSlot(EquipmentSlot.LEGS)) {
         equipmentSlot = EquipmentSlot.LEGS;
      } else if (d >= 1.6 && this.hasItemInSlot(EquipmentSlot.HEAD)) {
         equipmentSlot = EquipmentSlot.HEAD;
      } else if (!this.hasItemInSlot(EquipmentSlot.MAINHAND) && this.hasItemInSlot(EquipmentSlot.OFFHAND)) {
         equipmentSlot = EquipmentSlot.OFFHAND;
      }

      return equipmentSlot;
   }

   public InteractionResult interactAt(Player player, Vec3 hitPos, InteractionHand hand) {
      if (player == this.master && player.isShiftKeyDown() && this.allowItemExchange) {
         ItemStack itemStack = player.getItemInHand(hand);
         if (itemStack.is(Items.NAME_TAG)) {
            return InteractionResult.PASS;
         } else if (player.isSpectator()) {
            return InteractionResult.SUCCESS;
         } else if (player.level().isClientSide) {
            return InteractionResult.CONSUME;
         } else {
            EquipmentSlot equipmentSlot = Mob.getEquipmentSlotForItem(itemStack);
            if (itemStack.isEmpty()) {
               EquipmentSlot equipmentSlot2 = this.getSlotFromPosition(hitPos);
               EquipmentSlot equipmentSlot3 = this.isSlotDisabled(equipmentSlot2) ? equipmentSlot : equipmentSlot2;
               if (this.hasItemInSlot(equipmentSlot3) && this.equip(player, equipmentSlot2, itemStack, hand)) {
                  return InteractionResult.SUCCESS;
               }
            } else {
               if (this.isSlotDisabled(equipmentSlot)) {
                  return InteractionResult.FAIL;
               }

               if (this.equip(player, equipmentSlot, itemStack, hand)) {
                  return InteractionResult.SUCCESS;
               }
            }

            return InteractionResult.PASS;
         }
      } else {
         return InteractionResult.FAIL;
      }
   }

   private boolean isSlotDisabled(EquipmentSlot slot) {
      return (this.disabledSlots & 1 << slot.getIndex()) != 0;
   }

   private boolean equip(Player player, EquipmentSlot slot, ItemStack stack, InteractionHand hand) {
      ItemStack itemStack = this.getItemBySlot(slot);
      if (!itemStack.isEmpty() && (this.disabledSlots & 1 << slot.getIndex() + 8) != 0) {
         return false;
      } else if (itemStack.isEmpty() && (this.disabledSlots & 1 << slot.getIndex() + 16) != 0) {
         return false;
      } else if (player.getAbilities().instabuild && itemStack.isEmpty() && !stack.isEmpty()) {
         ItemStack itemStack2 = stack.copy();
         itemStack2.setCount(1);
         this.setItemSlot(slot, itemStack2);
         return true;
      } else if (stack.isEmpty() || stack.getCount() <= 1) {
         this.setItemSlot(slot, stack);
         player.setItemInHand(hand, itemStack);
         return true;
      } else if (!itemStack.isEmpty()) {
         return false;
      } else {
         ItemStack itemStack2 = stack.copy();
         itemStack2.setCount(1);
         this.setItemSlot(slot, itemStack2);
         stack.shrink(1);
         return true;
      }
   }

   public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
      super.setItemSlot(slot, stack);
      this.updateAttackType();
      if (slot == EquipmentSlot.MAINHAND) {
         double maxCooldown = 10.0;

         for (AttributeModifier attackSpeedModifier : this.getMainHandItem().getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED)) {
            maxCooldown *= -attackSpeedModifier.getAmount();
         }

         if (maxCooldown < 0.0) {
            maxCooldown = 0.0;
         }

         this.maxCooldown = (int)maxCooldown;
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.isSand() && this.tickCount % 4 == 0) {
            this.level()
               .addParticle(
                  new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
                  this.getX() + this.getRandom().triangle(0.0, 0.5),
                  this.getRandomY(),
                  this.getZ() + this.getRandom().triangle(0.0, 0.5),
                  0.0,
                  0.0,
                  0.0
               );
         }
      } else if (this.master == null) {
         if (this.kind == PlayerCloneEntity.CloneKind.KING_CRIMSON) {
            this.discard();
            return;
         }

         if (this.tickCount % 40 == 0) {
            UUID master = this.getMasterId();
            if (master != null) {
               for (ServerPlayer serverPlayerEntity : ((ServerLevel)this.level()).players()) {
                  if (serverPlayerEntity.getUUID().equals(master)) {
                     this.master = serverPlayerEntity;
                  }
               }
            }
         }

         LivingEntity attacker = this.getLastHurtByMob();
         if (attacker != null) {
            this.setTarget(attacker);
         }
      } else {
         this.cooldown--;
         if (this.persistTarget == null) {
            LivingEntity attacking = this.master.getLastHurtMob();
            if (attacking != null && attacking.isAlive()) {
               this.persistTarget = attacking;
            }

            LivingEntity attacker = this.master.getLastHurtByMob();
            if (attacker != null && attacker.isAlive()) {
               this.persistTarget = attacker;
            }

            if (this.distanceToSqr(this.master) > 100.0) {
               this.navigation.moveTo(this.master, 1.0);
            }
         } else if (this.persistTarget.isAlive() && this.canAttack(this.persistTarget)) {
            this.setTarget(this.persistTarget);
         } else {
            this.persistTarget = null;
            this.setTarget(null);
            if (!this.navigation.isDone()) {
               this.navigation.stop();
            }
         }
      }

      if (this.kind == PlayerCloneEntity.CloneKind.KING_CRIMSON) {
         StandEntity stand = JUtils.getStand(this.master);
         if (stand == null) {
            this.discard();
            return;
         }

         if (stand instanceof KingCrimsonEntity kc) {
            if (kc.getTETime() <= 0) {
               this.discard();
            }
         } else {
            this.discard();
         }
      }
   }

   public boolean canAttack(LivingEntity target) {
      return target != this.master
         && target != this
         && (!(target instanceof PlayerCloneEntity clone) || !clone.getMasterId().equals(this.getMasterId()))
         && super.canAttack(target);
   }

   public void updateAttackType() {
      if (this.level() != null && !this.level().isClientSide) {
         this.goalSelector.removeGoal(this.cloneAttackGoal);
         this.goalSelector.removeGoal(this.bowAttackGoal);
         ItemStack itemStack = this.getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW));
         if (itemStack.is(Items.BOW)) {
            this.goalSelector.addGoal(2, this.bowAttackGoal);
         } else {
            this.goalSelector.addGoal(2, this.cloneAttackGoal);
         }
      }
   }

   public boolean hurt(DamageSource source, float amount) {
      return super.hurt(source, amount);
   }

   public void performRangedAttack(LivingEntity target, float pullProgress) {
      ItemStack itemStack = this.getProjectile(this.getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW)));
      AbstractArrow persistentProjectileEntity = this.createArrowProjectile(itemStack, pullProgress);
      double d = target.getX() - this.getX();
      double e = target.getY(0.33) - persistentProjectileEntity.getY();
      double f = target.getZ() - this.getZ();
      double g = Math.sqrt(d * d + f * f);
      persistentProjectileEntity.shoot(d, e + g * 0.2, f, 1.6F, 2.0F);
      this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
      this.level().addFreshEntity(persistentProjectileEntity);
   }

   protected AbstractArrow createArrowProjectile(ItemStack arrow, float damageModifier) {
      return ProjectileUtil.getMobArrow(this, arrow, damageModifier);
   }

   public static Builder createCloneAttributes() {
      return LivingEntity.createLivingAttributes()
         .add(Attributes.FOLLOW_RANGE, 16.0)
         .add(Attributes.ATTACK_KNOCKBACK)
         .add(Attributes.ATTACK_DAMAGE, 2.0)
         .add(Attributes.MOVEMENT_SPEED, 0.3);
   }

   public int getCooldown() {
      return this.cooldown;
   }

   public void startCooldown() {
      this.cooldown = this.maxCooldown;
   }

   public boolean isAllowItemExchange() {
      return this.allowItemExchange;
   }

   public void setAllowItemExchange(boolean allowItemExchange) {
      this.allowItemExchange = allowItemExchange;
   }

   public PlayerCloneEntity.CloneKind getKind() {
      return this.kind;
   }

   public void setKind(PlayerCloneEntity.CloneKind kind) {
      this.kind = kind;
   }

   public static enum CloneKind {
      NORMAL,
      KING_CRIMSON;
   }
}
