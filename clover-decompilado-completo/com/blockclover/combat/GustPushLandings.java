package com.blockclover.combat;

import com.blockclover.magic.CloverMoveSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;

final class GustPushLandings {
   private static final Map<LivingEntity, GustPushLandings.Fall> FALLS = new HashMap<>();

   static void hit(LivingEntity caster, LivingEntity victim) {
      CloverMoveSounds.gustPush(caster, victim.getBoundingBox().getCenter(), false);
      if (victim.isAlive()) {
         FALLS.put(victim, new GustPushLandings.Fall(caster, victim));
      }
   }

   static void tick() {
      if (!FALLS.isEmpty()) {
         FALLS.entrySet().removeIf(e -> e.getValue().finished(e.getKey()));
      }
   }

   static void clear() {
      FALLS.clear();
   }

   private GustPushLandings() {
   }

   private static final class Fall {
      final LivingEntity caster;
      final long hit;
      boolean airborne;

      Fall(LivingEntity caster, LivingEntity victim) {
         this.caster = caster;
         this.hit = victim.level().getGameTime();
         this.airborne = !victim.onGround();
      }

      boolean finished(LivingEntity victim) {
         if (victim.isAlive() && !victim.isRemoved() && victim.level() == this.caster.level() && !victim.isInWater() && !victim.isInLava()) {
            long age = victim.level().getGameTime() - this.hit;
            if (age <= 200L && (this.airborne || age <= 2L)) {
               if (!victim.onGround()) {
                  this.airborne = true;
               } else if (this.airborne && !victim.level().noCollision(victim, victim.getBoundingBox().move(0.0, -0.04, 0.0))) {
                  CloverMoveSounds.gustPush(this.caster, victim.position(), true);
                  return true;
               }

               return false;
            } else {
               return true;
            }
         } else {
            return true;
         }
      }
   }
}
