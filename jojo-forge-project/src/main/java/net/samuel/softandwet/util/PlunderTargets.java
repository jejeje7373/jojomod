package net.samuel.softandwet.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;

public final class PlunderTargets {
   private PlunderTargets() {
   }

   public static boolean isMount(LivingEntity entity) {
      return entity instanceof AbstractHorse || entity instanceof Saddleable || entity.getControllingPassenger() instanceof LivingEntity;
   }

   public static boolean isFriendly(LivingEntity target, LivingEntity owner) {
      if (!(target instanceof Mob mob)) {
         return false;
      } else if (!target.isAlliedTo(owner) && !owner.isAlliedTo(target)) {
         LivingEntity enemy = mob.getTarget();
         if (enemy == null || enemy != owner && !owner.isAlliedTo(enemy)) {
            return target instanceof NeutralMob neutral ? !neutral.isAngryAt(owner) : !(target instanceof Enemy);
         } else {
            return false;
         }
      } else {
         return true;
      }
   }
}
