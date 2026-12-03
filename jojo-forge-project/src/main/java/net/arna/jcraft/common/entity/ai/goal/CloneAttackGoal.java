package net.arna.jcraft.common.entity.ai.goal;

import java.util.EnumSet;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;

public class CloneAttackGoal extends Goal {
   private final PlayerCloneEntity clone;
   private final LookControl cloneLookControl;
   private final PathNavigation cloneNavigation;
   private LivingEntity target;
   private final double speed;
   private long lastUpdateTime;

   public CloneAttackGoal(PlayerCloneEntity mob, double speed) {
      this.clone = mob;
      this.cloneLookControl = mob.getLookControl();
      this.cloneNavigation = mob.getNavigation();
      this.speed = speed;
      this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
   }

   public boolean canUse() {
      long l = this.clone.level().getGameTime();
      if (l - this.lastUpdateTime < 10L) {
         return false;
      } else {
         this.lastUpdateTime = l;
         this.target = this.clone.getTarget();
         if (this.target == null) {
            return false;
         } else if (!this.target.isAlive()) {
            return false;
         } else {
            Path path = this.cloneNavigation.createPath(this.target, 0);
            return path != null ? true : this.getSquaredMaxAttackDistance(this.target) >= this.clone.distanceToSqr(this.target);
         }
      }
   }

   public boolean canContinueToUse() {
      if (this.target == null) {
         return false;
      } else if (this.target.isAlive() && !this.target.isRemoved()) {
         if (this.clone.distanceToSqr(this.target) > 1024.0) {
            return false;
         } else {
            return this.target == this.clone.getMaster() ? false : !this.cloneNavigation.isDone() || this.canUse();
         }
      } else {
         return false;
      }
   }

   public void start() {
      this.clone.setAggressive(true);
   }

   public void stop() {
      this.target = null;
      this.clone.setTarget(null);
      this.clone.setAggressive(false);
      this.cloneNavigation.stop();
   }

   public boolean requiresUpdateEveryTick() {
      return true;
   }

   public void tick() {
      if (this.target != null) {
         this.cloneNavigation.moveTo(this.target, this.speed);
         this.cloneLookControl.setLookAt(this.target, 30.0F, 30.0F);
         double d = this.getSquaredMaxAttackDistance(this.target);
         if (this.target.distanceToSqr(this.clone) <= d && this.clone.getCooldown() <= 0) {
            this.clone.startCooldown();
            this.clone.swing(InteractionHand.MAIN_HAND);
            this.clone.doHurtTarget(this.target);
         }
      }
   }

   private double getSquaredMaxAttackDistance(LivingEntity entity) {
      return (double)(1.44F + entity.getBbWidth());
   }
}
