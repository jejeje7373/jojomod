package com.jojo.mod.mob;

import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class DioBossEntity extends Monster {
   private final ServerBossEvent bossEvent = new ServerBossEvent(this.getDisplayName(), BossBarColor.PURPLE, BossBarOverlay.NOTCHED_10);
   @Nullable
   private UUID standUuid;
   private int timeStopCooldown = 140;
   private int barrageTicksRemaining;
   private int barrageCooldown = 60;
   private int knifeCooldown = 50;
   private int comboCooldown = 10;
   private int tsKnifeVolleyDoneTick;
   private int comboStep;

   public DioBossEntity(EntityType<? extends Monster> var1, Level var2) {
      super(var1, var2);
      this.xpReward = 120;
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25, true));
      this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.9));
      this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 12.0F));
      this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
      this.targetSelector.addGoal(1, new HurtByTargetGoal(this, new Class[0]));
      this.targetSelector.addGoal(2, new NearestAttackableTargetGoal(this, Player.class, true));
      this.targetSelector.addGoal(3, new NearestAttackableTargetGoal(this, HumanStandUserEntity.class, true));
      this.targetSelector.addGoal(4, new NearestAttackableTargetGoal(this, IronGolem.class, true));
   }

   public void startSeenByPlayer(ServerPlayer var1) {
      super.startSeenByPlayer(var1);
      this.bossEvent.addPlayer(var1);
   }

   public void stopSeenByPlayer(ServerPlayer var1) {
      super.stopSeenByPlayer(var1);
      this.bossEvent.removePlayer(var1);
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
      if (this.timeStopCooldown > 0) {
         this.timeStopCooldown--;
      }

      if (this.barrageCooldown > 0) {
         this.barrageCooldown--;
      }

      if (this.knifeCooldown > 0) {
         this.knifeCooldown--;
      }

      if (this.comboCooldown > 0) {
         this.comboCooldown--;
      }

      LivingEntity var1 = this.getTarget();
      if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
         this.getLookControl().setLookAt(var1, 35.0F, 35.0F);
         TheWorldStandEntity var2 = this.ensureTheWorldSummoned();
         if (var2 != null) {
            double var3 = this.distanceToSqr(var1);
            if (this.level() instanceof ServerLevel var5
               && TheWorldTimeStopManager.isActive(var5)
               && this.getUUID().equals(TheWorldTimeStopManager.getOwner(var5))) {
               int var11 = TheWorldTimeStopManager.getRemainingTicks(var5);
               if (var11 == this.tsKnifeVolleyDoneTick) {
                  this.throwKnifeFan(var1, 5, true, var2);
               }

               if (var3 <= 16.0 && this.comboCooldown <= 0) {
                  this.comboCooldown = 14;
                  var2.setActionState(StandActionState.STRONG_ATTACK);
                  StandMobSupport.damageEntitiesInCone(this, 4.0, 8.0F, 0.35);
                  StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.THE_WORLD_STRONG_ATTACK.get(), 1.3F, 1.0F);
               }

               return;
            }

            if (this.timeStopCooldown <= 0 && var3 <= 400.0 && this.hasLineOfSight(var1)) {
               var2.setActionState(StandActionState.TIME_STOP_CAST);
               if (StandMobSupport.startMobTimeStop(this, var2, 70)) {
                  this.timeStopCooldown = 320;
                  this.tsKnifeVolleyDoneTick = 45;
                  this.barrageTicksRemaining = 0;
                  return;
               }
            }

            if (this.barrageTicksRemaining > 0) {
               this.barrageTicksRemaining--;
               boolean var9 = this.comboStep % 2 == 1;
               StandActionState var10 = var9 ? StandActionState.KICK_RUSH : StandActionState.PUNCH_RUSH;
               if (var2.getActionState() != var10) {
                  var2.setActionState(var10);
               }

               if (this.barrageTicksRemaining % 3 == 0) {
                  StandMobSupport.damageEntitiesInCone(this, 4.0, 3.2F, 0.14);
               }

               if (this.barrageTicksRemaining == 0) {
                  var2.setActionState(StandActionState.IDLE);
                  this.comboStep++;
               }
            } else if (var3 <= 18.0 && this.barrageCooldown <= 0) {
               this.barrageTicksRemaining = 32;
               this.barrageCooldown = 100;
               boolean var8 = this.comboStep % 2 == 1;
               var2.setActionState(var8 ? StandActionState.KICK_RUSH : StandActionState.PUNCH_RUSH);
               StandMobSupport.playSound(
                  this.level(), this, var8 ? (SoundEvent)ModSounds.THE_WORLD_KICK_RUSH.get() : (SoundEvent)ModSounds.THE_WORLD_PUNCH_RUSH.get(), 1.5F, 1.0F
               );
            } else if (var3 > 20.0 && var3 <= 484.0 && this.knifeCooldown <= 0 && this.hasLineOfSight(var1)) {
               this.knifeCooldown = 65;
               this.throwKnifeFan(var1, 3, false, var2);
            } else {
               if (var3 <= 15.0 && this.comboCooldown <= 0) {
                  this.comboCooldown = 14;
                  var2.requestBasicAttack();
                  this.swing(InteractionHand.MAIN_HAND, true);
                  SoundEvent[] var7 = new SoundEvent[]{
                     (SoundEvent)ModSounds.THE_WORLD_BASIC_ATTACK_1.get(),
                     (SoundEvent)ModSounds.THE_WORLD_BASIC_ATTACK_2.get(),
                     (SoundEvent)ModSounds.THE_WORLD_BASIC_ATTACK_3.get()
                  };
                  StandMobSupport.playSound(this.level(), this, var7[this.random.nextInt(var7.length)], 1.2F, 1.0F);
                  StandMobSupport.damageEntitiesInCone(this, 3.8, 7.5F, 0.45);
               }
            }
         }
      } else {
         this.barrageTicksRemaining = 0;
      }
   }

   private void throwKnifeFan(LivingEntity var1, int var2, boolean var3, AbstractStandEntity var4) {
      var4.setActionState(StandActionState.KNIFE_THROW);
      this.swing(InteractionHand.MAIN_HAND, true);
      Vec3 var5 = new Vec3(var1.getX() - this.getX(), var1.getY(0.5) - this.getEyeY(), var1.getZ() - this.getZ()).normalize();
      int var6 = var2 / 2;

      for (int var7 = -var6; var7 <= var6; var7++) {
         ThrownKnifeEntity var8 = new ThrownKnifeEntity(this.level(), this);
         var8.setCombatValues(4.5F, 6, true);
         double var9 = (double)var7 * 0.14;
         double var11 = Math.cos(var9);
         double var13 = Math.sin(var9);
         Vec3 var15 = new Vec3(var5.x * var11 - var5.z * var13, var5.y, var5.x * var13 + var5.z * var11).normalize();
         if (var3) {
            var8.configureCheckmateTimeStopMotion(var15);
         } else {
            var8.shoot(var15.x, var15.y, var15.z, 1.8F, 1.5F);
         }

         this.level().addFreshEntity(var8);
      }

      StandMobSupport.playSound(this.level(), this, (SoundEvent)ModSounds.THE_WORLD_TIME_STOP_KNIVES.get(), 1.4F, 1.0F);
   }

   @Nullable
   private TheWorldStandEntity ensureTheWorldSummoned() {
      if (this.level() instanceof ServerLevel var1) {
         if (this.standUuid != null && var1.getEntity(this.standUuid) instanceof TheWorldStandEntity var3 && var3.isAlive()) {
            return var3;
         } else {
            TheWorldStandEntity var5 = (TheWorldStandEntity)((EntityType)ModEntities.THE_WORLD_STAND.get()).create(var1);
            if (var5 == null) {
               return null;
            } else {
               var5.setPos(this.getX(), this.getY(), this.getZ());
               StandMobSupport.setMobOwner(var5, this);
               var5.setActionState(StandActionState.SUMMONING);
               var1.addFreshEntity(var5);
               this.standUuid = var5.getUUID();
               StandMobSupport.playSound(var1, this, (SoundEvent)ModSounds.THE_WORLD_SUMMON.get(), 1.5F, 1.0F);
               return var5;
            }
         }
      } else {
         return null;
      }
   }

   protected void dropCustomDeathLoot(DamageSource var1, int var2, boolean var3) {
      super.dropCustomDeathLoot(var1, var2, var3);
      int var4 = 3 + this.random.nextInt(4);

      for (int var5 = 0; var5 < var4; var5++) {
         this.spawnAtLocation((ItemLike)ModItems.THROWING_KNIFE.get());
      }

      if (this.random.nextInt(3) == 0) {
         this.spawnAtLocation((ItemLike)ModItems.STONE_MASK.get());
      }
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }
}
