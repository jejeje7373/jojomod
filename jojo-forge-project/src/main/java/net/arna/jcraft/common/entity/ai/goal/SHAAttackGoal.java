package net.arna.jcraft.common.entity.ai.goal;

import java.util.EnumSet;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;

public class SHAAttackGoal extends Goal {
   private final SheerHeartAttackEntity sha;
   private final LookControl shaLookControl;
   private final PathNavigation shaNavigation;
   private final double speed;
   private int cooldown;
   private LivingEntity target;

   public SHAAttackGoal(SheerHeartAttackEntity mob, double speed) {
      this.sha = mob;
      this.shaLookControl = this.sha.getLookControl();
      this.shaNavigation = this.sha.getNavigation();
      this.speed = speed;
      this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
   }

   public boolean canUse() {
      this.target = this.sha.getTarget();
      return this.target != null;
   }

   public boolean canContinueToUse() {
      if (this.target.isAlive() && !this.target.isRemoved() && !this.target.isInvulnerable()) {
         if (JUtils.getUserIfStand(this.target) instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
         }

         return this.sha.distanceToSqr(this.target) > 1024.0 ? false : !this.sha.getNavigation().isDone() || this.canUse();
      } else {
         return false;
      }
   }

   public void stop() {
      this.target = null;
      this.sha.getNavigation().stop();
   }

   public boolean requiresUpdateEveryTick() {
      return true;
   }

   public void tick() {
      this.shaLookControl.setLookAt(this.target, 30.0F, 30.0F);
      this.shaNavigation.moveTo(this.target, this.speed);
      double d = 3.0;
      double e = this.sha.distanceToSqr(this.target);
      if (this.cooldown-- <= 0 && e <= d) {
         this.cooldown = 100;
         this.sha.explode();
      }
   }
}
