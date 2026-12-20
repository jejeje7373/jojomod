package com.blockclover.quest.people;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class RaceRules {
   private static final double PACE = 4.8;
   private static final double SLOW = 4.3;
   private static final double FAST = 5.1;
   private static final double BAND = 0.02;
   private static final double OWN_WAY = 25.0;
   private final List<Vec3> points;
   private final double[] along;

   RaceRules(List<Vec3> points) {
      this.points = points;
      this.along = new double[points.size()];

      for (int i = 1; i < this.along.length; i++) {
         this.along[i] = this.along[i - 1] + points.get(i).subtract(points.get(i - 1)).horizontalDistance();
      }
   }

   Vec3 start() {
      return this.points.get(0);
   }

   double length() {
      return this.along[this.along.length - 1];
   }

   private int leg(double done) {
      int i = 0;

      while (i < this.along.length - 2 && done >= this.along[i + 1]) {
         i++;
      }

      return i;
   }

   private double part(int leg, double done) {
      return Mth.clamp((done - this.along[leg]) / (this.along[leg + 1] - this.along[leg]), 0.0, 1.0);
   }

   Vec3 at(double done) {
      int i = this.leg(done);
      return this.points.get(i).lerp(this.points.get(i + 1), this.part(i, done));
   }

   private double nearest(int i, Vec3 pos) {
      Vec3 from = this.points.get(i);
      Vec3 way = this.points.get(i + 1).subtract(from).multiply(1.0, 0.0, 1.0);
      double t = Mth.clamp(pos.subtract(from).dot(way) / way.lengthSqr(), 0.0, 1.0);
      return Mth.lerp(t, this.along[i], this.along[i + 1]);
   }

   double advance(double done, Vec3 pos) {
      int i = this.leg(done);
      double now = Math.max(done, this.nearest(i, pos));
      if (now > this.along[i + 1] - 0.75 && i < this.along.length - 2) {
         now = Math.max(now, this.nearest(i + 1, pos));
      }

      return now;
   }

   double nearest(Vec3 pos) {
      double best = 0.0;
      double away = Double.MAX_VALUE;

      for (int i = 0; i < this.along.length - 1; i++) {
         double d = this.nearest(i, pos);
         double off = this.at(d).distanceToSqr(pos);
         if (off < away) {
            away = off;
            best = d;
         }
      }

      return best;
   }

   double pace(double done, Vec3 pos) {
      double other = this.nearest(pos);
      double gap = this.at(other).distanceTo(pos) > 25.0 ? 0.0 : other - done;
      return Mth.clamp(4.8 + 0.02 * gap, 4.3, 5.1);
   }
}
