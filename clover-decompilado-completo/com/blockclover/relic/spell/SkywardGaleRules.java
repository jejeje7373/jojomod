package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

public final class SkywardGaleRules {
   public static final String MOVE = "scroll_skyward_gale";
   public static final int WINDUP = 20;
   public static final double LAUNCH_HEIGHT = 10.0;
   public static final int LAUNCH_TICKS = 12;
   public static final double MIN_RISE = 1.5;
   public static final double HEAD_MARGIN = 0.2;
   public static final int GLIDE_TICKS = 80;
   public static final double GLIDE_SPEED = 0.6;
   public static final double BRAKE_SPEED = 0.3;
   public static final double SINK = 0.125;
   public static final double TURN = 6.0;
   public static final int GRACE = 60;
   public static final double WIDTH = 0.6;
   public static final double HEIGHT = 1.8;
   private static final double SUB = 0.3;
   private static final double RAD = Math.PI / 180.0;

   private SkywardGaleRules() {
   }

   public static double launchRise(double clearance) {
      return launchRise(clearance, SkywardGaleRules.Params.DEFAULT);
   }

   public static double launchRise(double clearance, SkywardGaleRules.Params p) {
      return Math.max(0.0, Math.min(p.launchHeight(), clearance - p.height() - p.headMargin()));
   }

   public static boolean canStart(double clearance) {
      return canStart(clearance, SkywardGaleRules.Params.DEFAULT);
   }

   public static boolean canStart(double clearance, SkywardGaleRules.Params p) {
      return launchRise(clearance, p) >= p.minRise();
   }

   public static double launchOffset(double k, double rise) {
      return launchOffset(k, rise, SkywardGaleRules.Params.DEFAULT);
   }

   public static double launchOffset(double k, double rise, SkywardGaleRules.Params p) {
      double u = Math.max(0.0, Math.min(1.0, k / p.launchTicks()));
      return rise * (1.0 - (1.0 - u) * (1.0 - u));
   }

   public static double wrapDeg(double d) {
      return d - 360.0 * Math.floor(d / 360.0 + 0.5);
   }

   public static SkywardGaleRules.State begin(double[] pos, double yaw, double rise) {
      return new SkywardGaleRules.State(SkywardGaleRules.Phase.LAUNCH, 0, 0, new double[]{pos[0], pos[1], pos[2]}, yaw, pos[1], rise, -1, null);
   }

   private static SkywardGaleRules.State end(SkywardGaleRules.State s, String reason) {
      return new SkywardGaleRules.State(SkywardGaleRules.Phase.DONE, s.age(), s.glide(), s.pos(), s.yaw(), s.base(), s.rise(), s.age(), reason);
   }

   public static SkywardGaleRules.StepResult step(SkywardGaleRules.State s, SkywardGaleRules.Input input, SkywardGaleRules.World world) {
      return step(s, input, world, SkywardGaleRules.Params.DEFAULT);
   }

   public static SkywardGaleRules.StepResult step(
      SkywardGaleRules.State s, SkywardGaleRules.Input input, SkywardGaleRules.World world, SkywardGaleRules.Params p
   ) {
      if (s.phase() == SkywardGaleRules.Phase.DONE) {
         return new SkywardGaleRules.StepResult(s, null);
      } else if (input.interrupt() != null) {
         return new SkywardGaleRules.StepResult(end(s, input.interrupt()), input.interrupt());
      } else {
         double x = s.pos()[0];
         double y0 = s.pos()[1];
         double z = s.pos()[2];
         int age = s.age() + 1;
         if (s.phase() == SkywardGaleRules.Phase.LAUNCH) {
            double goal = s.base() + launchOffset(age, s.rise(), p);
            int n = Math.max(1, (int)Math.ceil((goal - y0) / 0.3));
            double y = y0;

            for (int i = 1; i <= n; i++) {
               double ny = y0 + (goal - y0) * i / n;
               if (!world.free(x, ny, z)) {
                  return new SkywardGaleRules.StepResult(
                     new SkywardGaleRules.State(SkywardGaleRules.Phase.GLIDE, age, s.glide(), new double[]{x, y, z}, s.yaw(), s.base(), s.rise(), -1, null),
                     "ceiling"
                  );
               }

               y = ny;
            }

            SkywardGaleRules.Phase nextPhase = age >= p.launchTicks() ? SkywardGaleRules.Phase.GLIDE : SkywardGaleRules.Phase.LAUNCH;
            return new SkywardGaleRules.StepResult(
               new SkywardGaleRules.State(nextPhase, age, s.glide(), new double[]{x, y, z}, s.yaw(), s.base(), s.rise(), -1, null), null
            );
         } else {
            int glide = s.glide() + 1;
            double turn = Math.max(-p.turnDegPerTick(), Math.min(p.turnDegPerTick(), wrapDeg(input.yaw() - s.yaw())));
            double yaw = wrapDeg(s.yaw() + turn);
            double speed = input.brake() ? p.brakeSpeed() : p.glideSpeed();
            double r = yaw * (Math.PI / 180.0);
            double dx = -Math.sin(r) * speed;
            double dz = Math.cos(r) * speed;
            if (!world.loaded(x + dx, z + dz)) {
               return glide >= p.glideTicks()
                  ? finish(s, age, glide, yaw, new double[]{x, y0, z}, "timeout")
                  : new SkywardGaleRules.StepResult(new SkywardGaleRules.State(s.phase(), age, glide, s.pos(), yaw, s.base(), s.rise(), -1, null), "hold");
            } else {
               int n = (int)Math.ceil(speed / 0.3);
               double px = x;
               double pz = z;

               for (int i = 1; i <= n; i++) {
                  double nx = x + dx * i / n;
                  double nz = z + dz * i / n;
                  if (!world.free(nx, y0, nz)) {
                     return finish(s, age, glide, yaw, new double[]{px, y0, pz}, "wall");
                  }

                  px = nx;
                  pz = nz;
               }

               double y = y0 - p.sink();
               if (!world.free(px, y, pz)) {
                  return finish(s, age, glide, yaw, new double[]{px, y0, pz}, "landed");
               } else if (world.wet(px, y, pz)) {
                  return finish(s, age, glide, yaw, new double[]{px, y, pz}, "water");
               } else {
                  return !world.free(px, y - 0.01, pz)
                     ? finish(s, age, glide, yaw, new double[]{px, y, pz}, "landed")
                     : finish(s, age, glide, yaw, new double[]{px, y, pz}, glide >= p.glideTicks() ? "timeout" : null);
               }
            }
         }
      }
   }

   private static SkywardGaleRules.StepResult finish(SkywardGaleRules.State s, int age, int glide, double yaw, double[] pos, String reason) {
      SkywardGaleRules.State next = new SkywardGaleRules.State(s.phase(), age, glide, pos, yaw, s.base(), s.rise(), -1, null);
      return reason != null ? new SkywardGaleRules.StepResult(end(next, reason), reason) : new SkywardGaleRules.StepResult(next, null);
   }

   public static boolean fallImmune(SkywardGaleRules.State s, int age, boolean touchedGroundSinceEnd) {
      return fallImmune(s, age, touchedGroundSinceEnd, SkywardGaleRules.Params.DEFAULT);
   }

   public static boolean fallImmune(SkywardGaleRules.State s, int age, boolean touchedGroundSinceEnd, SkywardGaleRules.Params p) {
      return s.phase() != SkywardGaleRules.Phase.DONE || !touchedGroundSinceEnd && age - s.endedAt() <= p.graceTicks();
   }

   public static List<SkywardGaleRules.State> flatFlight(double rise) {
      SkywardGaleRules.World open = new SkywardGaleRules.World() {
         @Override
         public boolean free(double x, double y, double z) {
            return y >= 0.0;
         }

         @Override
         public boolean loaded(double x, double z) {
            return true;
         }

         @Override
         public boolean wet(double x, double y, double z) {
            return false;
         }
      };
      List<SkywardGaleRules.State> out = new ArrayList<>();
      out.add(begin(new double[]{0.0, 0.0, 0.0}, 180.0, rise));
      SkywardGaleRules.Input straight = new SkywardGaleRules.Input(180.0);

      while (out.get(out.size() - 1).phase() != SkywardGaleRules.Phase.DONE) {
         out.add(step(out.get(out.size() - 1), straight, open).state());
      }

      return out;
   }

   public static double[] flightAt(double castTick) {
      int gust = 20;
      int apex = 32;
      int land = apex + 80;
      double q = Math.max(0.0, Math.min((double)(land - gust), castTick - gust));
      int i = (int)Math.floor(q);
      double u = q - i;
      double[] a = flatPoint(i, apex - gust, land - gust);
      double[] b = flatPoint(i + 1, apex - gust, land - gust);
      return new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
   }

   private static double[] flatPoint(int n, int riseTicks, int totalTicks) {
      if (n <= 0) {
         return new double[]{0.0, 0.0, 0.0};
      } else if (n <= riseTicks) {
         double k = 1.0 - (double)n / riseTicks;
         return new double[]{0.0, 10.0 * (1.0 - k * k), 0.0};
      } else {
         int g = Math.min(n, totalTicks) - riseTicks;
         return new double[]{0.0, 10.0 - 0.125 * g, -0.6 * g};
      }
   }

   public record Input(double yaw, boolean brake, String interrupt) {
      public Input(double yaw) {
         this(yaw, false, null);
      }

      public Input(double yaw, boolean brake) {
         this(yaw, brake, null);
      }
   }

   public record Params(
      int windupTicks,
      double launchHeight,
      int launchTicks,
      double minRise,
      double headMargin,
      int glideTicks,
      double glideSpeed,
      double brakeSpeed,
      double sink,
      double turnDegPerTick,
      int graceTicks,
      double width,
      double height
   ) {
      public static final SkywardGaleRules.Params DEFAULT = new SkywardGaleRules.Params(20, 10.0, 12, 1.5, 0.2, 80, 0.6, 0.3, 0.125, 6.0, 60, 0.6, 1.8);
      public static final Codec<SkywardGaleRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("windupTicks").forGetter(SkywardGaleRules.Params::windupTicks),
               Codec.DOUBLE.fieldOf("launchHeight").forGetter(SkywardGaleRules.Params::launchHeight),
               Codec.INT.fieldOf("launchTicks").forGetter(SkywardGaleRules.Params::launchTicks),
               Codec.DOUBLE.fieldOf("minRise").forGetter(SkywardGaleRules.Params::minRise),
               Codec.DOUBLE.fieldOf("headMargin").forGetter(SkywardGaleRules.Params::headMargin),
               Codec.INT.fieldOf("glideTicks").forGetter(SkywardGaleRules.Params::glideTicks),
               Codec.DOUBLE.fieldOf("glideSpeed").forGetter(SkywardGaleRules.Params::glideSpeed),
               Codec.DOUBLE.fieldOf("brakeSpeed").forGetter(SkywardGaleRules.Params::brakeSpeed),
               Codec.DOUBLE.fieldOf("sink").forGetter(SkywardGaleRules.Params::sink),
               Codec.DOUBLE.fieldOf("turnDegPerTick").forGetter(SkywardGaleRules.Params::turnDegPerTick),
               Codec.INT.fieldOf("graceTicks").forGetter(SkywardGaleRules.Params::graceTicks),
               Codec.DOUBLE.fieldOf("width").forGetter(SkywardGaleRules.Params::width),
               Codec.DOUBLE.fieldOf("height").forGetter(SkywardGaleRules.Params::height)
            )
            .apply(i, SkywardGaleRules.Params::new)
      );
   }

   public static enum Phase {
      LAUNCH,
      GLIDE,
      DONE;
   }

   public record State(SkywardGaleRules.Phase phase, int age, int glide, double[] pos, double yaw, double base, double rise, int endedAt, String reason) {
   }

   public record StepResult(SkywardGaleRules.State state, String event) {
   }

   public interface World {
      boolean free(double var1, double var3, double var5);

      boolean loaded(double var1, double var3);

      boolean wet(double var1, double var3, double var5);
   }
}
