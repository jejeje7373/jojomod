package net.arna.jcraft.common.entity.ai.goal;

import java.util.EnumSet;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;

public class StunningMeleeAttackGoal extends Goal {
   protected final PathfinderMob mob;
   private final double speed;
   private final boolean pauseWhenMobIdle;
   private final int stunT;
   private Path path;
   private double targetX;
   private double targetY;
   private double targetZ;
   private int updateCountdownTicks;
   private int cooldown;
   private long lastUpdateTime;

   public StunningMeleeAttackGoal(PathfinderMob mob, double speed, boolean pauseWhenMobIdle, int stunT) {
      this.mob = mob;
      this.speed = speed;
      this.pauseWhenMobIdle = pauseWhenMobIdle;
      this.stunT = stunT;
      this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
   }

   public boolean canUse() {
      long l = this.mob.level().getGameTime();
      if (l - this.lastUpdateTime < 20L) {
         return false;
      } else {
         this.lastUpdateTime = l;
         LivingEntity livingEntity = this.mob.getTarget();
         if (livingEntity == null) {
            return false;
         } else if (!livingEntity.isAlive()) {
            return false;
         } else {
            this.path = this.mob.getNavigation().createPath(livingEntity, 0);
            return this.path != null
               ? true
               : this.getSquaredMaxAttackDistance(livingEntity) >= this.mob.distanceToSqr(livingEntity.getX(), livingEntity.getY(), livingEntity.getZ());
         }
      }
   }

   public boolean canContinueToUse() {
      LivingEntity livingEntity = this.mob.getTarget();
      if (livingEntity == null) {
         return false;
      } else if (!livingEntity.isAlive()) {
         return false;
      } else if (!this.pauseWhenMobIdle) {
         return !this.mob.getNavigation().isDone();
      } else {
         return !this.mob.isWithinRestriction(livingEntity.blockPosition())
            ? false
            : !(livingEntity instanceof Player) || !livingEntity.isSpectator() && !((Player)livingEntity).isCreative();
      }
   }

   public void start() {
      this.mob.getNavigation().moveTo(this.path, this.speed);
      this.mob.setAggressive(true);
      this.updateCountdownTicks = 0;
      this.cooldown = 0;
   }

   public void stop() {
      LivingEntity livingEntity = this.mob.getTarget();
      if (!EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(livingEntity)) {
         this.mob.setTarget(null);
      }

      this.mob.setAggressive(false);
      this.mob.getNavigation().stop();
   }

   public boolean requiresUpdateEveryTick() {
      return true;
   }

   public void tick() {
      LivingEntity target = this.mob.getTarget();
      if (target != null) {
         this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
         double d = this.mob.distanceToSqr(target.getX(), target.getY(), target.getZ());
         this.updateCountdownTicks = Math.max(this.updateCountdownTicks - 1, 0);
         if ((this.pauseWhenMobIdle || this.mob.getSensing().hasLineOfSight(target))
            && this.updateCountdownTicks <= 0
            && (
               this.targetX == 0.0 && this.targetY == 0.0 && this.targetZ == 0.0
                  || target.distanceToSqr(this.targetX, this.targetY, this.targetZ) >= 1.0
                  || this.mob.getRandom().nextFloat() < 0.05F
            )) {
            this.targetX = target.getX();
            this.targetY = target.getY();
            this.targetZ = target.getZ();
            this.updateCountdownTicks = 4 + this.mob.getRandom().nextInt(7) + (d > 256.0 ? (d > 1024.0 ? 10 : 5) : 0);
            if (!this.mob.getNavigation().moveTo(target, this.speed)) {
               this.updateCountdownTicks += 15;
            }

            this.updateCountdownTicks = this.adjustedTickDelay(this.updateCountdownTicks);
         }

         this.cooldown = Math.max(this.cooldown - 1, 0);
         this.attack(target, d);
      }
   }

   protected void attack(LivingEntity target, double squaredDistance) {
      double d = this.getSquaredMaxAttackDistance(target);
      if (squaredDistance <= d && this.cooldown <= 0) {
         this.resetCooldown();
         this.mob.swing(InteractionHand.MAIN_HAND);
         if (this.mob.doHurtTarget(target)) {
            target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.DAZED.get(), this.stunT, 1, true, false));
         }
      }
   }

   protected void resetCooldown() {
      this.cooldown = this.adjustedTickDelay(20);
   }

   protected boolean isCooledDown() {
      return this.cooldown <= 0;
   }

   protected int getCooldown() {
      return this.cooldown;
   }

   protected int getMaxCooldown() {
      return this.adjustedTickDelay(20);
   }

   protected double getSquaredMaxAttackDistance(LivingEntity entity) {
      return (double)(this.mob.getBbWidth() * 2.0F * this.mob.getBbWidth() * 2.0F + entity.getBbWidth());
   }
}
