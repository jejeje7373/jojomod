package net.arna.jcraft.common.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class GERScorpionEntity extends Mob implements IOwnable {
   private static final EntityDataAccessor<Optional<UUID>> OWNERUUID = SynchedEntityData.defineId(GERScorpionEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private static final EntityDataAccessor<Boolean> ISROCK = SynchedEntityData.defineId(GERScorpionEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> CHARGED = SynchedEntityData.defineId(GERScorpionEntity.class, EntityDataSerializers.BOOLEAN);
   private Vec3 initialVel;
   private LivingEntity jumpTarget;
   private LivingEntity owner;
   private int landedTimer;
   private int rockStun = 15;
   private static final AzCommand ROCK_IDLE = AzCommand.create("base_controller", "animation.gerscorpion.rock", AzPlayBehaviors.LOOP);
   private static final AzCommand TRANSFORM = AzCommand.create("base_controller", "animation.gerscorpion.transform");
   private static final AzCommand ATTACK = AzCommand.create("base_controller", "animation.gerscorpion.attack", AzPlayBehaviors.HOLD_ON_LAST_FRAME);

   public GERScorpionEntity(EntityType<? extends Mob> entityType, Level world) {
      super(entityType, world);
      this.setDiscardFriction(true);
   }

   public void setInitialVel(Vec3 initV) {
      this.setDeltaMovement(initV);
      this.initialVel = initV;
      ROCK_IDLE.sendForEntity(this);
   }

   public Optional<UUID> getOwnerUUID() {
      return (Optional<UUID>)this.entityData.get(OWNERUUID);
   }

   public void setOwnerUUID(UUID uuid) {
      this.entityData.set(OWNERUUID, Optional.of(uuid));
   }

   public boolean isRock() {
      return (Boolean)this.entityData.get(ISROCK);
   }

   public void setRock(boolean r) {
      this.entityData.set(ISROCK, r);
   }

   public boolean isCharged() {
      return (Boolean)this.entityData.get(CHARGED);
   }

   public void charge() {
      this.entityData.set(CHARGED, true);
      this.rockStun = 21;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(OWNERUUID, Optional.empty());
      this.entityData.define(ISROCK, true);
      this.entityData.define(CHARGED, false);
   }

   public void addAdditionalSaveData(CompoundTag nbt) {
      super.addAdditionalSaveData(nbt);
      Optional<UUID> ownerID = this.getOwnerUUID();
      ownerID.ifPresent(id -> nbt.putUUID("OwnerUUID", id));
   }

   public void readAdditionalSaveData(CompoundTag nbt) {
      super.readAdditionalSaveData(nbt);
      if (nbt.contains("OwnerUUID")) {
         this.setOwnerUUID(nbt.getUUID("OwnerUUID"));
      }
   }

   @Override
   public LivingEntity getMaster() {
      return this.owner;
   }

   @Override
   public void setMaster(LivingEntity entity) {
      this.owner = entity;
      this.setOwnerUUID(this.owner.getUUID());
   }

   public void push(Entity entity) {
   }

   public boolean canCollideWith(Entity other) {
      return false;
   }

   public boolean isNoGravity() {
      return this.isRock() ? true : super.isNoGravity();
   }

   private void Transform() {
      this.setDeltaMovement(Vec3.ZERO);
      this.hurtMarked = true;
      this.setDiscardFriction(false);
      this.setRock(false);
      TRANSFORM.sendForEntity(this);
   }

   public void tick() {
      super.tick();
      Vec3 curPos = this.position();
      if (this.level().isClientSide) {
         if (!this.isRock()) {
            this.landedTimer++;
         }

         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         if (this.landedTimer < 1) {
            Vec3 towardsVec = JUtils.deltaPos(this);

            for (double i = 0.0; i < 6.0; i++) {
               double lerp = i / 6.0;
               this.level()
                  .addParticle(
                     this.isCharged() ? ParticleTypes.WITCH : ParticleTypes.COMPOSTER,
                     x + towardsVec.x * lerp,
                     y + towardsVec.y * lerp,
                     z + towardsVec.z * lerp,
                     towardsVec.x,
                     towardsVec.y,
                     towardsVec.z
                  );
            }
         } else if (this.landedTimer == 1) {
            for (int i = 0; i < 8; i++) {
               this.level()
                  .addParticle(
                     new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
                     x + (double)this.random.nextFloat() - 0.5,
                     y + (double)this.random.nextFloat() - 0.5,
                     z + (double)this.random.nextFloat() - 0.5,
                     0.0,
                     0.0,
                     0.0
                  );
            }
         }
      } else if (this.owner != null) {
         Set<Entity> filter = new HashSet<>();
         filter.add(this.owner);
         filter.add(this);
         if (this.owner.isVehicle()) {
            filter.addAll(this.owner.getPassengers());
         }

         DamageSource damageSource = this.level().damageSources().mobAttack(this.owner);
         if (!this.isRock()) {
            this.landedTimer++;
            if (this.landedTimer == 15) {
               if (this.jumpTarget != null) {
                  Vec3 eyePos = this.jumpTarget.position().add(0.0, (double)(this.jumpTarget.getBbHeight() / 2.0F), 0.0);
                  this.lookAt(Anchor.EYES, eyePos);
                  this.setDeltaMovement(this.getDeltaMovement().add(eyePos.subtract(this.position()).scale(0.33)));
               } else {
                  this.push(0.0, 0.65, 0.0);
               }

               this.hurtMarked = true;
               ATTACK.sendForEntity(this);
            }

            if (this.landedTimer == 20) {
               Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), this.position(), 1.5, filter);
               if (this.isCharged()) {
                  for (LivingEntity l : hurt) {
                     LivingEntity target = JUtils.getUserIfStand(l);
                     target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0, false, true));
                     Attacks.damageLogic(
                        this.level(),
                        target,
                        Vec3.ZERO,
                        15,
                        1,
                        false,
                        3.0F,
                        true,
                        7,
                        damageSource,
                        this.owner,
                        CommonHitPropertyComponent.HitAnimation.MID
                     );
                  }
               } else {
                  for (LivingEntity l : hurt) {
                     LivingEntity target = JUtils.getUserIfStand(l);
                     Attacks.damageLogic(
                        this.level(),
                        target,
                        Vec3.ZERO,
                        15,
                        1,
                        false,
                        3.0F,
                        true,
                        7,
                        damageSource,
                        this.owner,
                        CommonHitPropertyComponent.HitAnimation.MID
                     );
                  }
               }
            }
         } else {
            if (!this.getDeltaMovement().equals(this.initialVel)) {
               this.Transform();
            }

            Vec3 towardsVec = curPos.subtract(new Vec3(this.xo, this.yo, this.zo));
            List<LivingEntity> hurtAll = new ArrayList<>();

            for (double i = 0.0; i < 3.0; i++) {
               hurtAll.addAll(JUtils.generateHitbox(this.level(), curPos.add(towardsVec.scale(i / 3.0)), 0.5, filter));
            }

            hurtAll.removeIf(ex -> !JUtils.canDamage(damageSource, ex));
            if (!hurtAll.isEmpty()) {
               this.jumpTarget = hurtAll.get(0);

               for (LivingEntity l : hurtAll) {
                  LivingEntity target = JUtils.getUserIfStand(l);
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     this.getDeltaMovement(),
                     this.rockStun,
                     1,
                     false,
                     6.0F,
                     true,
                     10,
                     damageSource,
                     this.owner,
                     CommonHitPropertyComponent.HitAnimation.MID
                  );
               }

               this.Transform();
               JCraft.createParticle(
                  (ServerLevel)this.level(),
                  curPos.x + this.random.nextGaussian() * 0.25,
                  curPos.y + this.random.nextGaussian() * 0.25,
                  curPos.z + this.random.nextGaussian() * 0.25,
                  JParticleType.HIT_SPARK_1
               );
            }
         }

         if (this.tickCount > 30) {
            this.kill();
         }
      } else if (this.getOwnerUUID().isPresent()) {
         UUID searchID = this.getOwnerUUID().get();
         AABB box = AABB.ofSize(this.position(), 64.0, 64.0, 64.0);
         boolean found = false;

         for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class, box, EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
            if (e.getUUID().equals(searchID)) {
               this.setMaster(e);
               found = true;
               break;
            }
         }

         if (!found) {
            this.kill();
         }
      }
   }
}
