package com.blockclover.worldevent;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

final class WitchRoute {
   private static final int PATROL = 200;
   private static final int OVERPASS = 128;
   private final List<Vec3> stops;
   private final int lane;
   private final int slot;
   private final boolean overhead;
   private final Vec3 heading;
   private int post;
   private int next = -1;
   private double phaseStart;
   private double elapsed;
   private int duration;
   private boolean returning;

   WitchRoute(List<Vec3> stops, int lane, int slot, boolean overhead) {
      this.stops = List.copyOf(stops);
      this.lane = lane;
      this.slot = slot;
      this.overhead = overhead;
      this.heading = towardsVillage(stops.getFirst());
   }

   boolean overhead() {
      return this.overhead;
   }

   boolean inTransit() {
      return this.next >= 0;
   }

   Vec3 currentPost() {
      return this.stops.get(this.post);
   }

   Vec3 destination() {
      return this.inTransit() && !this.returning ? this.stops.get(this.next) : this.currentPost();
   }

   WitchRoute.Lock lock(int age, int lastCast) {
      if (!this.overhead && (lastCast < 0 || age - lastCast >= 60)) {
         boolean retry = lastCast < 0 && age == 150;
         if (this.lane % 2 != 0) {
            return !retry && !WitchFlight.threadSnap(this.lane, age) ? WitchRoute.Lock.NONE : WitchRoute.Lock.THREAD;
         } else if (lastCast >= 0 && age % 200 > 118 && age % 200 < 178) {
            return WitchRoute.Lock.NONE;
         } else if (retry || WitchFlight.ashVolley(this.lane, age)) {
            return WitchRoute.Lock.VOLLEY;
         } else {
            return age % 200 == 178 && lastCast >= 0 ? WitchRoute.Lock.RAKE_ONLY : WitchRoute.Lock.NONE;
         }
      } else {
         return WitchRoute.Lock.NONE;
      }
   }

   private static Vec3 towardsVillage(Vec3 center) {
      double angle = Math.atan2(24.0 - center.z, -center.x);
      return new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
   }

   private static Vec3 at(Vec3 center, Vec3 forward, double ahead, double side, double altitude) {
      return new Vec3(center.x + forward.x * ahead - forward.z * side, altitude, center.z + forward.z * ahead + forward.x * side);
   }

   static Vec3 approach(Vec3 center, int slot, boolean overhead) {
      Vec3 heading = towardsVillage(center);
      Vec3 entry = overhead ? at(center, heading, 0.0, slot == 0 ? 3.0 : -3.0, 0.0) : formation(center, heading, slot, 0.0);
      return new Vec3(entry.x, center.y, entry.z);
   }

   private static Vec3 formation(Vec3 home, Vec3 heading, int slot, double age) {
      double angle = (Math.PI * 2) * (age - 78.0) / 200.0;
      double bend = Math.cos(angle);
      double swing = Math.sin(angle);
      double spread = (2 - slot) * (2.6 + 1.4 * bend);
      double height = 0.65 + (0.5 + 0.5 * bend) * (slot % 2 == 0 ? 4.25 : 2.15);
      return at(home, heading, 11.2 + 15.2 * bend, 15.0 * swing + spread, height);
   }

   private double altitude() {
      return 9 + this.slot * 2;
   }

   private Vec3 flyby(double age) {
      double angle = (Math.PI * 2) * age / 128.0;
      return at(
         this.currentPost(),
         this.post == 0 ? this.heading : towardsVillage(this.currentPost()),
         11.5 * (1.0 - Math.cos(angle)),
         (this.slot == 0 ? 1 : -1) * (12.0 * Math.sin(angle) + 2.0 * (1.0 - Math.cos(angle))),
         this.altitude() + 1.4 * Math.sin(angle)
      );
   }

   private Vec3 crossing(Vec3 to, double t) {
      Vec3 from = this.currentPost();
      double u = t * t * (3.0 - 2.0 * t);
      double arc = 4.0 * u * (1.0 - u);
      double dx = to.x - from.x;
      double dz = to.z - from.z;
      double d = Math.hypot(dx, dz);
      double bend = Math.min(0.16 * d, (double)(12 + this.slot * 2)) * arc / d;
      return new Vec3(from.x + dx * u - dz * bend, this.altitude() + 4.0 * arc, from.z + dz * u + dx * bend);
   }

   private void depart(double age, Predicate<Vec3> clear, Predicate<Vec3> available) {
      this.phaseStart = age;

      for (int i = 0; i < this.stops.size(); i++) {
         Vec3 to = this.stops.get(i);
         double d = to.subtract(this.currentPost()).horizontalDistance();
         if (!(d < 1.0) && available.test(to) && clear.test(to)) {
            this.duration = Math.max(150, (int)Math.ceil(d * 2.15));
            boolean open = true;

            for (int k = 0; k < this.duration; k += 6) {
               if (!clear.test(this.crossing(to, (double)k / this.duration))) {
                  open = false;
                  break;
               }
            }

            if (open) {
               this.next = i;
               this.returning = false;
               this.elapsed = 0.0;
               return;
            }
         }
      }
   }

   Vec3 sample(double age, WitchFlight.Sample pose, Predicate<Vec3> clear, Predicate<Vec3> available) {
      if (!this.overhead) {
         Vec3 p = formation(this.currentPost(), this.heading, this.slot, age);
         if (this.lane % 2 != 0 && !(age <= 178.0)) {
            double t = Math.min(1.0, (age - 178.0) / (WitchFlight.landEnd() - 178));
            return p.lerp(new Vec3(this.currentPost().x + pose.x(), pose.altitude(), this.currentPost().z + pose.z()), t * t * (3.0 - 2.0 * t));
         } else {
            return p;
         }
      } else {
         if (!this.inTransit() && age - this.phaseStart >= 128.0) {
            this.depart(age, clear, available);
         }

         if (this.inTransit()) {
            double step = Math.max(0.0, age - this.phaseStart);
            this.phaseStart = age;
            Vec3 to = this.stops.get(this.next);
            double t = Math.min((double)this.duration, this.elapsed + step);
            Vec3 forward = this.crossing(to, t / this.duration);
            if (!this.returning && (!available.test(to) || !clear.test(forward))) {
               this.returning = true;
            }

            this.elapsed = this.returning ? Math.max(0.0, this.elapsed - step) : t;
            if (this.elapsed >= this.duration) {
               this.post = this.next;
            } else {
               if (!this.returning) {
                  return forward;
               }

               if (this.elapsed > 0.0) {
                  return this.crossing(to, this.elapsed / this.duration);
               }
            }

            this.next = -1;
         }

         return this.flyby(age - this.phaseStart);
      }
   }

   static enum Lock {
      NONE,
      VOLLEY,
      THREAD,
      RAKE_ONLY;
   }
}
