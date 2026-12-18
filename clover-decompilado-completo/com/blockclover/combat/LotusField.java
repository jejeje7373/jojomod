package com.blockclover.combat;

import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.LotusSkillRules;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

final class LotusField {
   final CloverLotusCombat.Cast cast;
   final Vec3 centre;
   final CloverLotusKit.Page page;
   final LotusSkillRules.Leaves leaves;
   final double effectiveRadius;
   final double[] health;
   final long[] opensUntil;
   Set<Integer> sensed = Set.of();
   final Set<Integer> contactedProps = new HashSet<>();
   final Map<Integer, Integer> pulsed = new HashMap<>();
   final Map<Integer, Long> firstContact = new HashMap<>();
   final Map<Integer, Vec3> visitors = new HashMap<>();
   final Set<Integer> exitedAfterOne = new HashSet<>();
   final Set<Integer> left = new HashSet<>();
   final Map<Integer, Boolean> returned = new HashMap<>();
   boolean furrowSpent;
   boolean sootSpent;
   boolean crosswindSpent;
   long closesAt = Long.MIN_VALUE;

   LotusField(CloverLotusCombat.Cast cast) {
      this(cast, cast.page, cast.target, cast.leaves);
      this.closesAt = cast.start + this.page.active();
   }

   LotusField(CloverLotusCombat.Cast cast, CloverLotusKit.Page description, Vec3 centre) {
      this(cast, description, centre, LotusSkillRules.Leaves.EMPTY);
   }

   LotusField(CloverLotusCombat.Cast cast, CloverLotusKit.Page description, Vec3 centre, LotusSkillRules.Leaves leaves) {
      this.cast = cast;
      this.centre = centre;
      this.page = description;
      this.leaves = leaves == null ? LotusSkillRules.Leaves.EMPTY : leaves;
      this.effectiveRadius = LotusSkillRules.castRadius(description, this.leaves);
      this.health = new double[this.page.sectors()];
      this.opensUntil = new long[this.page.sectors()];
      Arrays.fill(this.health, this.page.breachDamage());
   }

   boolean dome() {
      return this.health.length != 0;
   }

   boolean closed(long tick) {
      return tick >= this.closesAt;
   }

   int sector(Vec3 p) {
      return Math.floorMod((int)Math.round(Math.atan2(p.x - this.centre.x, this.centre.z - p.z) * this.health.length / (Math.PI * 2)), this.health.length);
   }

   Vec3 direction(int sector) {
      double angle = sector * 2 * Math.PI / this.health.length;
      return new Vec3(Math.sin(angle), 0.0, -Math.cos(angle));
   }

   private boolean gap(Vec3 p, long tick) {
      Vec3 delta = p.subtract(this.centre);
      if (this.dome() && !(delta.y > this.page.breachHeight()) && !(delta.horizontalDistance() < this.page.inner())) {
         int sector = this.sector(p);
         Vec3 d = this.direction(sector);
         return this.opensUntil[sector] > tick && Math.abs(delta.x * d.z - delta.z * d.x) <= this.page.breachWidth() * 0.5;
      } else {
         return false;
      }
   }

   double reach() {
      return this.effectiveRadius + this.page.pad();
   }

   boolean contains(Vec3 p, long tick) {
      Vec3 d = p.subtract(this.centre);
      return d.y >= -1.0E-5
         && d.y <= this.page.height()
         && d.horizontalDistanceSqr() / (this.reach() * this.reach()) + (this.dome() ? d.y * d.y / (this.page.height() * this.page.height()) : 0.0)
            <= 1.00000001
         && !this.gap(p, tick);
   }

   double crossing(Vec3 from, Vec3 to, long now) {
      if (!this.dome()) {
         return Double.POSITIVE_INFINITY;
      } else {
         Vec3 fromUnit = from.subtract(this.centre).multiply(1.0 / this.page.radius(), 1.0 / this.page.height(), 1.0 / this.page.radius());
         Vec3 ray = to.subtract(from);
         Vec3 d = ray.multiply(1.0 / this.page.radius(), 1.0 / this.page.height(), 1.0 / this.page.radius());
         double a = d.lengthSqr();
         double b = fromUnit.dot(d);
         double c = fromUnit.lengthSqr() - 1.0;
         double disc = b * b - a * c;
         if (!(a < 1.0E-9) && !(disc < 0.0)) {
            for (double u : new double[]{(-b - Math.sqrt(disc)) / a, (-b + Math.sqrt(disc)) / a}) {
               if (!(u < 0.0) && !(u > 1.0)) {
                  Vec3 p = from.add(ray.scale(u));
                  if (p.y >= this.centre.y && !this.gap(p, now)) {
                     return ray.length() * u;
                  }
               }
            }

            return Double.POSITIVE_INFINITY;
         } else {
            return Double.POSITIVE_INFINITY;
         }
      }
   }
}
