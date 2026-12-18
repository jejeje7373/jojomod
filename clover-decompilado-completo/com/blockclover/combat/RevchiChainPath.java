package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverRevchiGeometry;
import com.blockclover.magic.motion.RevchiEncounterChains;
import com.blockclover.network.CastStartPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class RevchiChainPath {
   private static final double PITCH = 0.18;
   private static final double CUT_LENGTH = 2.1875;
   private final boolean binding;
   private final double bodyRadius;
   private final double tipRadius;
   private final List<Vec3> nodes;
   private final double step;
   private final DoubleUnaryOperator head;
   private final RevchiEncounterChains.Pieces pieces;
   private final double[] births;
   final AABB bounds;

   private RevchiChainPath(boolean binding, List<Vec3> nodes, double step, RevchiEncounterChains.Strand strand, double launch, double rakeEnd) {
      this.binding = binding;
      this.bodyRadius = binding ? 0.18 : 0.18;
      this.tipRadius = binding ? 0.22 : 0.35;
      this.nodes = nodes;
      this.step = step;
      this.head = strand.head();
      this.pieces = strand.pieces();
      double startQ = this.head(launch);
      double endQ = this.head(rakeEnd);
      double[] times = new double[this.pieces.count()];
      int n = 0;

      for (int i = this.pieces.initial() + 1; i <= this.pieces.count(); i++) {
         double threshold = this.pieces.birth(i);
         if (!(threshold <= startQ) && !(threshold >= endQ)) {
            double lo = launch;
            double hi = rakeEnd;

            for (int j = 0; j < 32; j++) {
               double mid = (lo + hi) * 0.5;
               if (this.head(mid) >= threshold) {
                  hi = mid;
               } else {
                  lo = mid;
               }
            }

            times[n++] = hi;
         }
      }

      this.births = Arrays.copyOf(times, n);
      AABB box = new AABB(nodes.getFirst(), nodes.getFirst());

      for (Vec3 node : nodes) {
         box = box.minmax(new AABB(node, node));
      }

      this.bounds = box.inflate(Math.max(this.bodyRadius, this.tipRadius));
   }

   public static RevchiChainPath[] of(CastStartPayload locked) {
      CloverMoveDef def = MoveHits.def(locked.moveId());
      return def == null ? new RevchiChainPath[0] : of(locked, def, MoveEnv.of(locked.moveId(), locked));
   }

   public static RevchiChainPath[] of(CastStartPayload locked, CloverMoveDef def, CloverCastRigCore core) {
      return of(locked, def, MoveEnv.of(locked, core));
   }

   private static RevchiChainPath[] of(CastStartPayload locked, CloverMoveDef def, MoveEnv env) {
      CloverMoveMotion.Context ctx = new CloverMoveMotion.Context(0.0, def.beat("end"), def, def.layers().getFirst().params(), env);
      boolean binding = "revchi_iron_chain_binding".equals(locked.moveId());
      RevchiChainPath[] paths = new RevchiChainPath[binding ? 3 : 4];

      for (int i = 0; i < paths.length; i++) {
         RevchiEncounterChains.Strand strand = RevchiEncounterChains.strand(ctx, i);
         int segments = Math.max(1, (int)Math.ceil(strand.end() / 0.18));
         double step = strand.end() / segments;
         List<Vec3> nodes = new ArrayList<>(segments + 1);

         for (int j = 0; j <= segments; j++) {
            nodes.add(env.world(strand.at().apply(j * step)));
         }

         paths[i] = new RevchiChainPath(
            binding, nodes, step, strand, RevchiEncounterChains.launch(locked.moveId(), i), RevchiEncounterChains.rakeEnd(locked.moveId(), i)
         );
      }

      return paths;
   }

   public double head(double age) {
      return this.head.applyAsDouble(age);
   }

   public Vec3 at(double distance) {
      int i = Math.clamp((long)((int)(distance / this.step)), 0, this.nodes.size() - 2);
      return this.nodes.get(i).lerp(this.nodes.get(i + 1), Math.clamp(distance / this.step - i, 0.0, 1.0));
   }

   public double obstruction(Level level, Entity caster, double age) {
      return this.obstruction(age, (a, b) -> {
         if (!level.isLoaded(BlockPos.containing(b))) {
            return a;
         } else {
            BlockHitResult hit = SpellClip.clip(level, a, b, caster);
            return hit.getType() == Type.MISS ? null : hit.getLocation();
         }
      });
   }

   public double obstruction(double age, BiFunction<Vec3, Vec3, Vec3> clip) {
      double end = this.head(age);

      for (int i = 0; i < this.nodes.size() - 1 && i * this.step < end; i++) {
         Vec3 a = this.nodes.get(i);
         Vec3 b = this.nodes.get(i + 1);
         if ((i + 1) * this.step > end) {
            b = this.at(end);
         }

         Vec3 hit = clip.apply(a, b);
         if (hit != null) {
            double u = a.distanceTo(hit) / Math.max(1.0E-10, a.distanceTo(this.nodes.get(i + 1)));
            return (i + Math.clamp(u, 0.0, 1.0)) * this.step;
         }
      }

      return Double.POSITIVE_INFINITY;
   }

   public boolean blocked(double age, int piece, double obstruction) {
      double behind = this.binding ? (piece == 0 ? 13.5 : 7.0 + (piece + 0.5) * 20.0) / 16.0 : (piece == 0 ? 7.5 : 15.0 + (piece - 0.5) * 10.0) / 16.0;
      return this.head(age) - behind > obstruction;
   }

   double contact(double from, double to, int age, boolean cut, double obstruction, AABB previous, Vec3 movement) {
      return this.contact(from, to, age, cut, obstruction, previous, movement, (a, b) -> true);
   }

   double contact(double from, double to, int age, boolean cut, double obstruction, AABB previous, Vec3 movement, BiPredicate<Vec3, Vec3> clear) {
      if (from > to) {
         return Double.POSITIVE_INFINITY;
      } else {
         double hit = Double.POSITIVE_INFINITY;
         AABB fullTick = previous.minmax(previous.move(movement)).inflate(Math.max(this.bodyRadius, this.tipRadius));
         double a = from;

         while (true) {
            double b = Math.min(to, a + 0.25);
            if (!cut) {
               int next = Arrays.binarySearch(this.births, a + 1.0E-8);
               if (next < 0) {
                  next = -next - 1;
               }

               if (next < this.births.length) {
                  b = Math.min(b, this.births[next]);
               }
            }

            double h0 = this.head(a);
            double h1 = this.head(b);
            double trailing = cut ? 2.1875 : this.pieces.length(this.head((a + b) * 0.5));
            int first = Math.max(0, (int)Math.floor((h0 - trailing) / this.step));
            int last = Math.min(this.nodes.size() - 2, (int)Math.floor(Math.min(h1, obstruction) / this.step));
            double fraction = a - age + 1.0;
            AABB victim = previous.move(movement.scale(fraction));
            Vec3 delta = movement.scale(b - a);

            for (int j = first; j <= last; j++) {
               double q = j * this.step;
               Vec3 p = this.nodes.get(j);
               Vec3 z = this.nodes.get(j + 1);
               if (fullTick.intersects(new AABB(p, z).inflate(1.0E-8))) {
                  double front = (h0 - q) / this.step;
                  double advance = (h1 - h0) / this.step;
                  double stop = Math.min(1.0, (obstruction - q) / this.step);
                  double u = visibleContact(p, z, victim, delta, front - trailing / this.step, front, advance, stop, this.bodyRadius, clear);
                  if (front <= stop && front + advance >= 0.0) {
                     u = Math.min(u, visibleContact(p, z, victim, delta, front, front, advance, stop, this.tipRadius, clear));
                  }

                  if (Double.isFinite(u)) {
                     hit = Math.min(hit, a + u * (b - a));
                  }
               }
            }

            if (Double.isFinite(hit) || b >= to) {
               return hit;
            }

            a = b;
         }
      }
   }

   static double visibleContact(
      Vec3 a, Vec3 b, AABB box, Vec3 motion, double tail, double head, double advance, double wall, double radius, BiPredicate<Vec3, Vec3> clear
   ) {
      double hit = movingSegment(a, b, box, motion, tail, head, advance, wall, radius);
      if (!Double.isFinite(hit)) {
         return hit;
      } else {
         Vec3 d = b.subtract(a);
         double distance = d.length() * advance + motion.length();
         int steps = Math.max(1, (int)Math.ceil(distance * (1.0 - hit) * 16.0));

         for (int i = 0; i <= steps; i++) {
            double t = hit + (1.0 - hit) * i / steps;
            double left = Math.max(0.0, tail + advance * t);
            double right = Math.min(wall, head + advance * t);
            if (!(left > right + 1.0E-9)) {
               AABB at = box.move(motion.scale(t));
               double lo = left;
               double hi = right;

               for (int j = 0; j < 20 && hi - lo > 1.0E-6; j++) {
                  double s = (lo + hi) * 0.5;
                  Vec3 p = a.lerp(b, s);
                  if (p.subtract(closest(at, p)).dot(d) < 0.0) {
                     lo = s;
                  } else {
                     hi = s;
                  }
               }

               if (exposed(a.lerp(b, (lo + hi) * 0.5), at, radius, clear)
                  || exposed(a.lerp(b, left), at, radius, clear)
                  || exposed(a.lerp(b, right), at, radius, clear)) {
                  return t;
               }
            }
         }

         return Double.POSITIVE_INFINITY;
      }
   }

   private static boolean exposed(Vec3 p, AABB box, double radius, BiPredicate<Vec3, Vec3> clear) {
      Vec3 surface = closest(box, p);
      double d = p.distanceToSqr(surface);
      return d < 1.0E-14 || d <= (radius + 1.0E-8) * (radius + 1.0E-8) && clear.test(p, surface.lerp(p, 1.0E-6));
   }

   private static Vec3 closest(AABB box, Vec3 p) {
      return new Vec3(Math.clamp(p.x, box.minX, box.maxX), Math.clamp(p.y, box.minY, box.maxY), Math.clamp(p.z, box.minZ, box.maxZ));
   }

   static double movingSegment(Vec3 a, Vec3 b, AABB box, Vec3 movement, double tail, double head, double advance, double wall, double radius) {
      if (wall < 0.0) {
         return Double.POSITIVE_INFINITY;
      } else {
         RevchiChainPath.Interval time = new RevchiChainPath.Interval();
         double[][] spans = new double[5][3];
         spans[0] = new double[]{0.0, wall, 0.0};
         spans[1] = new double[]{tail, head, advance};
         int count = 2;

         for (Axis axis : Axis.values()) {
            double origin = a.get(axis);
            double d = b.get(axis) - origin;
            double v = movement.get(axis);
            double lower = box.min(axis) - radius - origin;
            double upper = box.max(axis) + radius - origin;
            if (Math.abs(d) < 1.0E-12) {
               time.clip(lower, v);
               time.clip(-upper, -v);
            } else {
               spans[count++] = new double[]{Math.min(lower / d, upper / d), Math.max(lower / d, upper / d), v / d};
            }
         }

         for (int l = 0; l < count; l++) {
            for (int r = 0; r < count; r++) {
               time.clip(spans[l][0] - spans[r][1], spans[l][2] - spans[r][2]);
            }
         }

         if (time.min > time.max) {
            return Double.POSITIVE_INFINITY;
         } else if (radius == 0.0) {
            return time.min;
         } else {
            double radiusSq = (radius + 1.0E-9) * (radius + 1.0E-9);
            DoubleUnaryOperator distance = t -> {
               double lox = Math.clamp(tail + advance * t, 0.0, wall);
               double hix = Math.clamp(head + advance * t, 0.0, wall);
               return CloverRevchiGeometry.segmentBoxDistSq(a.lerp(b, lox), a.lerp(b, hix), box.move(movement.scale(t)));
            };
            if (distance.applyAsDouble(time.min) <= radiusSq) {
               return time.min;
            } else if (movement.lengthSqr() == 0.0) {
               double start = Math.clamp(tail + advance * time.min, 0.0, wall);
               Vec3 rear = a.lerp(b, start);
               double end = Math.clamp(head + advance * time.max, 0.0, wall);
               if (CloverRevchiGeometry.segmentBoxDistSq(rear, a.lerp(b, end), box) > radiusSq) {
                  return Double.POSITIVE_INFINITY;
               } else {
                  double lo = time.min;
                  double hi = time.max;

                  for (int i = 0; i < 28; i++) {
                     double mid = (lo + hi) * 0.5;
                     Vec3 lead = a.lerp(b, Math.clamp(head + advance * mid, 0.0, wall));
                     if (CloverRevchiGeometry.segmentBoxDistSq(rear, lead, box) <= radiusSq) {
                        hi = mid;
                     } else {
                        lo = mid;
                     }
                  }

                  return hi;
               }
            } else {
               double lo = time.min;
               double hi = time.max;
               double meets = hi;
               if (distance.applyAsDouble(hi) > radiusSq) {
                  double golden = 0.6180339887498949;
                  double l = hi - 0.6180339887498949 * (hi - lo);
                  double r = lo + 0.6180339887498949 * (hi - lo);
                  double dl = distance.applyAsDouble(l);
                  double dr = distance.applyAsDouble(r);

                  for (int ix = 0; ix < 48; ix++) {
                     if (dl <= dr) {
                        hi = r;
                        r = l;
                        dr = dl;
                        l = hi - 0.6180339887498949 * (hi - lo);
                        dl = distance.applyAsDouble(l);
                     } else {
                        lo = l;
                        l = r;
                        dl = dr;
                        r = lo + 0.6180339887498949 * (hi - lo);
                        dr = distance.applyAsDouble(r);
                     }
                  }

                  meets = dl <= dr ? l : r;
                  if (Math.min(dl, dr) > radiusSq) {
                     return Double.POSITIVE_INFINITY;
                  }
               }

               lo = time.min;

               for (int ixx = 0; ixx < 28; ixx++) {
                  double mid = (lo + meets) * 0.5;
                  if (distance.applyAsDouble(mid) <= radiusSq) {
                     meets = mid;
                  } else {
                     lo = mid;
                  }
               }

               return meets;
            }
         }
      }
   }

   private static final class Interval {
      double min = 0.0;
      double max = 1.0;

      void clip(double offset, double velocity) {
         if (velocity > 1.0E-12) {
            this.max = Math.min(this.max, -offset / velocity);
         } else if (velocity < -1.0E-12) {
            this.min = Math.max(this.min, -offset / velocity);
         } else if (offset > 1.0E-10) {
            this.max = Double.NEGATIVE_INFINITY;
         }
      }
   }
}
