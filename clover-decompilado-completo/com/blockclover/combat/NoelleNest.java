package com.blockclover.combat;

import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.magic.CloverNoelleKit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class NoelleNest {
   final LivingEntity owner;
   final ServerLevel level;
   final long start;
   final long until;
   final Vec3 centre;
   final double radius;
   final double max;
   double pool;
   ClashRules.Breach breach;

   NoelleNest(LivingEntity owner, Vec3 ground, long start, long up) {
      this.owner = owner;
      this.start = start;
      this.level = (ServerLevel)owner.level();
      this.centre = ground;
      CloverNoelleKit.Page rule = CloverNoelleKit.page("noelle_sea_dragons_nest");
      this.radius = rule.radius();
      this.max = this.pool = ClashRules.barrierPool(ClashTraits.get(), "noelle_sea_dragons_nest", ClashIndex.caster(owner, CloverMagnaCombat.power(owner)));
      this.until = up + rule.ticks();
   }

   boolean open(Vec3 p, long tick) {
      return this.breach != null && ClashRules.breachOpen(this.breach, new double[]{p.x, p.y, p.z}, tick);
   }

   int hp() {
      int points = CloverNoelleKit.page("noelle_sea_dragons_nest").hitPoints();
      return !(this.pool <= 0.0) && !(this.max <= 0.0) ? Math.max(1, (int)Math.round(points * this.pool / this.max)) : 0;
   }

   static double entry(Vec3 from, Vec3 to, Vec3 centre, double radius) {
      Vec3 offset = from.subtract(centre);
      Vec3 delta = to.subtract(from);
      double c = offset.lengthSqr() - radius * radius;
      double a = delta.lengthSqr();
      double b = offset.dot(delta);
      if (!(c <= 0.0) && !(a < 1.0E-10) && !(b >= 0.0)) {
         double discriminant = b * b - a * c;
         if (discriminant < 0.0) {
            return Double.POSITIVE_INFINITY;
         } else {
            double t = (-b - Math.sqrt(discriminant)) / a;
            return t >= 0.0 && t <= 1.0 && from.y + t * delta.y >= centre.y - 0.25 ? t : Double.POSITIVE_INFINITY;
         }
      } else {
         return Double.POSITIVE_INFINITY;
      }
   }
}
