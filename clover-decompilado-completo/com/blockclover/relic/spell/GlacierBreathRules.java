package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class GlacierBreathRules {
   private static final double RAD = Math.PI / 180.0;
   private static final double CHEST = 0.7;

   private GlacierBreathRules() {
   }

   public static GlacierBreathRules.Timeline castTimeline(GlacierBreathRules.Params b) {
      return new GlacierBreathRules.Timeline(b.windupTicks(), b.windupTicks(), b.windupTicks() + b.channelTicks());
   }

   public static double wrapDeg(double a) {
      return ((a + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
   }

   public static double turnToward(double yaw, double wantedYaw, double rate) {
      double d = wrapDeg(wantedYaw - yaw);
      return wrapDeg(yaw + Math.max(-rate, Math.min(rate, d)));
   }

   public static GlacierBreathRules.Heading followLook(GlacierBreathRules.Heading heading, GlacierBreathRules.Heading look, double rate) {
      double dp = Math.max(-rate, Math.min(rate, look.pitch() - heading.pitch()));
      return new GlacierBreathRules.Heading(turnToward(heading.yaw(), look.yaw(), rate), Math.max(-90.0, Math.min(90.0, heading.pitch() + dp)));
   }

   public static double[] dirOf(GlacierBreathRules.Heading h) {
      double cp = Math.cos(h.pitch() * (Math.PI / 180.0));
      return new double[]{-Math.sin(h.yaw() * (Math.PI / 180.0)) * cp, -Math.sin(h.pitch() * (Math.PI / 180.0)), Math.cos(h.yaw() * (Math.PI / 180.0)) * cp};
   }

   public static double[] mouthOf(GlacierBreathRules.Body caster, GlacierBreathRules.Params b) {
      return new double[]{caster.pos()[0], caster.pos()[1] + b.mouthHeight(), caster.pos()[2]};
   }

   public static double sweepSpeed(double distance, GlacierBreathRules.Params b) {
      return distance * Math.tan(b.turnRateDegPerTick() * (Math.PI / 180.0));
   }

   public static boolean pointInCone(double[] mouth, double[] dir, double[] p, GlacierBreathRules.Params b) {
      double vx = p[0] - mouth[0];
      double vy = p[1] - mouth[1];
      double vz = p[2] - mouth[2];
      double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
      if (len > b.reach()) {
         return false;
      } else if (len < 1.0E-9) {
         return true;
      } else {
         double fwd = vx * dir[0] + vy * dir[1] + vz * dir[2];
         if (fwd <= 0.0) {
            return false;
         } else {
            double hLen = Math.hypot(dir[0], dir[2]);
            double rx = hLen > 1.0E-6 ? -dir[2] / hLen : 1.0;
            double rz = hLen > 1.0E-6 ? dir[0] / hLen : 0.0;
            double ux = -dir[1] * rz;
            double uz = dir[1] * rx;
            double side = vx * rx + vz * rz;
            double vert = vx * ux + vy * hLen + vz * uz;
            double tx = Math.tan(b.halfAngleDeg() * (Math.PI / 180.0));
            double ty = Math.tan(b.halfPitchDeg() * (Math.PI / 180.0));
            double sx = side / (fwd * tx);
            double sy = vert / (fwd * ty);
            return sx * sx + sy * sy <= 1.000000001;
         }
      }
   }

   public static boolean targetInside(
      GlacierBreathRules.Body caster,
      GlacierBreathRules.Heading heading,
      GlacierBreathRules.Body target,
      GlacierBreathRules.World world,
      GlacierBreathRules.Params b
   ) {
      if (!target.id().equals(caster.id()) && (world.isAlly() == null || !world.isAlly().test(target))) {
         double[] mouth = mouthOf(caster, b);
         double[] d = dirOf(heading);
         double[] f = target.pos();
         Double surface = world.surfaceAt() != null ? world.surfaceAt().apply((int)Math.floor(f[0]), (int)Math.floor(f[2])) : null;
         double low = surface == null ? f[1] : Math.max(f[1], surface);
         double high = f[1] + target.height();
         if (low > high) {
            return false;
         } else {
            double wx = f[0] - mouth[0];
            double wz = f[2] - mouth[2];
            double denom = 1.0 - d[1] * d[1];
            double y = denom < 1.0E-9 ? mouth[1] : mouth[1] + d[1] * (d[0] * wx + d[2] * wz) / denom;
            double[] p = new double[]{f[0], Math.max(low, Math.min(high, y)), f[2]};
            if (!pointInCone(mouth, d, p, b)) {
               return false;
            } else {
               double[] chest = new double[]{f[0], Math.max(low, f[1] + target.height() * 0.7), f[2]};
               return world.blocked() == null || !world.blocked().test(mouth, chest);
            }
         }
      } else {
         return false;
      }
   }

   public static boolean isFrozen(GlacierBreathRules.TargetState s, int tick) {
      return tick >= s.frozenFrom() && tick < s.frozenUntil();
   }

   public static GlacierBreathRules.StepResult stepTarget(
      GlacierBreathRules.TargetState state, boolean inside, int tick, boolean dodging, GlacierBreathRules.Params b
   ) {
      boolean hit = inside && !dodging;
      List<GlacierBreathRules.Event> events = new ArrayList<>();
      int streak = hit ? state.streak() + 1 : 0;
      double slow = hit ? Math.min(b.slowMax(), state.slow() + b.slowPerTick()) : Math.max(0.0, state.slow() - b.slowDecayPerTick());
      boolean froze = state.froze();
      int frozenFrom = state.frozenFrom();
      int frozenUntil = state.frozenUntil();
      if (hit && tick % b.damageEveryTicks() == 0) {
         events.add(GlacierBreathRules.Event.damage(b.damage()));
      }

      if (hit && !froze && streak >= b.freezeAfterTicks()) {
         froze = true;
         frozenFrom = tick + 1;
         frozenUntil = tick + 1 + b.freezeTicks();
         events.add(GlacierBreathRules.Event.freeze(frozenFrom, frozenUntil));
      }

      return new GlacierBreathRules.StepResult(new GlacierBreathRules.TargetState(streak, slow, froze, frozenFrom, frozenUntil), events);
   }

   public static GlacierBreathRules.ChannelResult channelTick(
      GlacierBreathRules.CastState cast,
      GlacierBreathRules.Body caster,
      GlacierBreathRules.Heading look,
      List<GlacierBreathRules.Body> targets,
      int tick,
      GlacierBreathRules.World world,
      Set<String> dodging,
      GlacierBreathRules.Params b
   ) {
      GlacierBreathRules.Heading heading = followLook(cast.heading(), look, b.turnRateDegPerTick());
      Map<String, GlacierBreathRules.TargetState> states = new HashMap<>(cast.states());
      List<GlacierBreathRules.CastEvent> events = new ArrayList<>();

      for (GlacierBreathRules.Body t : targets) {
         if (!t.id().equals(caster.id())) {
            GlacierBreathRules.TargetState cur = states.getOrDefault(t.id(), GlacierBreathRules.TargetState.FRESH);
            GlacierBreathRules.StepResult r = stepTarget(cur, targetInside(caster, heading, t, world, b), tick, dodging.contains(t.id()), b);
            states.put(t.id(), r.state());

            for (GlacierBreathRules.Event e : r.events()) {
               events.add(new GlacierBreathRules.CastEvent(t.id(), e));
            }
         }
      }

      return new GlacierBreathRules.ChannelResult(new GlacierBreathRules.CastState(heading, states), events);
   }

   public static List<GlacierBreathRules.FrostCell> frostCells(
      double[] mouth, GlacierBreathRules.Heading heading, BiFunction<Integer, Integer, Double> surfaceAt, GlacierBreathRules.Params b
   ) {
      double[] d = dirOf(heading);
      List<GlacierBreathRules.FrostCell> out = new ArrayList<>();
      int r = (int)Math.ceil(b.reach());
      int mx = (int)Math.floor(mouth[0]);
      int mz = (int)Math.floor(mouth[2]);

      for (int x = mx - r; x <= mx + r; x++) {
         for (int z = mz - r; z <= mz + r; z++) {
            Double y = surfaceAt.apply(x, z);
            if (y != null && pointInCone(mouth, d, new double[]{x + 0.5, y, z + 0.5}, b)) {
               out.add(new GlacierBreathRules.FrostCell(x, z, y));
            }
         }
      }

      return out;
   }

   public record Body(String id, double[] pos, double height) {
   }

   public record CastEvent(String id, GlacierBreathRules.Event event) {
   }

   public record CastState(GlacierBreathRules.Heading heading, Map<String, GlacierBreathRules.TargetState> states) {
   }

   public record ChannelResult(GlacierBreathRules.CastState cast, List<GlacierBreathRules.CastEvent> events) {
   }

   public record Event(GlacierBreathRules.EventType type, float amount, int from, int until) {
      public static GlacierBreathRules.Event damage(float amount) {
         return new GlacierBreathRules.Event(GlacierBreathRules.EventType.DAMAGE, amount, -1, -1);
      }

      public static GlacierBreathRules.Event freeze(int from, int until) {
         return new GlacierBreathRules.Event(GlacierBreathRules.EventType.FREEZE, 0.0F, from, until);
      }
   }

   public static enum EventType {
      DAMAGE,
      FREEZE;
   }

   public record FrostCell(int x, int z, double y) {
   }

   public record Heading(double yaw, double pitch) {
   }

   public record Params(
      int windupTicks,
      int channelTicks,
      double reach,
      double halfAngleDeg,
      double halfPitchDeg,
      double mouthHeight,
      float damage,
      int damageEveryTicks,
      double slowPerTick,
      double slowMax,
      double slowDecayPerTick,
      int freezeAfterTicks,
      int freezeTicks,
      double turnRateDegPerTick,
      int frostWaterTicks
   ) {
      public static final Codec<GlacierBreathRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("windupTicks").forGetter(GlacierBreathRules.Params::windupTicks),
               Codec.INT.fieldOf("channelTicks").forGetter(GlacierBreathRules.Params::channelTicks),
               Codec.DOUBLE.fieldOf("reach").forGetter(GlacierBreathRules.Params::reach),
               Codec.DOUBLE.fieldOf("halfAngleDeg").forGetter(GlacierBreathRules.Params::halfAngleDeg),
               Codec.DOUBLE.fieldOf("halfPitchDeg").forGetter(GlacierBreathRules.Params::halfPitchDeg),
               Codec.DOUBLE.fieldOf("mouthHeight").forGetter(GlacierBreathRules.Params::mouthHeight),
               Codec.FLOAT.fieldOf("damage").forGetter(GlacierBreathRules.Params::damage),
               Codec.INT.fieldOf("damageEveryTicks").forGetter(GlacierBreathRules.Params::damageEveryTicks),
               Codec.DOUBLE.fieldOf("slowPerTick").forGetter(GlacierBreathRules.Params::slowPerTick),
               Codec.DOUBLE.fieldOf("slowMax").forGetter(GlacierBreathRules.Params::slowMax),
               Codec.DOUBLE.fieldOf("slowDecayPerTick").forGetter(GlacierBreathRules.Params::slowDecayPerTick),
               Codec.INT.fieldOf("freezeAfterTicks").forGetter(GlacierBreathRules.Params::freezeAfterTicks),
               Codec.INT.fieldOf("freezeTicks").forGetter(GlacierBreathRules.Params::freezeTicks),
               Codec.DOUBLE.fieldOf("turnRateDegPerTick").forGetter(GlacierBreathRules.Params::turnRateDegPerTick),
               Codec.INT.fieldOf("frostWaterTicks").forGetter(GlacierBreathRules.Params::frostWaterTicks)
            )
            .apply(i, GlacierBreathRules.Params::new)
      );
   }

   public record StepResult(GlacierBreathRules.TargetState state, List<GlacierBreathRules.Event> events) {
   }

   public record TargetState(int streak, double slow, boolean froze, int frozenFrom, int frozenUntil) {
      public static final GlacierBreathRules.TargetState FRESH = new GlacierBreathRules.TargetState(0, 0.0, false, -1, -1);
   }

   public record Timeline(int windup, int channelStart, int channelEnd) {
   }

   public record World(BiPredicate<double[], double[]> blocked, Predicate<GlacierBreathRules.Body> isAlly, BiFunction<Integer, Integer, Double> surfaceAt) {
      public static final GlacierBreathRules.World OPEN = new GlacierBreathRules.World((a, b) -> false, b -> false, (x, z) -> null);
   }
}
