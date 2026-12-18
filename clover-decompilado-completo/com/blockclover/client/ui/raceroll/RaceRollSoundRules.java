package com.blockclover.client.ui.raceroll;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;

public final class RaceRollSoundRules {
   public static final double TICK_GAP = 0.04;
   static final int DOTS = 12;
   static final double END = 1.5;
   static final int END_TICKS = 3;
   static final double END_STEP = 0.035;
   static final double END_REST = 0.15;
   static final double PAUSE = 0.5;
   static final double LATE = 0.25;

   private RaceRollSoundRules() {
   }

   public static List<RaceRollSoundRules.Mark> marks(List<RaceRollScreenRules.Arc> arcs) {
      List<RaceRollSoundRules.Mark> out = new ArrayList<>();

      for (RaceRollScreenRules.Arc a : arcs) {
         double w = a.to() - a.from();
         int k = (int)Math.max(1.0, Math.floor(w * 12.0 + 0.5));

         for (int j = 0; j < k; j++) {
            double turn = a.from() + w * j / k;
            out.add(new RaceRollSoundRules.Mark(turn - Math.floor(turn), j == 0));
         }
      }

      out.sort(Comparator.comparingDouble(RaceRollSoundRules.Mark::turn));
      return out;
   }

   public static boolean rhythm(List<RaceRollSoundRules.Mark> marks, RaceRollScreenRules.Plan plan) {
      double end = plan.aC() + plan.D();
      List<Double> times = new ArrayList<>();

      for (RaceRollSoundRules.Mark m : marks) {
         for (double left = end - m.turn() - Math.floor(end - m.turn()); left < plan.D(); left++) {
            double t = plan.tc() + plan.Td() - plan.Td() * Math.cbrt(left / plan.D());
            if (t < plan.settle()) {
               times.add(t);
            }
         }
      }

      times.sort(null);
      int n = times.size();
      int first = 0;

      while (first < n && times.get(first) < plan.settle() - 1.5) {
         first++;
      }

      if (n - first >= 3 && !(plan.settle() - times.get(n - 1) < 0.15)) {
         for (int i = Math.max(2, first + 1); i < n; i++) {
            if (times.get(i) - times.get(i - 1) < times.get(i - 1) - times.get(i - 2) + 0.035) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public static RaceRollScreenRules.Plan planRoll(List<RaceRollScreenRules.Arc> arcs, int k, double from, double answerAt, DoubleSupplier random) {
      List<RaceRollSoundRules.Mark> marks = marks(arcs);
      RaceRollScreenRules.Arc arc = arcs.get(k);
      RaceRollScreenRules.Plan first = null;

      for (int hold = 0; hold < 100; hold++) {
         for (int i = 0; i < 24; i++) {
            double land = 0.2 + 0.6 * random.getAsDouble();
            RaceRollScreenRules.Plan plan = RaceRollScreenRules.planSpin(from, arc.from() + land * (arc.to() - arc.from()), answerAt + hold * 0.01);
            if (rhythm(marks, plan)) {
               return plan;
            }

            if (first == null) {
               first = plan;
            }
         }
      }

      return first;
   }

   public static double pitch(double speed, double r) {
      return 1.0 + (2.0 * r - 1.0) * 0.06 * speed;
   }

   public static double volume(double speed, double r) {
      return (1.0 - 0.4 * speed) * (1.0 - 0.2 * speed * r);
   }

   public static int expected(List<RaceRollScreenRules.Arc> arcs, RaceRollScreenRules.Plan plan) {
      RaceRollSoundRules.Spin spin = new RaceRollSoundRules.Spin(arcs);

      for (double t = 0.0; t < plan.settle() + 0.01; t += 0.005) {
         spin.frame(t, s -> RaceRollScreenRules.spinAngle(plan, s), plan.settle());
      }

      return spin.scheduled();
   }

   public static enum Cue {
      NONE,
      TICK,
      EDGE,
      LAND;
   }

   public record Mark(double turn, boolean edge) {
   }

   public static final class Spin {
      private final List<RaceRollSoundRules.Mark> marks;
      private double lastT;
      private double tickAt = Double.NEGATIVE_INFINITY;
      private double dueAt = Double.NaN;
      private boolean dueEdge;
      private boolean skippedEdge;
      private boolean landed;
      private int scheduled;
      private int merged;

      public Spin(List<RaceRollScreenRules.Arc> arcs) {
         this.marks = RaceRollSoundRules.marks(arcs);
      }

      public RaceRollSoundRules.Cue frame(double t, DoubleUnaryOperator turnAt, double settle) {
         double before = this.lastT;
         this.lastT = t;
         if (this.landed) {
            return RaceRollSoundRules.Cue.NONE;
         } else {
            boolean rest = t >= settle;
            boolean paused = t - before > 0.5;
            int played = 0;
            boolean edge = false;
            if (paused) {
               this.dueAt = Double.NaN;
            } else {
               double until = rest ? settle : t;

               for (double[] c : this.crossings(before, until, turnAt)) {
                  if (this.dueAt <= c[0]) {
                     edge |= this.dueEdge;
                     played += this.play();
                  }

                  double at = Math.max(c[0], this.tickAt + 0.04);
                  if (Double.isNaN(this.dueAt) && !(at - c[0] >= 0.04)) {
                     this.dueAt = at;
                     this.dueEdge = c[1] > 0.0 || this.skippedEdge;
                     this.skippedEdge = false;
                  } else {
                     this.skippedEdge = this.skippedEdge | c[1] > 0.0;
                  }
               }

               if (this.dueAt <= until) {
                  edge |= this.dueEdge;
                  played += this.play();
               }
            }

            this.merged = this.merged + Math.max(0, played - 1);
            if (rest) {
               this.landed = true;
               this.merged = this.merged + Math.min(1, played);
               return t - settle < 0.25 ? RaceRollSoundRules.Cue.LAND : RaceRollSoundRules.Cue.NONE;
            } else {
               return played == 0 ? RaceRollSoundRules.Cue.NONE : (edge ? RaceRollSoundRules.Cue.EDGE : RaceRollSoundRules.Cue.TICK);
            }
         }
      }

      private int play() {
         this.tickAt = this.dueAt;
         this.dueAt = Double.NaN;
         this.scheduled++;
         return 1;
      }

      private List<double[]> crossings(double from, double to, DoubleUnaryOperator turnAt) {
         double a = turnAt.applyAsDouble(from);
         double b = turnAt.applyAsDouble(to);
         List<double[]> out = new ArrayList<>();

         for (RaceRollSoundRules.Mark m : this.marks) {
            for (double x = Math.floor(a - m.turn()) + 1.0 + m.turn(); x <= b; x++) {
               double lo = from;
               double hi = to;

               for (int i = 0; i < 40; i++) {
                  double mid = (lo + hi) / 2.0;
                  if (turnAt.applyAsDouble(mid) < x) {
                     lo = mid;
                  } else {
                     hi = mid;
                  }
               }

               out.add(new double[]{hi, m.edge() ? 1.0 : 0.0});
            }
         }

         out.sort(Comparator.comparingDouble(c -> c[0]));
         return out;
      }

      public int scheduled() {
         return this.scheduled;
      }

      public int merged() {
         return this.merged;
      }
   }
}
