package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;

public final class RequiemOfEchoesRules {
   private RequiemOfEchoesRules() {
   }

   public static boolean silenceBlocks(RequiemOfEchoesRules.Action action) {
      return action == RequiemOfEchoesRules.Action.CAST;
   }

   public static List<RequiemOfEchoesRules.RingTiming> ringTimeline(RequiemOfEchoesRules.Params b) {
      List<RequiemOfEchoesRules.RingTiming> out = new ArrayList<>(b.radii().size());

      for (int ring = 0; ring < b.radii().size(); ring++) {
         double radius = b.radii().get(ring);
         int burstAt = b.windupTicks() + ring * b.ringEveryTicks();
         int endAt = burstAt + (int)Math.ceil(radius / b.speed());
         out.add(new RequiemOfEchoesRules.RingTiming(ring, radius, burstAt - b.warnTicks(), burstAt, endAt));
      }

      return out;
   }

   public static RequiemOfEchoesRules.RootWindow rootWindow(RequiemOfEchoesRules.Params b) {
      List<RequiemOfEchoesRules.RingTiming> t = ringTimeline(b);
      return new RequiemOfEchoesRules.RootWindow(t.getFirst().warnAt(), t.getLast().burstAt());
   }

   public static Double frontAt(int ring, int tick, RequiemOfEchoesRules.Params b) {
      List<RequiemOfEchoesRules.RingTiming> tl = ringTimeline(b);
      if (ring >= 0 && ring < tl.size()) {
         RequiemOfEchoesRules.RingTiming t = tl.get(ring);
         return tick > t.burstAt() && tick <= t.endAt() ? Math.min(t.radius(), (tick - t.burstAt()) * b.speed()) : null;
      } else {
         return null;
      }
   }

   public static double[] sweptBand(int ring, int tick, RequiemOfEchoesRules.Params b) {
      Double front = frontAt(ring, tick, b);
      return front == null ? null : new double[]{Math.max(0.0, front - b.speed() - b.thickness()), front};
   }

   public static int[] touchWindow(int ring, double distance, RequiemOfEchoesRules.Params b) {
      RequiemOfEchoesRules.RingTiming t = ringTimeline(b).get(ring);
      int first = -1;
      int last = -1;

      for (int tick = t.burstAt() + 1; tick <= t.endAt(); tick++) {
         double[] band = sweptBand(ring, tick, b);
         if (band != null && distance >= band[0] && distance <= band[1]) {
            if (first < 0) {
               first = tick;
            }

            last = tick;
         }
      }

      return first < 0 ? null : new int[]{first, last};
   }

   public static int ringsReaching(double distance, RequiemOfEchoesRules.Params b) {
      int count = 0;

      for (double r : b.radii()) {
         if (distance <= r) {
            count++;
         }
      }

      return count;
   }

   public static double longestSolidRun(double[] from, double[] to, RequiemOfEchoesRules.SolidAt solidAt, double step) {
      double dx = to[0] - from[0];
      double dy = to[1] - from[1];
      double dz = to[2] - from[2];
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      int n = Math.max(1, (int)Math.ceil(len / step));
      double run = 0.0;
      double best = 0.0;

      for (int i = 0; i <= n; i++) {
         double u = (double)i / n;
         int bx = (int)Math.floor(from[0] + dx * u);
         int by = (int)Math.floor(from[1] + dy * u);
         int bz = (int)Math.floor(from[2] + dz * u);
         if (solidAt.isSolid(bx, by, bz)) {
            run += len / n;
            if (run > best) {
               best = run;
            }
         } else {
            run = 0.0;
         }
      }

      return best;
   }

   public static double longestSolidRun(double[] from, double[] to, RequiemOfEchoesRules.SolidAt solidAt) {
      return longestSolidRun(from, to, solidAt, 0.125);
   }

   public static boolean reaches(double[] centre, RequiemOfEchoesRules.Body target, RequiemOfEchoesRules.World world, RequiemOfEchoesRules.Params b) {
      double y = target.pos()[1];
      if (y > centre[1] + b.reachUp() || y + target.height() < centre[1] - b.reachDown()) {
         return false;
      } else if (world.solidAt() == null) {
         return true;
      } else {
         double[] from = new double[]{centre[0], centre[1] + 1.0, centre[2]};
         double[] to = new double[]{target.pos()[0], y + b.chest() * target.height(), target.pos()[2]};
         return longestSolidRun(from, to, world.solidAt()) < b.wallBlocks() - 0.25;
      }
   }

   public static double drawHeightAt(int x, int z, RequiemOfEchoesRules.World world) {
      Double surf = world.surfaceAt() != null ? world.surfaceAt().apply(x, z) : null;
      return surf != null ? surf : world.groundAt().apply(x, z);
   }

   public static RequiemOfEchoesRules.CastState beginCast(RequiemOfEchoesRules.Body caster, int tick) {
      return new RequiemOfEchoesRules.CastState(caster.id(), tick);
   }

   public static void cancelCast(RequiemOfEchoesRules.CastState state, int tick, RequiemOfEchoesRules.Params b) {
      int t = tick - state.startTick;
      state.cancelled = true;
      state.live.clear();

      for (RequiemOfEchoesRules.RingTiming r : ringTimeline(b)) {
         if (r.burstAt() <= t) {
            state.live.add(r.ring());
         }
      }
   }

   public static boolean isSilenced(RequiemOfEchoesRules.CastState state, String id, int tick) {
      RequiemOfEchoesRules.TargetEntry e = state.targets.get(id);
      return e != null && e.silencedUntil > tick;
   }

   public static boolean mayAct(RequiemOfEchoesRules.CastState state, String id, RequiemOfEchoesRules.Action action, int tick) {
      return !silenceBlocks(action) || !isSilenced(state, id, tick);
   }

   public static List<RequiemOfEchoesRules.Event> stepCast(
      RequiemOfEchoesRules.CastState state,
      int tick,
      RequiemOfEchoesRules.Body caster,
      List<RequiemOfEchoesRules.Body> targets,
      RequiemOfEchoesRules.World world,
      RequiemOfEchoesRules.Params b
   ) {
      int t = tick - state.startTick;
      List<RequiemOfEchoesRules.Event> events = new ArrayList<>();
      List<RequiemOfEchoesRules.RingTiming> rings = ringTimeline(b);
      if (state.centre == null && t >= rings.getFirst().warnAt() && !state.cancelled) {
         state.centre = new double[]{caster.pos()[0], caster.pos()[1], caster.pos()[2]};
      }

      for (RequiemOfEchoesRules.RingTiming r : rings) {
         if (!state.cancelled || state.live.contains(r.ring())) {
            if (t == r.warnAt()) {
               events.add(RequiemOfEchoesRules.Event.warn(r.ring(), r.radius(), state.centre));
            }

            if (t == r.burstAt()) {
               events.add(RequiemOfEchoesRules.Event.burst(r.ring()));
            }

            double[] band = sweptBand(r.ring(), t, b);
            if (band != null) {
               for (RequiemOfEchoesRules.Body target : targets) {
                  if (!target.id().equals(state.casterId) && (world.isAlly() == null || !world.isAlly().test(target))) {
                     RequiemOfEchoesRules.TargetEntry e = state.targets.computeIfAbsent(target.id(), k -> new RequiemOfEchoesRules.TargetEntry());
                     if (!e.done.contains(r.ring())) {
                        double d = Math.hypot(target.pos()[0] - state.centre[0], target.pos()[2] - state.centre[2]);
                        if (!(d < band[0]) && !(d > band[1]) && !target.dodging() && reaches(state.centre, target, world, b)) {
                           e.done.add(r.ring());
                           e.hits++;
                           events.add(RequiemOfEchoesRules.Event.hit(target.id(), r.ring(), b.damage()));
                           if (e.hits == b.silenceAfterHits()) {
                              e.silencedUntil = tick + b.silenceTicks();
                              events.add(RequiemOfEchoesRules.Event.silence(target.id(), e.silencedUntil));
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return events;
   }

   public static boolean castDone(RequiemOfEchoesRules.CastState state, int tick, RequiemOfEchoesRules.Params b) {
      return tick - state.startTick > ringTimeline(b).getLast().endAt();
   }

   public static enum Action {
      CAST,
      MELEE,
      DODGE,
      MOVE;
   }

   public record Body(String id, double[] pos, double height, boolean dodging) {
      public Body(String id, double[] pos, double height) {
         this(id, pos, height, false);
      }
   }

   public static final class CastState {
      public final String casterId;
      public final int startTick;
      public double[] centre;
      public boolean cancelled;
      public final Set<Integer> live = new HashSet<>();
      public final Map<String, RequiemOfEchoesRules.TargetEntry> targets = new HashMap<>();

      public CastState(String casterId, int startTick) {
         this.casterId = casterId;
         this.startTick = startTick;
      }
   }

   public record Event(RequiemOfEchoesRules.EventType type, String id, int ring, double radius, double[] centre, float damage, int until) {
      public static RequiemOfEchoesRules.Event warn(int ring, double radius, double[] centre) {
         return new RequiemOfEchoesRules.Event(RequiemOfEchoesRules.EventType.WARN, null, ring, radius, centre, 0.0F, -1);
      }

      public static RequiemOfEchoesRules.Event burst(int ring) {
         return new RequiemOfEchoesRules.Event(RequiemOfEchoesRules.EventType.BURST, null, ring, 0.0, null, 0.0F, -1);
      }

      public static RequiemOfEchoesRules.Event hit(String id, int ring, float damage) {
         return new RequiemOfEchoesRules.Event(RequiemOfEchoesRules.EventType.HIT, id, ring, 0.0, null, damage, -1);
      }

      public static RequiemOfEchoesRules.Event silence(String id, int until) {
         return new RequiemOfEchoesRules.Event(RequiemOfEchoesRules.EventType.SILENCE, id, -1, 0.0, null, 0.0F, until);
      }
   }

   public static enum EventType {
      WARN,
      BURST,
      HIT,
      SILENCE;
   }

   public record Params(
      int windupTicks,
      List<Double> radii,
      int ringEveryTicks,
      int warnTicks,
      double speed,
      double thickness,
      float damage,
      int silenceAfterHits,
      int silenceTicks,
      double reachUp,
      double reachDown,
      double wallBlocks,
      double chest
   ) {
      public static final Codec<RequiemOfEchoesRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("windupTicks").forGetter(RequiemOfEchoesRules.Params::windupTicks),
               Codec.DOUBLE.listOf().fieldOf("radii").forGetter(RequiemOfEchoesRules.Params::radii),
               Codec.INT.fieldOf("ringEveryTicks").forGetter(RequiemOfEchoesRules.Params::ringEveryTicks),
               Codec.INT.fieldOf("warnTicks").forGetter(RequiemOfEchoesRules.Params::warnTicks),
               Codec.DOUBLE.fieldOf("speed").forGetter(RequiemOfEchoesRules.Params::speed),
               Codec.DOUBLE.fieldOf("thickness").forGetter(RequiemOfEchoesRules.Params::thickness),
               Codec.FLOAT.fieldOf("damage").forGetter(RequiemOfEchoesRules.Params::damage),
               Codec.INT.fieldOf("silenceAfterHits").forGetter(RequiemOfEchoesRules.Params::silenceAfterHits),
               Codec.INT.fieldOf("silenceTicks").forGetter(RequiemOfEchoesRules.Params::silenceTicks),
               Codec.DOUBLE.fieldOf("reachUp").forGetter(RequiemOfEchoesRules.Params::reachUp),
               Codec.DOUBLE.fieldOf("reachDown").forGetter(RequiemOfEchoesRules.Params::reachDown),
               Codec.DOUBLE.fieldOf("wallBlocks").forGetter(RequiemOfEchoesRules.Params::wallBlocks),
               Codec.DOUBLE.fieldOf("chest").forGetter(RequiemOfEchoesRules.Params::chest)
            )
            .apply(i, RequiemOfEchoesRules.Params::new)
      );
   }

   public record RingTiming(int ring, double radius, int warnAt, int burstAt, int endAt) {
   }

   public record RootWindow(int from, int until) {
   }

   @FunctionalInterface
   public interface SolidAt {
      boolean isSolid(int var1, int var2, int var3);
   }

   public static final class TargetEntry {
      public int hits;
      public final Set<Integer> done = new HashSet<>();
      public int silencedUntil = -1;
   }

   public record World(
      Predicate<RequiemOfEchoesRules.Body> isAlly,
      RequiemOfEchoesRules.SolidAt solidAt,
      BiFunction<Integer, Integer, Double> surfaceAt,
      BiFunction<Integer, Integer, Double> groundAt
   ) {
      public static final RequiemOfEchoesRules.World OPEN = new RequiemOfEchoesRules.World(b -> false, null, (x, z) -> null, (x, z) -> 0.0);
   }
}
