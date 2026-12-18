package com.blockclover.magic;

public final class CloverBookFollow {
   private static final double INNER_BOARD_REACH = 0.35;

   private CloverBookFollow() {
   }

   private static double wrap(double a) {
      return a - (Math.PI * 2) * CloverMoveCore.jsRound(a / (Math.PI * 2));
   }

   private static double[] rotY(double[] v, double a) {
      double c = StrictMath.cos(a);
      double s = StrictMath.sin(a);
      return new double[]{v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c};
   }

   public static CloverBookFollow.Rest restOf(CloverCastTable.Follow f, int side, boolean firstPerson) {
      boolean fp = firstPerson && f.firstPersonAt() != null;
      double[] at = fp ? f.firstPersonAt() : f.restAt();
      double[] rot = fp ? f.firstPersonRot() : f.restRot();
      return side == 1
         ? new CloverBookFollow.Rest((double[])at.clone(), (double[])rot.clone())
         : new CloverBookFollow.Rest(new double[]{-at[0], at[1], at[2]}, new double[]{rot[0], -rot[1], -rot[2]});
   }

   static double[] restPoint(CloverCastTable.Follow f, CloverBookFollow.Caster caster, double yaw, int side, boolean firstPerson) {
      double[] r = rotY(restOf(f, side, firstPerson).at(), yaw);
      return new double[]{caster.pos()[0] + r[0], caster.pos()[1] + r[1], caster.pos()[2] + r[2]};
   }

   public static CloverBookFollow.Result clearHead(CloverBookFollow.Result book, int side, double innerGap) {
      double needed = 0.35 - innerGap;
      if (needed <= 0.0) {
         return book;
      } else {
         double c = StrictMath.cos(book.yaw());
         double s = StrictMath.sin(book.yaw());
         double[] pos = book.pos();
         double[] rest = book.rest();
         double dx = pos[0] - rest[0];
         double dz = pos[2] - rest[2];
         double inward = side * (dx * c - dz * s);
         double behind = dx * s + dz * c;
         double diagonal = Math.min(inward, behind);
         if (diagonal <= 0.0) {
            return book;
         } else {
            double weight = Math.min(1.0, diagonal / 0.175);
            double out = needed * weight * weight * (3.0 - 2.0 * weight);
            double[] clear = new double[]{pos[0] - side * c * out, pos[1], pos[2] + side * s * out};
            double lag = CloverMoveCore.hypot(clear[0] - rest[0], clear[1] - rest[1], clear[2] - rest[2]);
            return new CloverBookFollow.Result(clear, book.yaw(), rest, lag);
         }
      }
   }

   public static CloverBookFollow.Result followAt(CloverCastTable.Follow f, CloverBookFollow.Sampler sample, double t, int side, boolean firstPerson) {
      double dt = f.step();
      double time = Math.max(0.0, t);
      int steps = (int)Math.min((double)f.maxSteps(), Math.floor(time / dt));
      CloverBookFollow.State s = new CloverBookFollow.State(f, sample.at(0.0), side, firstPerson);

      for (int i = 1; i <= steps; i++) {
         s.advance(sample.at(i * dt), dt);
      }

      double rest = time - steps * dt;
      if (rest > 1.0E-9 && steps < f.maxSteps()) {
         s.advance(sample.at(time), rest);
      }

      return s.result(sample.at(time));
   }

   public record Caster(double[] pos, double yaw) {
   }

   public record Rest(double[] at, double[] rot) {
   }

   public record Result(double[] pos, double yaw, double[] rest, double lag) {
   }

   @FunctionalInterface
   public interface Sampler {
      CloverBookFollow.Caster at(double var1);
   }

   public static final class State {
      private final CloverCastTable.Follow f;
      private final int side;
      private final boolean firstPerson;
      private double yaw;
      private double yawVel;
      private double[] pos;
      private double[] vel = new double[]{0.0, 0.0, 0.0};

      public State(CloverCastTable.Follow f, CloverBookFollow.Caster c0, int side, boolean firstPerson) {
         this.f = f;
         this.side = side;
         this.firstPerson = firstPerson;
         this.yaw = c0.yaw();
         this.pos = CloverBookFollow.restPoint(f, c0, this.yaw, side, firstPerson);
      }

      public void copyMotionFrom(CloverBookFollow.State other) {
         this.yaw = other.yaw;
         this.yawVel = other.yawVel;
         System.arraycopy(other.pos, 0, this.pos, 0, 3);
         System.arraycopy(other.vel, 0, this.vel, 0, 3);
      }

      public void advance(CloverBookFollow.Caster c, double h) {
         double ya = this.f.yawOmega() * this.f.yawOmega() * CloverBookFollow.wrap(c.yaw() - this.yaw) - 2.0 * this.f.yawOmega() * this.yawVel;
         this.yawVel += ya * h;
         this.yaw = this.yaw + this.yawVel * h;
         double[] target = CloverBookFollow.restPoint(this.f, c, this.yaw, this.side, this.firstPerson);

         for (int i = 0; i < 3; i++) {
            double a = this.f.posOmega() * this.f.posOmega() * (target[i] - this.pos[i]) - 2.0 * this.f.posOmega() * this.vel[i];
            this.vel[i] = this.vel[i] + a * h;
            this.pos[i] = this.pos[i] + this.vel[i] * h;
         }

         double[] d = new double[]{this.pos[0] - target[0], this.pos[1] - target[1], this.pos[2] - target[2]};
         double len = CloverMoveCore.hypot(d[0], d[1], d[2]);
         if (len > this.f.maxLag()) {
            double k = this.f.maxLag() / len;
            double[] n = new double[]{d[0] / len, d[1] / len, d[2] / len};
            double out = this.vel[0] * n[0] + this.vel[1] * n[1] + this.vel[2] * n[2];
            this.pos = new double[]{target[0] + d[0] * k, target[1] + d[1] * k, target[2] + d[2] * k};
            if (out > 0.0) {
               this.vel = new double[]{this.vel[0] - out * n[0], this.vel[1] - out * n[1], this.vel[2] - out * n[2]};
            }
         }
      }

      public CloverBookFollow.Result result(CloverBookFollow.Caster c) {
         double[] target = CloverBookFollow.restPoint(this.f, c, this.yaw, this.side, this.firstPerson);
         return new CloverBookFollow.Result(
            (double[])this.pos.clone(), this.yaw, target, CloverMoveCore.hypot(this.pos[0] - target[0], this.pos[1] - target[1], this.pos[2] - target[2])
         );
      }
   }
}
