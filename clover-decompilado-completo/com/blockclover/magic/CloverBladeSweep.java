package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CloverBladeSweep {
   static final String MOVE = "asta_demon_slayer_dash_slash";
   private final double start;
   private final double end;
   private final double thickness;
   private final double distance;
   private final List<Vec3[][]> tracks;

   CloverBladeSweep(JsonObject sword) {
      JsonObject sweep = sword.getAsJsonObject("bladeSweep");
      this.start = sweep.get("start").getAsDouble();
      this.end = sweep.get("end").getAsDouble();
      this.thickness = sweep.get("halfThickness").getAsDouble();
      this.distance = sword.get("distance").getAsDouble();
      this.tracks = new ArrayList<>();
      this.tracks.add(track(sweep.getAsJsonArray("frames")));
      if (sweep.has("passingCut")) {
         this.tracks.add(track(sweep.getAsJsonArray("passingCut")));
      }
   }

   public static CloverBladeSweep dash() {
      return CloverBladeSweep.Dash.SWEEP;
   }

   private static Vec3[][] track(JsonArray frames) {
      Vec3[][] result = new Vec3[frames.size()][];

      for (int i = 0; i < frames.size(); i++) {
         JsonArray frame = frames.get(i).getAsJsonArray();
         Vec3[] polygon = new Vec3[frame.size()];

         for (int j = 0; j < polygon.length; j++) {
            JsonArray p = frame.get(j).getAsJsonArray();
            polygon[j] = new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
         }

         result[i] = polygon;
      }

      return result;
   }

   double travel(double tick) {
      double u = Math.clamp((tick - this.start) / (this.end - this.start), 0.0, 1.0);
      return this.distance * u * u * (3.0 - 2.0 * u);
   }

   int poseAt(double forward) {
      for (int tick = (int)this.start; tick < this.end; tick++) {
         if (forward < (this.travel(tick) + this.travel(tick + 1)) * 0.5) {
            return tick;
         }
      }

      return (int)this.end;
   }

   public CloverBladeSweep.Window window(int from, int to, Vec3 before, Vec3 after, float yaw) {
      if (!(from < this.start) && to >= from && !(to > this.end)) {
         double fa = this.travel(from);
         double fb = this.travel(to);
         double sin = Math.sin(Math.toRadians(yaw));
         double cos = Math.cos(Math.toRadians(yaw));
         List<List<Vec3[]>> contours = new ArrayList<>();
         double minX = Double.POSITIVE_INFINITY;
         double minY = minX;
         double minZ = minX;
         double maxX = Double.NEGATIVE_INFINITY;
         double maxY = maxX;
         double maxZ = maxX;

         for (Vec3[][] frames : this.tracks) {
            List<Vec3[]> row = new ArrayList<>();
            int first = (int)Math.round((from - this.start) * (frames.length - 1) / (this.end - this.start));
            int last = (int)Math.round((to - this.start) * (frames.length - 1) / (this.end - this.start));

            for (int i = first; i <= last; i++) {
               double forward = this.travel(this.start + (this.end - this.start) * i / (frames.length - 1));
               Vec3 feet = fb > fa ? before.lerp(after, (forward - fa) / (fb - fa)) : after;
               Vec3[] polygon = new Vec3[frames[i].length];

               for (int j = 0; j < polygon.length; j++) {
                  Vec3 p = frames[i][j];
                  double z = p.z + forward;
                  Vec3 v = feet.add(-cos * p.x + sin * z, p.y, -sin * p.x - cos * z);
                  polygon[j] = v;
                  minX = Math.min(minX, v.x);
                  maxX = Math.max(maxX, v.x);
                  minY = Math.min(minY, v.y);
                  maxY = Math.max(maxY, v.y);
                  minZ = Math.min(minZ, v.z);
                  maxZ = Math.max(maxZ, v.z);
               }

               row.add(polygon);
            }

            contours.add(row);
         }

         AABB bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
         return new CloverBladeSweep.Window(bounds.inflate(this.thickness + 1.0E-7), contours, this.thickness);
      } else {
         throw new IllegalArgumentException("outside sword travel");
      }
   }

   private static boolean touches(List<Vec3> polygon, AABB box) {
      for (int axis = 0; axis < 3; axis++) {
         double min = axis == 0 ? box.minX : (axis == 1 ? box.minY : box.minZ);
         double max = axis == 0 ? box.maxX : (axis == 1 ? box.maxY : box.maxZ);

         for (int sign = 1; sign >= -1; sign -= 2) {
            double plane = sign == 1 ? min : max;
            int inside = 0;

            for (Vec3 p : polygon) {
               if (((axis == 0 ? p.x : (axis == 1 ? p.y : p.z)) - plane) * sign >= 0.0) {
                  inside++;
               }
            }

            if (inside == 0) {
               return false;
            }

            if (inside != polygon.size()) {
               List<Vec3> kept = new ArrayList<>(polygon.size() + 1);

               for (int i = 0; i < polygon.size(); i++) {
                  Vec3 a = polygon.get(i);
                  Vec3 b = polygon.get((i + 1) % polygon.size());
                  double da = ((axis == 0 ? a.x : (axis == 1 ? a.y : a.z)) - plane) * sign;
                  double db = ((axis == 0 ? b.x : (axis == 1 ? b.y : b.z)) - plane) * sign;
                  if (da >= 0.0) {
                     kept.add(a);
                  }

                  if (da * db < 0.0) {
                     kept.add(a.lerp(b, da / (da - db)));
                  }
               }

               polygon = kept;
            }
         }
      }

      return true;
   }

   private static class Dash {
      private static final CloverBladeSweep SWEEP = load();

      private static CloverBladeSweep load() {
         try {
            JsonObject json = CloverClipCore.CLASSPATH.read("/assets/blockclover/moves/asta_demon_slayer_dash_slash.json");
            return new CloverBladeSweep(json.getAsJsonObject("swordAbility"));
         } catch (IOException var1) {
            throw new UncheckedIOException(var1);
         }
      }
   }

   public record Window(AABB bounds, List<List<Vec3[]>> contours, double margin) {
      public boolean hits(AABB target) {
         if (!this.bounds.intersects(target)) {
            return false;
         } else {
            AABB box = target.inflate(this.margin);

            for (List<Vec3[]> track : this.contours) {
               Vec3[] previous = null;

               for (Vec3[] next : track) {
                  if (CloverBladeSweep.touches(Arrays.asList(next), box)) {
                     return true;
                  }

                  if (previous != null) {
                     for (int i = 0; i < next.length; i++) {
                        int j = (i + 1) % next.length;
                        if (CloverBladeSweep.touches(List.of(previous[i], previous[j], next[j]), box)
                           || CloverBladeSweep.touches(List.of(previous[i], next[j], next[i]), box)) {
                           return true;
                        }
                     }
                  }

                  previous = next;
               }
            }

            return false;
         }
      }
   }
}
