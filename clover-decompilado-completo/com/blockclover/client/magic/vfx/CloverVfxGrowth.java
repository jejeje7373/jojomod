package com.blockclover.client.magic.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4d;
import org.joml.Vector3d;

final class CloverVfxGrowth {
   private static final double MAX_EDGE = 4.0;
   final int end;
   final int slot;
   private final double[] origin;
   private final double[] start;
   private final double[] finish;
   private final double[] progress;
   private final double seedScale;
   private final CloverVfxGrowth.Vertex[] vertices;
   private final int[] triangles;
   private final double[] weights;
   private final double[] transformed;
   private final double[] quad = new double[12];
   private final double[] uv = new double[8];
   private final Vector3d point = new Vector3d();

   static int frames(JsonObject spec) {
      double end = 0.0;

      for (JsonElement entry : spec.getAsJsonArray("regions")) {
         end = Math.max(end, entry.getAsJsonObject().get("end").getAsDouble());
      }

      return (int)Math.ceil(end) + 1;
   }

   CloverVfxGrowth(JsonObject spec, int slot, double[] rest, double[] st) {
      this.slot = slot;
      this.end = frames(spec) - 1;
      JsonArray regions = spec.getAsJsonArray("regions");
      this.origin = vector(spec.getAsJsonArray("origin"));
      this.seedScale = spec.get("seedScale").getAsDouble();
      double cleavage = spec.get("cleavage").getAsDouble();
      double[][] axes = new double[regions.size()][];
      this.start = new double[axes.length];
      this.finish = new double[axes.length];
      this.progress = new double[axes.length];

      for (int i = 0; i < axes.length; i++) {
         JsonObject r = regions.get(i).getAsJsonObject();
         axes[i] = vector(r.getAsJsonArray("axis"));
         this.start[i] = r.get("start").getAsDouble();
         this.finish[i] = r.get("end").getAsDouble();
      }

      CloverVfxGrowth.Mesh mesh = new CloverVfxGrowth.Mesh();

      for (int q = 0; q < rest.length / 12; q++) {
         int[] corners = new int[4];

         for (int k = 0; k < 4; k++) {
            int p = q * 12 + k * 3;
            int t = q * 8 + k * 2;
            corners[k] = mesh.add(new CloverVfxGrowth.Vertex(rest[p], rest[p + 1], rest[p + 2], st[t], st[t + 1]));
         }

         mesh.split(corners[0], corners[1], corners[2]);
         if (corners[2] != corners[3]) {
            mesh.split(corners[0], corners[2], corners[3]);
         }
      }

      this.vertices = mesh.vertices.toArray(CloverVfxGrowth.Vertex[]::new);
      this.triangles = mesh.indices.stream().mapToInt(Integer::intValue).toArray();
      this.transformed = new double[this.vertices.length * 3];
      this.weights = new double[this.vertices.length * axes.length];

      for (int i = 0; i < axes.length; i++) {
         for (int v = 0; v < this.vertices.length; v++) {
            this.weights[v * axes.length + i] = 1.0;
         }

         for (int j = 0; j < axes.length; j++) {
            if (i != j) {
               double nx = axes[j][0] - axes[i][0];
               double ny = axes[j][1] - axes[i][1];
               double nz = axes[j][2] - axes[i][2];
               double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
               if (length != 0.0) {
                  nx /= length;
                  ny /= length;
                  nz /= length;

                  for (int v = 0; v < this.vertices.length; v++) {
                     CloverVfxGrowth.Vertex p = this.vertices[v];
                     double d = (p.x - this.origin[0]) * nx + (p.y - this.origin[1]) * ny + (p.z - this.origin[2]) * nz;
                     if (d > cleavage) {
                        this.weights[v * axes.length + i] = Math.min(this.weights[v * axes.length + i], cleavage / d);
                     }
                  }
               }
            }
         }
      }
   }

   private static double[] vector(JsonArray a) {
      return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
   }

   void draw(double tick, Matrix4d holder, CloverVfxModels.QuadSink sink) {
      for (int i = 0; i < this.progress.length; i++) {
         double t = Math.clamp((tick - this.start[i]) / (this.finish[i] - this.start[i]), 0.0, 1.0);
         this.progress[i] = t * t * (3.0 - 2.0 * t);
      }

      for (int v = 0; v < this.vertices.length; v++) {
         CloverVfxGrowth.Vertex p = this.vertices[v];
         double amount = 0.0;

         for (int i = 0; i < this.progress.length; i++) {
            amount = Math.max(amount, this.weights[v * this.progress.length + i] * this.progress[i]);
         }

         double scale = this.seedScale + (1.0 - this.seedScale) * amount;
         holder.transformPosition(
            this.point
               .set(
                  this.origin[0] + (p.x - this.origin[0]) * scale,
                  this.origin[1] + (p.y - this.origin[1]) * scale,
                  this.origin[2] + (p.z - this.origin[2]) * scale
               )
         );
         this.transformed[3 * v] = this.point.x;
         this.transformed[3 * v + 1] = this.point.y;
         this.transformed[3 * v + 2] = this.point.z;
      }

      for (int i = 0; i < this.triangles.length; i += 3) {
         for (int k = 0; k < 3; k++) {
            int v = this.triangles[i + k];
            System.arraycopy(this.transformed, v * 3, this.quad, k * 3, 3);
            this.uv[2 * k] = this.vertices[v].u;
            this.uv[2 * k + 1] = this.vertices[v].v;
         }

         System.arraycopy(this.quad, 6, this.quad, 9, 3);
         this.uv[6] = this.uv[4];
         this.uv[7] = this.uv[5];
         sink.quad(this.quad, this.uv);
      }
   }

   private static final class Mesh {
      final List<CloverVfxGrowth.Vertex> vertices = new ArrayList<>();
      final Map<CloverVfxGrowth.Vertex, Integer> lookup = new HashMap<>();
      final List<Integer> indices = new ArrayList<>();

      int add(CloverVfxGrowth.Vertex v) {
         return this.lookup.computeIfAbsent(v, key -> {
            this.vertices.add(key);
            return this.vertices.size() - 1;
         });
      }

      void split(int a, int b, int c) {
         CloverVfxGrowth.Vertex va = this.vertices.get(a);
         CloverVfxGrowth.Vertex vb = this.vertices.get(b);
         CloverVfxGrowth.Vertex vc = this.vertices.get(c);
         double ab = va.distanceSquared(vb);
         double bc = vb.distanceSquared(vc);
         double ca = vc.distanceSquared(va);
         if (Math.max(ab, Math.max(bc, ca)) <= 16.0) {
            this.indices.add(a);
            this.indices.add(b);
            this.indices.add(c);
         } else {
            if (bc > ab && bc >= ca) {
               int pivot = a;
               a = b;
               b = c;
               c = pivot;
            } else if (ca > ab && ca > bc) {
               int pivot = a;
               a = c;
               c = b;
               b = pivot;
            }

            int m = this.add(this.vertices.get(a).midpoint(this.vertices.get(b)));
            this.split(a, m, c);
            this.split(m, b, c);
         }
      }
   }

   private record Vertex(double x, double y, double z, double u, double v) {
      CloverVfxGrowth.Vertex midpoint(CloverVfxGrowth.Vertex b) {
         return new CloverVfxGrowth.Vertex((this.x + b.x) * 0.5, (this.y + b.y) * 0.5, (this.z + b.z) * 0.5, (this.u + b.u) * 0.5, (this.v + b.v) * 0.5);
      }

      double distanceSquared(CloverVfxGrowth.Vertex b) {
         double dx = this.x - b.x;
         double dy = this.y - b.y;
         double dz = this.z - b.z;
         return dx * dx + dy * dy + dz * dz;
      }
   }
}
