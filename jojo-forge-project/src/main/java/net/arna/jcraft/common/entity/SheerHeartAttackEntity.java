package net.arna.jcraft.common.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.ai.goal.SHAAttackGoal;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JExplosionModifier;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class SheerHeartAttackEntity extends Mob implements IOwnable {
   private static final EntityDataAccessor<Optional<UUID>> OWNER_ID = SynchedEntityData.defineId(SheerHeartAttackEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private LivingEntity master;

   public SheerHeartAttackEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.SHEER_HEART_ATTACK.get(), world);
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   @Override
   public void setMaster(LivingEntity owner) {
      this.master = owner;
      this.setOwnerId(owner.getUUID());
   }

   @Nullable
   public UUID getOwnerId() {
      return (UUID)((Optional)this.entityData.get(OWNER_ID)).orElse(null);
   }

   private void setOwnerId(UUID id) {
      this.entityData.set(OWNER_ID, Optional.of(id));
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(OWNER_ID, Optional.empty());
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(1, new FloatGoal(this));
      this.goalSelector.addGoal(2, new SHAAttackGoal(this, 1.5));
      this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, LivingEntity.class, 32.0F));
      this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
      this.targetSelector.addGoal(6, new LeapAtTargetGoal(this, 0.2F));
   }

   protected void actuallyHurt(DamageSource source, float amount) {
      if (!source.is(DamageTypes.EXPLOSION)) {
         super.actuallyHurt(source, amount);
      }
   }

   public void addAdditionalSaveData(@NotNull CompoundTag nbt) {
      super.addAdditionalSaveData(nbt);
      UUID ownerId = this.getOwnerId();
      if (ownerId != null) {
         nbt.putUUID("Owner", ownerId);
      } else {
         nbt.remove("Owner");
      }
   }

   public void readAdditionalSaveData(@NotNull CompoundTag nbt) {
      super.readAdditionalSaveData(nbt);
      this.setOwnerId(nbt.getUUID("Owner"));
   }

   public boolean hurt(@NotNull DamageSource source, float amount) {
      if (this.master != null && amount < 256.0F) {
         this.master.hurt(source, amount / 4.0F);
      }

      return super.hurt(source, amount);
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         JCraft.getClientEntityHandler().sheerHeartAttackEntityTick(this);
      } else {
         if (this.master == null) {
            if (this.tickCount % 40 == 0) {
               UUID ownerId = this.getOwnerId();
               if (ownerId != null) {
                  ServerLevel serverWorld = (ServerLevel)this.level();
                  this.master = serverWorld.getServer().getPlayerList().getPlayer(ownerId);
               }
            }

            LivingEntity attacking = this.getLastHurtMob();
            if (attacking != null && this.canAttack(attacking)) {
               this.setTarget(attacking);
            }
         } else {
            if (this.tickCount % 19 == 0 && this.onGround() && this.getDeltaMovement().lengthSqr() > 0.005) {
               this.playSound((SoundEvent)JSoundRegistry.SHA_TREAD.get(), 0.5F, 1.0F);
            }

            if (this.tickCount > 300 || !this.master.isAlive()) {
               this.kill();
            }

            Vec3 pos = this.position();
            LivingEntity target = this.getTarget();
            if (target == null) {
               if (this.tickCount % 10 == 0) {
                  List<LivingEntity> toTrack = this.level()
                     .getEntitiesOfClass(
                        LivingEntity.class,
                        new AABB(pos.add(16.0, 16.0, 16.0), pos.add(-16.0, -16.0, -16.0)),
                        EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != this && e != this.master)
                     );
                  LivingEntity coldTarget = null;
                  LivingEntity hotTarget = null;

                  for (LivingEntity living : toTrack) {
                     if (this.canAttack(living) && (!living.isPassenger() || living.getVehicle() != this.master)) {
                        if (living.isOnFire()) {
                           this.setTarget(living);
                           coldTarget = null;
                           hotTarget = null;
                           break;
                        }

                        if (coldTarget == null || hotTarget == null) {
                           if (living.isInvertedHealAndHarm()) {
                              coldTarget = living;
                           } else {
                              hotTarget = living;
                           }
                        }
                     }
                  }

                  if (hotTarget != null) {
                     this.setTarget(hotTarget);
                  } else if (coldTarget != null) {
                     this.setTarget(coldTarget);
                  }
               }
            } else if (!this.canAttack(target)) {
               this.setTarget(null);
            }
         }
      }
   }

   public void explode() {
      boolean mayAlter = JUtils.mayAlter(this.level(), this.getMaster(), this.getOnPos(), null);
      boolean griefing = this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING);
      JUtils.explode(
         this.level(),
         this,
         this.getX(),
         this.getY(),
         this.getZ(),
         1.8F,
         JExplosionModifier.builder()
            .particle((SimpleParticleType)JParticleTypeRegistry.BOOM_1.get())
            .blockInteraction(griefing && mayAlter ? BlockInteraction.DESTROY : BlockInteraction.KEEP)
            .particleVelocity(Vec3.ZERO)
            .sound((SoundEvent)JSoundRegistry.SHA_EXPLODE.get())
            .noDamage()
            .build()
      );
      StandEntity<?, ?> masterStand = JUtils.getStand(this.master);
      DamageSource damageSource = masterStand != null ? JDamageSources.stand(masterStand) : this.level().damageSources().explosion(this.master, this);
      Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), this.position(), 4.0, Set.of(this, this.master));
      IntSet processed = new IntOpenHashSet(4);

      for (LivingEntity living : hurt) {
         LivingEntity target = JUtils.getUserIfStand(living);
         int id = target.getId();
         if (!processed.contains(id)) {
            Vec3 kbVec = target.getEyePosition().subtract(this.position()).normalize();
            Attacks.damageLogic(this.level(), target, kbVec, 2, 3, true, 15.0F, false, 4, damageSource, this.getMaster(), null, false);
            target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
            processed.add(id);
         }
      }
   }
}
