package com.jojo.mod.combat;

import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;

public final class CombatTargetRules {
   private CombatTargetRules() {
   }

   public static boolean isProtectedTamedAnimal(Entity attacker, Entity target) {
      return attacker != null && isProtectedTamedAnimal(attacker.getUUID(), target);
   }

   public static boolean isProtectedTamedAnimal(UUID attackerId, Entity target) {
      if (attackerId != null && target instanceof Animal && target instanceof OwnableEntity ownable && attackerId.equals(ownable.getOwnerUUID())) {
         return true;
      }

      return false;
   }

   public static boolean canReceiveJojoAttack(Entity attacker, Entity target) {
      return target != null && !isProtectedTamedAnimal(attacker, target);
   }

   public static boolean canReceiveJojoAttack(UUID attackerId, Entity target) {
      return target != null && !isProtectedTamedAnimal(attackerId, target);
   }
}
