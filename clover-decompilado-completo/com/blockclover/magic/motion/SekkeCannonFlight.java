package com.blockclover.magic.motion;

import com.blockclover.magic.CloverSekkeKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class SekkeCannonFlight {
   public static final double RADIUS = 0.3125;
   private static final double DRAG = 0.035;
   private static final double CONE = Math.toRadians(50.0);
   private static final double[][] DIR = new double[][]{
      {0.08, -0.1, -1.0},
      {0.66, 0.12, -0.74},
      {-0.76, 0.3, -0.58},
      {0.9, 0.45, 0.25},
      {-0.95, 0.12, 0.2},
      {0.15, 0.95, 0.2},
      {-0.4, 0.55, 0.75},
      {0.5, 0.0, 0.86}
   };
   private static final List<SekkeCannonFlight.Shot> SHOTS = List.of(
      new SekkeCannonFlight.Shot(0, 12, 15, 6.2),
      new SekkeCannonFlight.Shot(3, 10, 13, 7.0),
      new SekkeCannonFlight.Shot(4, 14, 17, 7.8),
      new SekkeCannonFlight.Shot(6, 12, 15, 6.4),
      new SekkeCannonFlight.Shot(1, 11, 14, 7.4),
      new SekkeCannonFlight.Shot(2, 14, 17, 8.2),
      new SekkeCannonFlight.Shot(7, 13, 16, 8.8),
      new SekkeCannonFlight.Shot(5, 16, 17, 5.2)
   );

   private SekkeCannonFlight() {
   }

   private static Vec3 direction(int index, Vec3 forward) {
      double[] d = DIR[SHOTS.get(index).tube];
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      return right.scale(d[0]).add(0.0, d[1], 0.0).add(forward.scale(-d[2])).normalize();
   }

   private static double reach(int ticks) {
      return 0.9825 * (1.0 - Math.pow(0.965, ticks)) / 0.035;
   }

   private static double build(int age) {
      double t = Math.clamp((age - 1) / 3.0, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   public static Vec3 muzzle(int index, Vec3 origin, Vec3 heading) {
      return origin.add(0.0, 1.15, 0.0).add(direction(index, heading).scale(1.8125));
   }

   public static double score(int index, Vec3 origin, Vec3 forward, Vec3 target, double range) {
      Vec3 rel = target.subtract(origin);
      double distance = rel.horizontalDistance();
      if (distance > range) {
         return Double.POSITIVE_INFINITY;
      } else {
         Vec3 direction = direction(index, forward);
         Vec3 flat = new Vec3(direction.x, 0.0, direction.z).normalize();
         Vec3 dx = target.subtract(muzzle(index, origin, forward)).multiply(1.0, 0.0, 1.0);
         double angle = index == 7
            ? CONE * flat.scale(SHOTS.get(index).reach).subtract(rel.multiply(1.0, 0.0, 1.0)).length() / 3.5
            : (dx.lengthSqr() < 1.0E-9 ? 0.0 : Math.acos(Math.clamp(dx.normalize().dot(flat), -1.0, 1.0)));
         return angle > CONE ? Double.POSITIVE_INFINITY : 0.5 * distance / range + angle / CONE;
      }
   }

   public static final class Flight {
      private final SekkeCannonFlight.Shot shot;
      private final double floor;
      private final double weight;
      private final double turn;
      private final int freeze;
      public final SekkeCannonFlight.State initial;

      public Flight(int index, Vec3 origin, Vec3 heading, Vec3 target, CloverSekkeKit.Tracking tracking, double push) {
         this.shot = SekkeCannonFlight.SHOTS.get(index);
         this.floor = origin.y + 0.3125;
         this.freeze = tracking.freezeTicks();
         this.turn = Math.toRadians(tracking.maxTurnDegreesPerTick());
         Vec3 d = SekkeCannonFlight.direction(index, heading);
         Vec3 mouth = SekkeCannonFlight.muzzle(index, origin, heading);
         double level = d.horizontalDistance();
         double speed = (this.shot.reach - mouth.subtract(origin).horizontalDistance()) / (level * SekkeCannonFlight.reach(this.shot.land));
         if (target != null && index != 7) {
            speed *= Math.clamp((target.subtract(mouth).horizontalDistance() - 0.5) / (level * SekkeCannonFlight.reach(this.shot.hit)) / speed, 0.4, 2.2)
               * push;
         }

         this.weight = Math.max(0.0, 2.0 * (mouth.y - this.floor + speed * d.y * this.shot.land) / (this.shot.land * this.shot.land));
         this.initial = new SekkeCannonFlight.State(mouth, d.scale(speed), this.weight);
      }

      public int hitAge() {
         return this.shot.hit;
      }

      public int landAge() {
         return this.shot.land;
      }

      public int freezeAge() {
         return this.shot.hit - this.freeze;
      }

      public SekkeCannonFlight.State next(int age, SekkeCannonFlight.State state, Vec3 feet) {
         Vec3 p = state.at;
         Vec3 v = state.velocity;
         int stop = this.freezeAge();
         int tail = this.shot.land - stop;
         double fall = age == stop ? 2.0 * (p.y + v.y * tail - this.floor) / (tail * tail) : state.fall;
         Vec3 a = new Vec3(-0.035 * v.x, -fall, -0.035 * v.z);
         if (feet != null && age >= 2 && age < stop) {
            int left = stop - age;
            double kp = 1.0 - (double)(this.freeze * this.freeze) / (tail * tail);
            double kv = this.freeze - (double)(this.freeze * this.freeze) / tail;
            Vec3 on = new Vec3(
               p.x + v.x * SekkeCannonFlight.reach(this.shot.hit - age),
               kp * (p.y + v.y * left - this.weight * left * left / 2.0) + kv * (v.y - this.weight * left) + this.floor * (1.0 - kp),
               p.z + v.z * SekkeCannonFlight.reach(this.shot.hit - age)
            );
            Vec3 toward = feet.subtract(p).multiply(1.0, 0.0, 1.0).normalize();
            Vec3 off = feet.subtract(toward.scale(0.5)).add(0.0, Math.clamp(on.y - feet.y, 0.85, 1.5), 0.0).subtract(on);
            double horiz = 0.0;
            double up = 0.0;

            for (int j = age; j < stop; j++) {
               horiz += SekkeCannonFlight.build(j) * (0.5 + SekkeCannonFlight.reach(this.shot.hit - j - 1));
               up += SekkeCannonFlight.build(j) * (kp * (stop - j - 0.5) + kv);
            }

            Vec3 want = off.multiply(1.0 / horiz, 1.0 / up, 1.0 / horiz).scale(SekkeCannonFlight.build(age));
            Vec3 w = v.add(a);
            Vec3 unit = w.normalize();
            double speed = w.length();
            double ahead = want.dot(unit);
            double gain = Math.clamp(ahead, -0.05 * speed, 0.05 * speed);
            Vec3 side = want.subtract(unit.scale(ahead));
            double limit = (speed + gain) * Math.tan(this.turn * SekkeCannonFlight.build(age));
            a = a.add(unit.scale(gain)).add(side.length() > limit ? side.normalize().scale(limit) : side);
         }

         return new SekkeCannonFlight.State(p.add(v).add(a.scale(0.5)), v.add(a), fall);
      }

      public List<Vec3> predict(int age, SekkeCannonFlight.State state, Vec3 feet) {
         List<Vec3> result = new ArrayList<>();
         result.add(state.at);

         for (int i = age; i < this.shot.land; i++) {
            state = this.next(i, state, feet);
            result.add(state.at);
         }

         return List.copyOf(result);
      }
   }

   private record Shot(int tube, int hit, int land, double reach) {
   }

   public record State(Vec3 at, Vec3 velocity, double fall) {
   }
}
