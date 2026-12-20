package com.jojo.mod.mob;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.SmartNpcBrainFactory;
import java.util.List;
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
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.tslat.smartbrainlib.api.SmartBrainOwner;
import net.tslat.smartbrainlib.api.core.BrainActivityGroup;
import net.tslat.smartbrainlib.api.core.SmartBrainProvider;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

public class YefriEntity extends AbstractSmartNpcEntity implements SmartBrainOwner<YefriEntity> {
   private static final EntityDataAccessor<Boolean> DATA_VIOLENT = SynchedEntityData.defineId(YefriEntity.class, EntityDataSerializers.BOOLEAN);
   private final ServerBossEvent bossEvent = new ServerBossEvent(
      Component.literal("Yefri — Soft & Wet"), BossBarColor.BLUE, BossBarOverlay.NOTCHED_10
   );
   private int violentTicks = 0;
   @Nullable
   public java.util.UUID allyUuid;
   public boolean allyFollowing;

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
         if (var1.getEntity() instanceof Player attackerPlayer && !attackerPlayer.isCreative() && !attackerPlayer.isSpectator()) {
            this.modifyReputation(attackerPlayer.getUUID(), -20);
         }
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

   @Override
   protected void registerGoals() {
      // AI is managed by SmartBrainLib (BrainActivityGroup + ExtendedSensor + ExtendedBehaviour).
   }

   @Override
   protected Brain.Provider<?> brainProvider() {
      return new SmartBrainProvider<>(this);
   }

   @Override
   public List<? extends ExtendedSensor<? extends YefriEntity>> getSensors() {
      return SmartNpcBrainFactory.createDefaultSensors();
   }

   @Override
   public BrainActivityGroup<? extends YefriEntity> getCoreTasks() {
      return SmartNpcBrainFactory.createCoreTasks();
   }

   @Override
   public BrainActivityGroup<? extends YefriEntity> getIdleTasks() {
      return SmartNpcBrainFactory.createIdleTasks(this::isValidSmartTarget, YefriEntity::isSmartAlly, 0.85F);
   }

   @Override
   public BrainActivityGroup<? extends YefriEntity> getFightTasks() {
      return SmartNpcBrainFactory.createFightTasks(YefriEntity::shouldInvalidateSmartTarget, 1.20F);
   }

   @Override
   public NpcIdentity getNpcIdentity() {
      return NpcIdentity.YEFRI;
   }

   @Override
   public String getNpcSpeakerName() {
      return "Yefri";
   }

   @Override
   public boolean isHostileToPlayers() {
      return this.isViolent();
   }

   @Override
   public boolean isBusyWithCompanion() {
      return !this.isViolent() && this.allyUuid != null && this.allyFollowing;
   }

   private boolean isValidSmartTarget(LivingEntity target) {
      if (!YefriSupport.isValidViolentTarget(this, target) || this.distanceToSqr(target) > 576.0) {
         return false;
      }
      if (this.isViolent()) {
         return true;
      }
      if (this.allyUuid != null && this.allyUuid.equals(target.getUUID())) {
         return false;
      }
      LivingEntity lastAttacker = BrainUtils.getLastAttacker(this);
      if (lastAttacker == target || this.getLastHurtByMob() == target) {
         return true;
      }
      if (this.allyUuid != null) {
         Player ally = this.level().getPlayerByUUID(this.allyUuid);
         if (ally != null && ally.isAlive()) {
            if (ally.getLastHurtByMob() == target || (target instanceof Mob mob && mob.getTarget() == ally)) {
               return true;
            }
         }
      }
      return target instanceof HabitantEntity hab && hab.isSecretEnemy() && hab.isBetrayed();
   }

   private static boolean isSmartAlly(YefriEntity self, LivingEntity other) {
      if (other == null) {
         return false;
      }
      if (other instanceof YefriEntity) {
         return true;
      }
      if (self.isViolent()) {
         return false;
      }
      if (self.allyUuid != null && self.allyUuid.equals(other.getUUID())) {
         return true;
      }
      return other instanceof FukoEntity
         || (other instanceof HabitantEntity h && (!h.isSecretEnemy() || !h.isBetrayed()))
         || other instanceof StevenSteelEntity
         || other instanceof GyroZeppeliEntity;
   }

   private static boolean shouldInvalidateSmartTarget(YefriEntity self, LivingEntity target) {
      if (target == null || !target.isAlive() || self.isCinematicFrozen() || !YefriSupport.isValidViolentTarget(self, target)) {
         return true;
      }
      if (!self.isViolent() && self.allyUuid != null && self.allyUuid.equals(target.getUUID())) {
         return true;
      }
      return self.distanceToSqr(target) > 1024.0;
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
      if (this.allyUuid != null) {
         var1.putUUID("AllyUuid", this.allyUuid);
      }
      var1.putBoolean("AllyFollowing", this.allyFollowing);
   }

   public void readAdditionalSaveData(CompoundTag var1) {
      super.readAdditionalSaveData(var1);
      if (var1.contains("Violent")) {
         this.setViolent(var1.getBoolean("Violent"));
      }

      if (var1.contains("ViolentTicks")) {
         this.violentTicks = var1.getInt("ViolentTicks");
      }

      if (var1.hasUUID("AllyUuid")) {
         this.allyUuid = var1.getUUID("AllyUuid");
      }
      if (var1.contains("AllyFollowing")) {
         this.allyFollowing = var1.getBoolean("AllyFollowing");
      }
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      this.tickSharedSmartTimers();
      this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
      this.bossEvent.setVisible(
         this.isAlive() && !RaceCinematicManager.isCinematicActor(this) && (this.isViolent() || this.getTarget() != null)
      );
      YefriSupport.tickServerAi(this);
      if (!this.isCinematicFrozen()) {
         this.tickBrain(this);
         this.syncBrainAttackTarget();
      }
   }

   public InteractionResult mobInteract(Player var1, InteractionHand var2) {
      return YefriSupport.onInteract(this, var1, var2);
   }
}
