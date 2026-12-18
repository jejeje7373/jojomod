package com.blockclover.combat;

import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class PlayerFootsteps {
   private PlayerFootsteps() {
   }

   public static boolean grounded(LivingEntity actor) {
      return actor.onGround()
         && actor.isAlive()
         && !actor.isSpectator()
         && !actor.isPassenger()
         && !actor.isInWater()
         && !actor.isInLava()
         && !actor.isSwimming()
         && !actor.isSleeping()
         && !actor.isCrouching()
         && !actor.isShiftKeyDown()
         && !actor.isVisuallyCrawling()
         && !actor.isFallFlying()
         && !actor.isAutoSpinAttack()
         && !actor.onClimbable()
         && !(actor instanceof Player p && p.getAbilities().flying);
   }

   public static boolean owns(Player player) {
      if (!grounded(player)) {
         return false;
      } else if (!CloverUnrealSword.held(player)) {
         return true;
      } else {
         CloverUnrealSword.Start stroke = CloverUnrealSword.start(player);
         return stroke.strike() < 0 || stroke.released();
      }
   }
}
