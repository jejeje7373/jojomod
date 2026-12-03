package com.jojo.mod.mob;

import com.jojo.mod.cinematic.RaceCinematicManager;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public class YefriEntity extends PathfinderMob {
   private static final EntityDataAccessor<Boolean> DATA_VIOLENT = SynchedEntityData.defineId(YefriEntity.class, EntityDataSerializers.BOOLEAN);
   private final ServerBossEvent bossEvent = new ServerBossEvent(
      Component.literal("Yefri — Soft & Wet"), BossBarColor.BLUE, BossBarOverlay.NOTCHED_10
   );
   private int violentTicks = 0;

   public YefriEntity(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      this.xpReward = 90;
      this.bossEvent.setVisible(false);
      YefriSupport.onInit(this, var2);
   }

   public void startSeenByPlayer(ServerPlayer var1) {
      super.startSeenByPlayer(var1);
      this.bossEvent.addPlayer(var1);
   }

   public void stopSeenByPlayer(ServerPlayer var1) {
      super.stopSeenByPlayer(var1);
      this.bossEvent.removePlayer(var1);
   }

   public void setCustomName(@Nullable Component var1) {
      super.setCustomName(var1);
      if (var1 != null) {
         this.bossEvent.setName(var1);
      }
   }

   public void setBossBarVisible(boolean visible) {
      this.bossEvent.setVisible(visible);
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }

   public boolean hurt(DamageSource var1, float var2) {
      boolean var3 = super.hurt(var1, var2);
      if (var3 && !this.level().isClientSide() && !RaceCinematicManager.isCinematicActor(this)) {
         if (var1.getEntity() instanceof LivingEntity attacker && YefriSupport.isValidViolentTarget(this, attacker)) {
            this.setViolent(true);
            if (this.violentTicks < 2400) {
               this.violentTicks = 2400;
            }
            this.setTarget(attacker);
         }
      }
      return var3;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DATA_VIOLENT, false);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
      this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.85));
      this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
      this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
      this.targetSelector.addGoal(1, new HurtByTargetGoal(this, new Class[0]));
      this.targetSelector
         .addGoal(
            2,
            new NearestAttackableTargetGoal<>(
               this, Player.class, 10, true, false, var1 -> this.isViolent() && YefriSupport.isValidViolentTarget(this, var1) && this.distanceToSqr(var1) <= 576.0
            )
         );
      this.targetSelector
         .addGoal(
            3,
            new NearestAttackableTargetGoal<>(
               this, Mob.class, 10, true, false, var1 -> this.isViolent() && YefriSupport.isValidViolentTarget(this, var1) && this.distanceToSqr(var1) <= 576.0
            )
         );
   }

   public boolean isViolent() {
      return (Boolean)this.entityData.get(DATA_VIOLENT);
   }

   public void setViolent(boolean var1) {
      this.entityData.set(DATA_VIOLENT, var1);
   }

   public int getViolentTicks() {
      return this.violentTicks;
   }

   public void setViolentTicks(int var1) {
      this.violentTicks = var1;
   }

   public void assignSoftAndWet() {
      YefriSupport.assignSoftAndWet(this);
   }

   public void onGivenBeer(Player var1, ItemStack var2) {
      YefriSupport.onGivenBeer(this, var1, var2);
   }

   @Nullable
   public SpawnGroupData finalizeSpawn(
      ServerLevelAccessor var1, DifficultyInstance var2, MobSpawnType var3, @Nullable SpawnGroupData var4, @Nullable CompoundTag var5
   ) {
      SpawnGroupData var6 = super.finalizeSpawn(var1, var2, var3, var4, var5);
      this.assignSoftAndWet();
      return var6;
   }

   public void addAdditionalSaveData(CompoundTag var1) {
      super.addAdditionalSaveData(var1);
      var1.putBoolean("Violent", this.isViolent());
      var1.putInt("ViolentTicks", this.violentTicks);
   }

   public void readAdditionalSaveData(CompoundTag var1) {
      super.readAdditionalSaveData(var1);
      if (var1.contains("Violent")) {
         this.setViolent(var1.getBoolean("Violent"));
      }

      if (var1.contains("ViolentTicks")) {
         this.violentTicks = var1.getInt("ViolentTicks");
      }
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
      this.bossEvent.setVisible(
         this.isAlive() && !RaceCinematicManager.isCinematicActor(this) && (this.isViolent() || this.getTarget() != null)
      );
      YefriSupport.tickServerAi(this);
   }

   public InteractionResult mobInteract(Player var1, InteractionHand var2) {
      return YefriSupport.onInteract(this, var1, var2);
   }
}
