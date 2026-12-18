package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class MurmurationRules {
   private MurmurationRules() {
   }

   private static double dist3(double[] a, double[] b) {
      double dx = a[0] - b[0];
      double dy = a[1] - b[1];
      double dz = a[2] - b[2];
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private static double distXZ(double[] a, double[] b) {
      return Math.hypot(a[0] - b[0], a[2] - b[2]);
   }

   public static MurmurationRules.SegDist pointToSegmentXZ(double[] p, double[] a, double[] b) {
      double dx = b[0] - a[0];
      double dz = b[2] - a[2];
      double len2 = dx * dx + dz * dz;
      if (len2 < 1.0E-9) {
         return new MurmurationRules.SegDist(distXZ(p, a), 0.0);
      } else {
         double u = Math.max(0.0, Math.min(1.0, ((p[0] - a[0]) * dx + (p[2] - a[2]) * dz) / len2));
         return new MurmurationRules.SegDist(Math.hypot(p[0] - (a[0] + dx * u), p[2] - (a[2] + dz * u)), u);
      }
   }

   public static MurmurationRules.Timeline passTimeline(int flightTicks, MurmurationRules.Params m) {
      int orbitStart = m.windupTicks();
      int launchAt = orbitStart + m.orbitTicks();
      int firstGather = launchAt + flightTicks;
      List<MurmurationRules.PassTiming> passes = new ArrayList<>(m.passes());
      int stride = m.passStride();

      for (int i = 0; i < m.passes(); i++) {
         int gatherAt = firstGather + i * stride;
         int lockAt = gatherAt + m.gatherTicks();
         int swoopEnd = lockAt + m.swoopTicks();
         int hitAt = lockAt + m.swoopTicks() / 2;
         int pullupEnd = swoopEnd + m.pullupTicks();
         passes.add(new MurmurationRules.PassTiming(i, gatherAt, lockAt, hitAt, swoopEnd, pullupEnd));
      }

      return new MurmurationRules.Timeline(orbitStart, launchAt, firstGather, passes, passes.getLast().pullupEnd() + m.scatterTicks());
   }

   public static MurmurationRules.CastState beginCast(MurmurationRules.Body caster, int tick, MurmurationRules.Params m) {
      return new MurmurationRules.CastState(caster.id(), tick, m.batCount());
   }

   public static boolean canCatchProjectile(
      MurmurationRules.CastState state, MurmurationRules.Body caster, MurmurationRules.Projectile proj, MurmurationRules.World world, MurmurationRules.Params m
   ) {
      if (state.phase != MurmurationRules.Phase.ORBIT || state.catches >= m.maxCatches() || state.bats < m.batsPerCatch()) {
         return false;
      } else if (proj != null && !state.casterId.equals(proj.ownerId()) && !state.caughtIds.contains(proj.id())) {
         if (!proj.isAlly() && (proj.ownerId() == null || world.isAllyId() == null || !world.isAllyId().test(proj.ownerId()))) {
            double d = distXZ(proj.pos(), caster.pos());
            double dy = proj.pos()[1] - caster.pos()[1];
            return d <= m.orbitRadius() && dy >= m.orbitHeightMin() && dy <= m.orbitHeightMax();
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static double[] approachOffset(int passIndex, double[] aimDir) {
      double fLen = Math.hypot(aimDir[0], aimDir[2]);
      double fx = fLen > 1.0E-6 ? aimDir[0] / fLen : 0.0;
      double fz = fLen > 1.0E-6 ? aimDir[2] / fLen : -1.0;
      double rx = -fz;

      return switch (passIndex % 3) {
         case 0 -> new double[]{-0.65 * fx - 0.76 * rx, -0.65 * fz - 0.76 * fx};
         case 1 -> new double[]{-0.65 * fx + 0.76 * rx, -0.65 * fz + 0.76 * fx};
         default -> new double[]{0.72 * fx - 0.69 * rx, 0.72 * fz - 0.69 * fx};
      };
   }

   public static MurmurationRules.Body selectTarget(
      MurmurationRules.Body caster, MurmurationRules.Aim aim, List<MurmurationRules.Body> targets, MurmurationRules.World world, MurmurationRules.Params m
   ) {
      if (aim != null && aim.dir() != null) {
         double dLen = Math.sqrt(aim.dir()[0] * aim.dir()[0] + aim.dir()[1] * aim.dir()[1] + aim.dir()[2] * aim.dir()[2]);
         if (dLen == 0.0) {
            dLen = 1.0;
         }

         double[] dir = new double[]{aim.dir()[0] / dLen, aim.dir()[1] / dLen, aim.dir()[2] / dLen};
         double[] origin = aim.origin() != null ? aim.origin() : new double[]{caster.pos()[0], caster.pos()[1] + 1.5, caster.pos()[2]};
         MurmurationRules.Body best = null;
         double bestScore = Double.POSITIVE_INFINITY;

         for (MurmurationRules.Body t : targets) {
            if (!t.id().equals(caster.id()) && (world.isAllyId() == null || !world.isAllyId().test(t.id()))) {
               double[] chest = new double[]{t.pos()[0], t.pos()[1] + t.height() * 0.6, t.pos()[2]};
               double vx = chest[0] - origin[0];
               double vy = chest[1] - origin[1];
               double vz = chest[2] - origin[2];
               double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
               if (!(dist > m.maxRange()) && !(dist < 0.25)) {
                  double along = vx * dir[0] + vy * dir[1] + vz * dir[2];
                  if (!(along <= 0.0)) {
                     double px = vx - dir[0] * along;
                     double py = vy - dir[1] * along;
                     double pz = vz - dir[2] * along;
                     double perp = Math.sqrt(px * px + py * py + pz * pz);
                     if (!(perp > Math.max(2.2, along * 0.42)) && (world.blocked() == null || !world.blocked().test(origin, chest))) {
                        double score = perp + dist * 0.08;
                        if (score < bestScore) {
                           bestScore = score;
                           best = t;
                        }
                     }
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   public static List<MurmurationRules.Event> stepCast(
      MurmurationRules.CastState state,
      int tick,
      MurmurationRules.Body caster,
      MurmurationRules.Aim aim,
      List<MurmurationRules.Body> targets,
      List<MurmurationRules.Projectile> projectiles,
      MurmurationRules.World world,
      MurmurationRules.Params m
   ) {
      int t = tick - state.startTick;
      List<MurmurationRules.Event> events = new ArrayList<>();
      if (state.phase != MurmurationRules.Phase.DONE && !state.cancelled) {
         if (state.phase == MurmurationRules.Phase.WINDUP) {
            if (t < m.windupTicks()) {
               return events;
            }

            state.phase = MurmurationRules.Phase.ORBIT;
            events.add(MurmurationRules.Event.orbitStart(state.bats));
         }

         if (state.phase == MurmurationRules.Phase.ORBIT) {
            for (MurmurationRules.Projectile p : projectiles) {
               if (canCatchProjectile(state, caster, p, world, m)) {
                  state.caughtIds.add(p.id());
                  state.catches++;
                  state.bats = Math.max(m.batCount() - m.maxCatches() * m.batsPerCatch(), state.bats - m.batsPerCatch());
                  events.add(MurmurationRules.Event.catchProj(p.id(), state.bats));
               }
            }

            if (t >= m.windupTicks() + m.orbitTicks()) {
               MurmurationRules.Body picked = selectTarget(caster, aim, targets, world, m);
               if (picked != null) {
                  state.targetId = picked.id();
                  state.targetPos = (double[])picked.pos().clone();
               } else {
                  double[] dir = aim != null && aim.dir() != null ? aim.dir() : new double[]{0.0, 0.0, -1.0};
                  double hLen = Math.hypot(dir[0], dir[2]);
                  if (hLen == 0.0) {
                     hLen = 1.0;
                  }

                  double dx = dir[0] / hLen;
                  double dz = dir[2] / hLen;
                  double[] origin = aim != null && aim.origin() != null ? aim.origin() : new double[]{caster.pos()[0], caster.pos()[1] + 1.5, caster.pos()[2]};
                  double d = Math.min(m.maxRange(), 9.0);
                  if (world.blocked() != null) {
                     for (int step = 1; step <= d; step++) {
                        if (world.blocked().test(origin, new double[]{caster.pos()[0] + dx * step, origin[1], caster.pos()[2] + dz * step})) {
                           d = Math.max(1.0, step - 1.0);
                           break;
                        }
                     }
                  }

                  double px = caster.pos()[0] + dx * d;
                  double pz = caster.pos()[2] + dz * d;
                  double py = world.groundAt() != null ? world.groundAt().apply(px, pz) : caster.pos()[1];
                  state.targetId = null;
                  state.targetPos = new double[]{px, py, pz};
               }

               double dist = dist3(caster.pos(), state.targetPos);
               state.flightTicks = Math.max(4, Math.min(16, (int)Math.round(dist / m.flightSpeed())));
               state.flightEndTick = tick + state.flightTicks;
               state.phase = MurmurationRules.Phase.FLIGHT;
               events.add(MurmurationRules.Event.launch(state.targetId, (double[])state.targetPos.clone(), state.flightTicks, state.bats));
            }

            return events;
         } else {
            MurmurationRules.Body liveTarget = null;
            if (state.targetId != null) {
               for (MurmurationRules.Body x : targets) {
                  if (x.id().equals(state.targetId) && (world.isAllyId() == null || !world.isAllyId().test(x.id()))) {
                     liveTarget = x;
                     break;
                  }
               }
            }

            if (state.phase == MurmurationRules.Phase.FLIGHT) {
               if (liveTarget != null) {
                  state.targetPos = (double[])liveTarget.pos().clone();
               }

               if (tick < state.flightEndTick) {
                  return events;
               }

               state.phase = MurmurationRules.Phase.PASSES;
               state.passIndex = 0;
               state.passStartTick = tick;
               state.swoopLine = null;
               state.hitThisPass.clear();
            }

            if (state.phase == MurmurationRules.Phase.PASSES) {
               int dt = tick - state.passStartTick;
               int stride = m.passStride();
               if (dt == 0) {
                  if (liveTarget != null) {
                     state.targetPos = (double[])liveTarget.pos().clone();
                  }

                  double[] aimDir = new double[]{state.targetPos[0] - caster.pos()[0], 0.0, state.targetPos[2] - caster.pos()[2]};
                  double[] off = approachOffset(state.passIndex, aimDir);
                  double ox = off[0];
                  double oz = off[1];
                  double[] from = new double[]{state.targetPos[0] + ox * 3.4, state.targetPos[1] + 2.65, state.targetPos[2] + oz * 3.4};
                  double[] to = new double[]{state.targetPos[0] - ox * 2.9, state.targetPos[1] + 1.25, state.targetPos[2] - oz * 2.9};
                  state.swoopLine = new MurmurationRules.SwoopLine(from, to, state.targetPos[1] + 0.9);
                  state.hitThisPass.clear();
                  events.add(MurmurationRules.Event.gather(state.passIndex, from, to, m.gatherTicks()));
               }

               if (dt == m.gatherTicks()) {
                  events.add(MurmurationRules.Event.swoop(state.passIndex, state.swoopLine.from(), state.swoopLine.to()));
               }

               if (dt >= m.gatherTicks() && dt < m.gatherTicks() + m.swoopTicks() && state.swoopLine != null) {
                  double[] from = state.swoopLine.from();
                  double[] to = state.swoopLine.to();
                  double y = state.swoopLine.y();
                  double u0 = (double)(dt - m.gatherTicks()) / m.swoopTicks();
                  double u1 = (double)(dt - m.gatherTicks() + 1) / m.swoopTicks();
                  double[] segA = new double[]{from[0] + (to[0] - from[0]) * u0, y, from[2] + (to[2] - from[2]) * u0};
                  double[] segB = new double[]{from[0] + (to[0] - from[0]) * u1, y, from[2] + (to[2] - from[2]) * u1};

                  for (MurmurationRules.Body foe : targets) {
                     if (!foe.id().equals(state.casterId)
                        && (world.isAllyId() == null || !world.isAllyId().test(foe.id()))
                        && !state.hitThisPass.contains(foe.id())
                        && !foe.dodging()) {
                        Double surf = world.surfaceAt() != null ? world.surfaceAt().apply((int)Math.floor(foe.pos()[0]), (int)Math.floor(foe.pos()[2])) : null;
                        if (surf == null || !(foe.pos()[1] + foe.height() <= surf + 0.1)) {
                           double foeMidY = foe.pos()[1] + foe.height() * 0.5;
                           if (!(Math.abs(foeMidY - y) > m.swoopReachY()) && !(pointToSegmentXZ(foe.pos(), segA, segB).dist() > m.swoopRadius())) {
                              double[] chest = new double[]{foe.pos()[0], foe.pos()[1] + foe.height() * 0.65, foe.pos()[2]};
                              if (world.blocked() == null || !world.blocked().test(from, chest)) {
                                 state.hitThisPass.add(foe.id());
                                 events.add(MurmurationRules.Event.hit(foe.id(), state.passIndex, m.passDamage()));
                              }
                           }
                        }
                     }
                  }
               }

               if (dt + 1 >= stride) {
                  state.passIndex++;
                  if (state.passIndex >= m.passes()) {
                     state.phase = MurmurationRules.Phase.DONE;
                     events.add(MurmurationRules.Event.scatter());
                  } else {
                     state.passStartTick = tick + 1;
                     state.swoopLine = null;
                  }
               }
            }

            return events;
         }
      } else {
         return events;
      }
   }

   public static boolean castDone(MurmurationRules.CastState state) {
      return state.phase == MurmurationRules.Phase.DONE || state.cancelled;
   }

   public record Aim(double[] origin, double[] dir) {
   }

   public record Body(String id, double[] pos, double height, boolean dodging) {
      public Body(String id, double[] pos, double height) {
         this(id, pos, height, false);
      }
   }

   public static final class CastState {
      public final String casterId;
      public final int startTick;
      public MurmurationRules.Phase phase = MurmurationRules.Phase.WINDUP;
      public int bats;
      public int catches;
      public final Set<String> caughtIds = new HashSet<>();
      public String targetId;
      public double[] targetPos;
      public int flightTicks;
      public int flightEndTick = -1;
      public int passIndex;
      public int passStartTick = -1;
      public MurmurationRules.SwoopLine swoopLine;
      public final Set<String> hitThisPass = new HashSet<>();
      public boolean cancelled;

      public CastState(String casterId, int startTick, int batCount) {
         this.casterId = casterId;
         this.startTick = startTick;
         this.bats = batCount;
      }
   }

   public record Event(MurmurationRules.EventType type, String id, int pass, int bats, int flightTicks, int warnTicks, double[] from, double[] to, float damage) {
      public static MurmurationRules.Event orbitStart(int bats) {
         return new MurmurationRules.Event(MurmurationRules.EventType.ORBIT_START, null, -1, bats, 0, 0, null, null, 0.0F);
      }

      public static MurmurationRules.Event catchProj(String projectileId, int batsLeft) {
         return new MurmurationRules.Event(MurmurationRules.EventType.CATCH, projectileId, -1, batsLeft, 0, 0, null, null, 0.0F);
      }

      public static MurmurationRules.Event launch(String targetId, double[] point, int flightTicks, int bats) {
         return new MurmurationRules.Event(MurmurationRules.EventType.LAUNCH, targetId, -1, bats, flightTicks, 0, point, null, 0.0F);
      }

      public static MurmurationRules.Event gather(int pass, double[] from, double[] to, int warnTicks) {
         return new MurmurationRules.Event(MurmurationRules.EventType.GATHER, null, pass, 0, 0, warnTicks, from, to, 0.0F);
      }

      public static MurmurationRules.Event swoop(int pass, double[] from, double[] to) {
         return new MurmurationRules.Event(MurmurationRules.EventType.SWOOP, null, pass, 0, 0, 0, from, to, 0.0F);
      }

      public static MurmurationRules.Event hit(String id, int pass, float damage) {
         return new MurmurationRules.Event(MurmurationRules.EventType.HIT, id, pass, 0, 0, 0, null, null, damage);
      }

      public static MurmurationRules.Event scatter() {
         return new MurmurationRules.Event(MurmurationRules.EventType.SCATTER, null, -1, 0, 0, 0, null, null, 0.0F);
      }
   }

   public static enum EventType {
      ORBIT_START,
      CATCH,
      LAUNCH,
      GATHER,
      SWOOP,
      HIT,
      SCATTER;
   }

   public record Params(
      int windupTicks,
      int batCount,
      int orbitTicks,
      double orbitRadius,
      double orbitHeightMin,
      double orbitHeightMax,
      int maxCatches,
      int batsPerCatch,
      double maxRange,
      double flightSpeed,
      int passes,
      float passDamage,
      int gatherTicks,
      int swoopTicks,
      int pullupTicks,
      double swoopRadius,
      double swoopReachY,
      int scatterTicks
   ) {
      public static final Codec<MurmurationRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               MurmurationRules.Params.OrbitPart.CODEC
                  .forGetter(
                     p -> new MurmurationRules.Params.OrbitPart(
                        p.windupTicks,
                        p.batCount,
                        p.orbitTicks,
                        p.orbitRadius,
                        p.orbitHeightMin,
                        p.orbitHeightMax,
                        p.maxCatches,
                        p.batsPerCatch,
                        p.maxRange,
                        p.flightSpeed
                     )
                  ),
               MurmurationRules.Params.PassPart.CODEC
                  .forGetter(
                     p -> new MurmurationRules.Params.PassPart(
                        p.passes, p.passDamage, p.gatherTicks, p.swoopTicks, p.pullupTicks, p.swoopRadius, p.swoopReachY, p.scatterTicks
                     )
                  )
            )
            .apply(
               i,
               (o, s) -> new MurmurationRules.Params(
                  o.windupTicks,
                  o.batCount,
                  o.orbitTicks,
                  o.orbitRadius,
                  o.orbitHeightMin,
                  o.orbitHeightMax,
                  o.maxCatches,
                  o.batsPerCatch,
                  o.maxRange,
                  o.flightSpeed,
                  s.passes,
                  s.passDamage,
                  s.gatherTicks,
                  s.swoopTicks,
                  s.pullupTicks,
                  s.swoopRadius,
                  s.swoopReachY,
                  s.scatterTicks
               )
            )
      );

      public int passStride() {
         return this.gatherTicks + this.swoopTicks + this.pullupTicks;
      }

      private record OrbitPart(
         int windupTicks,
         int batCount,
         int orbitTicks,
         double orbitRadius,
         double orbitHeightMin,
         double orbitHeightMax,
         int maxCatches,
         int batsPerCatch,
         double maxRange,
         double flightSpeed
      ) {
         static final MapCodec<MurmurationRules.Params.OrbitPart> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                  Codec.INT.fieldOf("windupTicks").forGetter(MurmurationRules.Params.OrbitPart::windupTicks),
                  Codec.INT.fieldOf("batCount").forGetter(MurmurationRules.Params.OrbitPart::batCount),
                  Codec.INT.fieldOf("orbitTicks").forGetter(MurmurationRules.Params.OrbitPart::orbitTicks),
                  Codec.DOUBLE.fieldOf("orbitRadius").forGetter(MurmurationRules.Params.OrbitPart::orbitRadius),
                  Codec.DOUBLE.fieldOf("orbitHeightMin").forGetter(MurmurationRules.Params.OrbitPart::orbitHeightMin),
                  Codec.DOUBLE.fieldOf("orbitHeightMax").forGetter(MurmurationRules.Params.OrbitPart::orbitHeightMax),
                  Codec.INT.fieldOf("maxCatches").forGetter(MurmurationRules.Params.OrbitPart::maxCatches),
                  Codec.INT.fieldOf("batsPerCatch").forGetter(MurmurationRules.Params.OrbitPart::batsPerCatch),
                  Codec.DOUBLE.fieldOf("maxRange").forGetter(MurmurationRules.Params.OrbitPart::maxRange),
                  Codec.DOUBLE.fieldOf("flightSpeed").forGetter(MurmurationRules.Params.OrbitPart::flightSpeed)
               )
               .apply(i, MurmurationRules.Params.OrbitPart::new)
         );
      }

      private record PassPart(
         int passes, float passDamage, int gatherTicks, int swoopTicks, int pullupTicks, double swoopRadius, double swoopReachY, int scatterTicks
      ) {
         static final MapCodec<MurmurationRules.Params.PassPart> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                  Codec.INT.fieldOf("passes").forGetter(MurmurationRules.Params.PassPart::passes),
                  Codec.FLOAT.fieldOf("passDamage").forGetter(MurmurationRules.Params.PassPart::passDamage),
                  Codec.INT.fieldOf("gatherTicks").forGetter(MurmurationRules.Params.PassPart::gatherTicks),
                  Codec.INT.fieldOf("swoopTicks").forGetter(MurmurationRules.Params.PassPart::swoopTicks),
                  Codec.INT.fieldOf("pullupTicks").forGetter(MurmurationRules.Params.PassPart::pullupTicks),
                  Codec.DOUBLE.fieldOf("swoopRadius").forGetter(MurmurationRules.Params.PassPart::swoopRadius),
                  Codec.DOUBLE.fieldOf("swoopReachY").forGetter(MurmurationRules.Params.PassPart::swoopReachY),
                  Codec.INT.fieldOf("scatterTicks").forGetter(MurmurationRules.Params.PassPart::scatterTicks)
               )
               .apply(i, MurmurationRules.Params.PassPart::new)
         );
      }
   }

   public record PassTiming(int pass, int gatherAt, int lockAt, int hitAt, int swoopEnd, int pullupEnd) {
   }

   public static enum Phase {
      WINDUP,
      ORBIT,
      FLIGHT,
      PASSES,
      DONE;
   }

   public record Projectile(String id, double[] pos, String ownerId, boolean isAlly) {
      public Projectile(String id, double[] pos, String ownerId) {
         this(id, pos, ownerId, false);
      }
   }

   public record SegDist(double dist, double u) {
   }

   public record SwoopLine(double[] from, double[] to, double y) {
   }

   public record Timeline(int orbitStart, int launchAt, int firstGather, List<MurmurationRules.PassTiming> passes, int endAt) {
   }

   public record World(
      Predicate<String> isAllyId,
      BiPredicate<double[], double[]> blocked,
      BiFunction<Integer, Integer, Double> surfaceAt,
      BiFunction<Double, Double, Double> groundAt
   ) {
      public static final MurmurationRules.World OPEN = new MurmurationRules.World(id -> false, (a, b) -> false, (x, z) -> null, null);
   }
}
