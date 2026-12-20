package com.jojo.mod.mob;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.SmartNpcBrainFactory;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.tslat.smartbrainlib.api.SmartBrainOwner;
import net.tslat.smartbrainlib.api.core.BrainActivityGroup;
import net.tslat.smartbrainlib.api.core.SmartBrainProvider;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

public class FukoEntity extends AbstractSmartNpcEntity implements SmartBrainOwner<FukoEntity> {
   public static final int SKIN_COUNT = 6;
   public static final int STAND_THE_WORLD = 0;
   public static final int STAND_TUSK = 1;
   public static final int STAND_JCRAFT = 2;
   private static final EntityDataAccessor<Integer> SKIN_VARIANT = SynchedEntityData.defineId(FukoEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> STAND_TYPE = SynchedEntityData.defineId(FukoEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> TUSK_ACT = SynchedEntityData.defineId(FukoEntity.class, EntityDataSerializers.INT);
   @Nullable
   private UUID standUuid;
   public boolean standAssigned;
   public boolean sbrHunter;
   private int barrageTicksRemaining;
   private int barrageCooldown;
   private int rangedCooldown;
   private int comboCooldown;
   public int dismissDelayTicks;
   public UUID allyUuid;
   public boolean allyFollowing;
   public int healCooldown;

   public FukoEntity(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      if (!var2.isClientSide()) {
         this.setSkinVariant(this.random.nextInt(6));
         int[] var3 = new int[]{1, 2, 3, 4};
         this.setTuskAct(var3[this.random.nextInt(var3.length)]);
      }

      FukoSupport.onInit(this, var2);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SKIN_VARIANT, 0);
      this.entityData.define(STAND_TYPE, 0);
      this.entityData.define(TUSK_ACT, 1);
   }

   @Override
   protected void registerGoals() {
      // AI is managed by SmartBrainLib (BrainActivityGroup + ExtendedSensor + ExtendedBehaviour).
   }

   @Override
   protected Brain.Provider<?> brainProvider() {
      return new SmartBrainProvider<>(this);
   }

   @Override
   public List<? extends ExtendedSensor<? extends FukoEntity>> getSensors() {
      return SmartNpcBrainFactory.createDefaultSensors();
   }

   @Override
   public BrainActivityGroup<? extends FukoEntity> getCoreTasks() {
      return SmartNpcBrainFactory.createCoreTasks();
   }

   @Override
   public BrainActivityGroup<? extends FukoEntity> getIdleTasks() {
      return SmartNpcBrainFactory.createIdleTasks(this::isValidSmartTarget, FukoEntity::isSmartAlly, 0.85F);
   }

   @Override
   public BrainActivityGroup<? extends FukoEntity> getFightTasks() {
      return SmartNpcBrainFactory.createFightTasks(FukoEntity::shouldInvalidateSmartTarget, 1.15F);
   }

   @Override
   public NpcIdentity getNpcIdentity() {
      return NpcIdentity.FUKO;
   }

   @Override
   public String getNpcSpeakerName() {
      return "Fuko";
   }

   @Override
   public boolean isBusyWithCompanion() {
      return this.allyUuid != null && this.allyFollowing;
   }

   @Override
   public boolean hurt(DamageSource source, float amount) {
      boolean ok = super.hurt(source, amount);
      if (ok && !this.level().isClientSide() && !this.isCinematicFrozen()) {
         if (source.getEntity() instanceof Player p && !p.isCreative() && !p.isSpectator()) {
            this.modifyReputation(p.getUUID(), -25);
         }
      }
      return ok;
   }

   private boolean isValidSmartTarget(LivingEntity target) {
      if (!FukoSupport.isValidEnemyTarget(this, target) || this.distanceToSqr(target) > 576.0) {
         return false;
      }
      if (target instanceof DioBossEntity) {
         return true;
      }
      if (target instanceof Mob m && FukoSupport.isProactiveEnemy(this, m)) {
         return true;
      }
      LivingEntity lastAttacker = BrainUtils.getLastAttacker(this);
      if (lastAttacker == target || this.getLastHurtByMob() == target) {
         return true;
      }
      if (this.allyUuid != null) {
         Player ally = this.level().getPlayerByUUID(this.allyUuid);
         if (ally != null && ally.isAlive()) {
            return ally.getLastHurtByMob() == target
               || ally.getLastHurtMob() == target
               || (target instanceof Mob mob && mob.getTarget() == ally);
         }
      }
      return false;
   }

   private static boolean isSmartAlly(FukoEntity self, LivingEntity other) {
      if (other == null) {
         return false;
      }
      if (other instanceof YefriEntity y && !y.isViolent()) {
         return true;
      }
      return !FukoSupport.isValidEnemyTarget(self, other);
   }

   private static boolean shouldInvalidateSmartTarget(FukoEntity self, LivingEntity target) {
      if (target == null || !target.isAlive() || self.isCinematicFrozen() || !FukoSupport.isValidEnemyTarget(self, target)) {
         return true;
      }
      return self.distanceToSqr(target) > 1024.0;
   }

   public void setSbrHunter(boolean var1) {
      this.sbrHunter = var1;
   }

   public boolean isSbrHunter() {
      return this.sbrHunter;
   }

   public int getSkinVariant() {
      return (Integer)this.entityData.get(SKIN_VARIANT);
   }

   public void setSkinVariant(int var1) {
      int var2 = Math.floorMod(var1, 6);
      this.entityData.set(SKIN_VARIANT, var2);
   }

   public int getStandType() {
      return (Integer)this.entityData.get(STAND_TYPE);
   }

   public void setStandType(int var1) {
      int var2 = var1 != 1 && var1 != 2 ? 0 : var1;
      this.entityData.set(STAND_TYPE, var2);
   }

   public int getTuskAct() {
      return (Integer)this.entityData.get(TUSK_ACT);
   }

   public void setTuskAct(int var1) {
      this.entityData.set(TUSK_ACT, Math.max(1, Math.min(4, var1)));
   }

   public void assignRandomStand() {
      FukoSupport.assignGoldExperience(this);
   }

   private static List getAvailableJCraftStands() {
      return FukoSupport.getGoldExperienceOnlyList();
   }

   private void assignJCraftStand(StandType var1) {
      this.setStandType(2);
      int var2 = 1;

      try {
         StandData var3 = var1.getData();
         if (var3 != null && var3.getInfo() != null) {
            var2 = Math.max(1, var3.getInfo().getSkinCount());
         }
      } catch (Throwable var5) {
      }

      int var6 = this.random.nextInt(var2);
      CommonStandComponent var4 = JComponentPlatformUtils.getStandComponent(this);
      var4.setTypeAndSkin(var1, var6, true);
      if (!this.level().isClientSide() && !JEnemies.contains(this)) {
         JEnemies.add(this);
      }
   }

   private void clearJCraftStand() {
      try {
         CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(this);
         if (!StandTypeUtil.isNone(var1.getType())) {
            var1.setTypeAndSkin((StandType)JStandTypeRegistry.NONE.get(), 0, false);
         }

         StandEntity var2 = JUtils.getStand(this);
         if (var2 != null) {
            var2.desummon();
         }
      } catch (Throwable var3) {
      }
   }

   @Nullable
   public SpawnGroupData finalizeSpawn(
      ServerLevelAccessor var1, DifficultyInstance var2, MobSpawnType var3, @Nullable SpawnGroupData var4, @Nullable CompoundTag var5
   ) {
      SpawnGroupData var6 = super.finalizeSpawn(var1, var2, var3, var4, var5);
      this.setSkinVariant(this.random.nextInt(6));
      if (var5 != null && var5.contains("StandType")) {
         this.standAssigned = true;
      } else {
         this.assignRandomStand();
      }

      return var6;
   }

   public void addAdditionalSaveData(CompoundTag var1) {
      super.addAdditionalSaveData(var1);
      var1.putInt("SkinVariant", this.getSkinVariant());
      var1.putInt("StandType", this.getStandType());
      var1.putInt("TuskAct", this.getTuskAct());
      var1.putBoolean("StandAssigned", this.standAssigned);
      FukoSupport.saveAllyData(this, var1);
   }

   public void readAdditionalSaveData(CompoundTag var1) {
      super.readAdditionalSaveData(var1);
      if (var1.contains("SkinVariant")) {
         this.setSkinVariant(var1.getInt("SkinVariant"));
      }

      if (var1.contains("StandType")) {
         this.setStandType(var1.getInt("StandType"));
         this.standAssigned = !var1.contains("StandAssigned") || var1.getBoolean("StandAssigned");
      }

      if (var1.contains("TuskAct")) {
         this.setTuskAct(var1.getInt("TuskAct"));
      }

      FukoSupport.loadAllyData(this, var1);
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      this.tickSharedSmartTimers();
      FukoSupport.tickAllyAi(this);
      if (!this.isCinematicFrozen()) {
         this.tickBrain(this);
         this.syncBrainAttackTarget();
      }
      if (!this.standAssigned) {
         this.assignRandomStand();
      }

      if (this.barrageCooldown > 0) {
         this.barrageCooldown--;
      }

      if (this.rangedCooldown > 0) {
         this.rangedCooldown--;
      }

      if (this.comboCooldown > 0) {
         this.comboCooldown--;
      }

      if (this.getStandType() == 2) {
         this.tickJCraftStandAi();
      } else {
         LivingEntity var1 = this.getTarget();
         if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
            this.dismissDelayTicks = 120;
            this.getLookControl().setLookAt(var1, 30.0F, 30.0F);
            AbstractStandEntity var2 = this.ensureStandSummoned();
            if (var2 != null) {
               double var3 = this.distanceToSqr(var1);
               if (this.barrageTicksRemaining > 0) {
                  this.barrageTicksRemaining--;
                  if (var2.getActionState() != StandActionState.PUNCH_RUSH) {
                     var2.setActionState(StandActionState.PUNCH_RUSH);
                  }

                  if (this.barrageTicksRemaining % 3 == 0) {
                     StandMobSupport.damageEntitiesInCone(this, 3.6, 2.5F, 0.12);
                  }

                  if (this.barrageTicksRemaining == 0) {
                     var2.setActionState(StandActionState.IDLE);
                  }
               } else {
                  if (this.getStandType() == 1) {
                     this.tickTuskCombat(var1, var3, var2);
                  } else {
                     this.tickTheWorldCombat(var1, var3, var2);
                  }
               }
            }
         } else {
            this.barrageTicksRemaining = 0;
            if (this.dismissDelayTicks > 0) {
               this.dismissDelayTicks--;
            } else {
               this.dismissStand();
            }
         }
      }
   }

   private void tickJCraftStandAi() {
      this.dismissCustomStandOnly();
      CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(this);
      if (StandTypeUtil.isNone(var1.getType())) {
         List var2 = getAvailableJCraftStands();
         if (var2.isEmpty()) {
            this.setStandType(0);
            return;
         }

         this.assignJCraftStand((StandType)var2.get(this.random.nextInt(var2.size())));
      } else if (!JEnemies.contains(this)) {
         JEnemies.add(this);
      }

      LivingEntity var4 = this.getTarget();
      if (var4 != null && var4.isAlive() && !var4.isRemoved()) {
         this.dismissDelayTicks = 120;
         this.getLookControl().setLookAt(var4, 30.0F, 30.0F);
      } else {
         if (this.dismissDelayTicks > 0) {
            this.dismissDelayTicks--;
         } else {
            StandEntity var3 = JUtils.getStand(this);
            if (var3 != null) {
               var3.desummon();
            }
         }
      }
   }

   private void tickTheWorldCombat(LivingEntity var1, double var2, AbstractStandEntity var4) {
      if (var2 <= 14.0 && this.barrageCooldown <= 0 && this.random.nextInt(10) == 0) {
         this.barrageTicksRemaining = 24;
         this.barrageCooldown = 110;
         var4.setActionState(StandActionState.PUNCH_RUSH);
         StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.THE_WORLD_PUNCH_RUSH.get(), 1.2F, 1.0F);
      } else {
         if (var2 <= 12.25 && this.comboCooldown <= 0) {
            this.comboCooldown = 16;
            var4.requestBasicAttack();
            this.swing(InteractionHand.MAIN_HAND, true);
            StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.THE_WORLD_BASIC_ATTACK_1.get(), 1.0F, 1.0F);
            StandMobSupport.damageEntitiesInCone(this, 3.3, 5.0F, 0.35);
         }
      }
   }

   private void tickTuskCombat(LivingEntity var1, double var2, AbstractStandEntity var4) {
      if (var2 > 9.0 && var2 <= 324.0 && this.rangedCooldown <= 0 && this.hasLineOfSight(var1)) {
         this.rangedCooldown = 26;
         TuskNailProjectile var5 = new TuskNailProjectile(this.level(), this);
         var5.setVisualStyle(this.getTuskAct());
         var5.setGuidedTarget(var1);
         double var6 = var1.getX() - this.getX();
         double var8 = var1.getY(0.5) - var5.getY();
         double var10 = var1.getZ() - this.getZ();
         var5.shoot(var6, var8, var10, 1.6F, 3.0F);
         this.level().addFreshEntity(var5);
         this.swing(InteractionHand.MAIN_HAND, true);
         var4.requestBasicAttack();
         StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.TUSK_NAIL_SHOT.get(), 1.1F, 1.0F);
      } else {
         if (var2 <= 12.25 && this.barrageCooldown <= 0 && this.getTuskAct() == 4 && this.random.nextInt(12) == 0) {
            this.barrageTicksRemaining = 22;
            this.barrageCooldown = 120;
            var4.setActionState(StandActionState.PUNCH_RUSH);
            StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.TUSK_ORA.get(), 1.2F, 1.0F);
         } else if (var2 <= 11.0 && this.comboCooldown <= 0) {
            this.comboCooldown = 18;
            var4.requestBasicAttack();
            this.swing(InteractionHand.MAIN_HAND, true);
            StandMobSupport.damageEntitiesInCone(this, 3.1, 4.5F, 0.3);
         }
      }
   }

   @Nullable
   private AbstractStandEntity ensureStandSummoned() {
      if (this.level() instanceof ServerLevel var1) {
         if (this.standUuid != null && var1.getEntity(this.standUuid) instanceof AbstractStandEntity var3 && var3.isAlive()) {
            return var3;
         } else {
            Object var5;
            if (this.getStandType() == 1) {
               TuskStandEntity var6 = (TuskStandEntity)((EntityType)ModEntities.TUSK_STAND.get()).create(var1);
               if (var6 == null) {
                  return null;
               }

               var6.setActImmediately(this.getTuskAct());
               var5 = var6;
            } else {
               TheWorldStandEntity var7 = (TheWorldStandEntity)((EntityType)ModEntities.THE_WORLD_STAND.get()).create(var1);
               if (var7 == null) {
                  return null;
               }

               var5 = var7;
            }

            ((AbstractStandEntity)var5).setPos(this.getX(), this.getY(), this.getZ());
            StandMobSupport.setMobOwner((AbstractStandEntity)var5, this);
            ((AbstractStandEntity)var5).setActionState(StandActionState.SUMMONING);
            var1.addFreshEntity((Entity)var5);
            this.standUuid = ((AbstractStandEntity)var5).getUUID();
            StandMobSupport.playSound(
               var1, this, this.getStandType() == 1 ? (SoundEvent)ModSounds.TUSK_SUMMON.get() : (SoundEvent)ModSounds.THE_WORLD_SUMMON.get(), 1.1F, 1.0F
            );
            return (AbstractStandEntity)var5;
         }
      } else {
         return null;
      }
   }

   private void dismissCustomStandOnly() {
      if (this.level() instanceof ServerLevel var1 && this.standUuid != null) {
         Entity var3 = var1.getEntity(this.standUuid);
         if (var3 != null) {
            var3.discard();
         }

         this.standUuid = null;
         return;
      }
   }

   private void dismissStand() {
      this.dismissCustomStandOnly();

      try {
         StandEntity var1 = JUtils.getStand(this);
         if (var1 != null) {
            var1.desummon();
         }
      } catch (Throwable var2) {
      }
   }

   protected void dropCustomDeathLoot(DamageSource var1, int var2, boolean var3) {
      super.dropCustomDeathLoot(var1, var2, var3);
      if (this.random.nextInt(4) == 0) {
         this.spawnAtLocation((ItemLike)ModItems.HERBAL_TEA.get());
      }
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }

   protected InteractionResult mobInteract(Player var1, InteractionHand var2) {
      return FukoSupport.onInteract(this, var1, var2);
   }

   public void setTarget(LivingEntity var1) {
      LivingEntity var2 = FukoSupport.resolveTarget(this, var1);
      if (var1 != null && var2 != null) {
         super.setTarget(var2);
      } else {
         if (var1 == null) {
            super.setTarget(null);
         }
      }
   }
}
