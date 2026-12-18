package com.blockclover.client.magic.vfx;

import com.blockclover.appearance.CloverGeoMesh;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

public final class CloverVfxModels {
   private static final double DEG = Math.PI / 180.0;
   @Nullable
   static BiConsumer<CloverVfxModels.Model, double[]> poseHook;
   static double thinK;
   static double thinX;
   static double thinY;
   static double thinZ;
   static int drawingBone;

   private CloverVfxModels() {
   }

   @Nullable
   private static List<CloverVfxModels.Key> expand(@Nullable JsonElement raw) {
      if (raw != null && !raw.isJsonNull()) {
         double[] direct = vector(raw);
         List<CloverVfxModels.Key> out = new ArrayList<>();
         if (direct != null) {
            out.add(new CloverVfxModels.Key(0.0, direct, "linear"));
            return out;
         } else if (!raw.isJsonObject()) {
            return null;
         } else {
            List<Entry<Double, JsonElement>> entries = new ArrayList<>();

            for (Entry<String, JsonElement> e : raw.getAsJsonObject().entrySet()) {
               try {
                  entries.add(Map.entry(Double.parseDouble(e.getKey()), e.getValue()));
               } catch (NumberFormatException var11) {
               }
            }

            entries.sort(Entry.comparingByKey());

            for (Entry<Double, JsonElement> e : entries) {
               double time = e.getKey();
               JsonElement v = e.getValue();
               if (v.isJsonObject() && (v.getAsJsonObject().has("pre") || v.getAsJsonObject().has("post"))) {
                  JsonObject o = v.getAsJsonObject();
                  if (o.has("pre")) {
                     String pre = easingOf(o.get("pre"));
                     out.add(new CloverVfxModels.Key(time - 1.0E-5, vector(o.get("pre")), "linear".equals(pre) ? easingOf(o) : pre));
                  }

                  if (o.has("vector")) {
                     out.add(new CloverVfxModels.Key(time, vector(o.get("vector")), easingOf(o)));
                  }

                  if (o.has("post")) {
                     out.add(new CloverVfxModels.Key(time + 1.0E-5, vector(o.get("post")), easingOf(o.get("post"))));
                  }
               } else {
                  double[] value = vector(v);
                  if (value != null) {
                     out.add(new CloverVfxModels.Key(time, value, easingOf(v)));
                  }
               }
            }

            out.removeIf(k -> k.value() == null);
            return out.isEmpty() ? null : out;
         }
      } else {
         return null;
      }
   }

   private static String easingOf(JsonElement o) {
      if (o != null && o.isJsonObject()) {
         JsonObject j = o.getAsJsonObject();
         if (j.has("lerp_mode")) {
            return j.get("lerp_mode").getAsString();
         }

         if (j.has("easing")) {
            return j.get("easing").getAsString();
         }
      }

      return "linear";
   }

   @Nullable
   private static double[] vector(@Nullable JsonElement raw) {
      if (raw == null || raw.isJsonNull()) {
         return null;
      } else if (raw.isJsonArray()) {
         JsonArray a = raw.getAsJsonArray();
         if (a.size() == 1) {
            double n = number(a.get(0));
            return new double[]{n, n, n};
         } else {
            return new double[]{number(a.get(0)), a.size() > 1 ? number(a.get(1)) : 0.0, a.size() > 2 ? number(a.get(2)) : 0.0};
         }
      } else if (raw.isJsonPrimitive()) {
         double n = number(raw);
         return new double[]{n, n, n};
      } else {
         return raw.isJsonObject() && raw.getAsJsonObject().has("vector") ? vector(raw.getAsJsonObject().get("vector")) : null;
      }
   }

   private static double number(JsonElement e) {
      try {
         return e.getAsDouble();
      } catch (RuntimeException var2) {
         return 0.0;
      }
   }

   @Nullable
   private static CloverVfxModels.Segment[] segments(@Nullable List<CloverVfxModels.Key> keys) {
      if (keys == null) {
         return null;
      } else {
         boolean single = keys.size() == 1;
         CloverVfxModels.Segment[] segs = new CloverVfxModels.Segment[keys.size()];

         for (int i = 0; i < segs.length; i++) {
            CloverVfxModels.Key k = keys.get(i);
            CloverVfxModels.Segment s = new CloverVfxModels.Segment();
            s.start = i == 0 ? 0.0 : keys.get(i - 1).time();
            s.end = k.time();
            s.from = i == 0 ? k.value() : keys.get(i - 1).value();
            s.to = k.value();
            s.easing = single ? "linear" : k.easing().toLowerCase(Locale.ROOT);
            segs[i] = s;
         }

         for (int i = 0; i < segs.length; i++) {
            if ("catmullrom".equals(segs[i].easing)) {
               segs[i].p0 = i == 0 ? segs[i].from : segs[i - 1].to;
               segs[i].p3 = i + 1 < segs.length ? segs[i + 1].to : segs[i].to;
            }
         }

         return segs;
      }
   }

   private static void eval(CloverVfxModels.Segment[] segs, double time, double[] out) {
      CloverVfxModels.Segment s = segs[segs.length - 1];
      if (time >= s.end) {
         System.arraycopy(s.to, 0, out, 0, 3);
      } else {
         for (CloverVfxModels.Segment x : segs) {
            if (time < x.end) {
               s = x;
               break;
            }
         }

         double len = s.end - s.start;
         double d = len <= 0.0 ? 1.0 : Math.min(1.0, Math.max(0.0, (time - s.start) / len));
         if (d >= 1.0) {
            System.arraycopy(s.to, 0, out, 0, 3);
         } else if ("catmullrom".equals(s.easing) && s.p0 != null && s.p3 != null) {
            for (int i = 0; i < 3; i++) {
               double p0 = s.p0[i];
               double p1 = s.from[i];
               double p2 = s.to[i];
               double p3 = s.p3[i];
               out[i] = 0.5 * (2.0 * p1 + (p2 - p0) * d + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * d * d + (3.0 * p1 - p0 - 3.0 * p2 + p3) * d * d * d);
            }
         } else {
            double k = ease(s.easing, d);

            for (int i = 0; i < 3; i++) {
               out[i] = s.from[i] + (s.to[i] - s.from[i]) * k;
            }
         }
      }
   }

   static double ease(String name, double t) {
      return switch (name) {
         case "step" -> t >= 1.0 ? 1.0 : 0.0;
         case "easeinsine" -> 1.0 - StrictMath.cos(t * Math.PI / 2.0);
         case "easeoutsine" -> StrictMath.sin(t * Math.PI / 2.0);
         case "easeinoutsine" -> -(StrictMath.cos(Math.PI * t) - 1.0) / 2.0;
         case "easeinquad" -> t * t;
         case "easeoutquad" -> 1.0 - (1.0 - t) * (1.0 - t);
         case "easeinoutquad" -> t < 0.5 ? 2.0 * t * t : 1.0 - StrictMath.pow(-2.0 * t + 2.0, 2.0) / 2.0;
         case "easeincubic" -> t * t * t;
         case "easeoutcubic" -> 1.0 - StrictMath.pow(1.0 - t, 3.0);
         case "easeinoutcubic" -> t < 0.5 ? 4.0 * t * t * t : 1.0 - StrictMath.pow(-2.0 * t + 2.0, 3.0) / 2.0;
         case "easeinexpo" -> t == 0.0 ? 0.0 : StrictMath.pow(2.0, 10.0 * t - 10.0);
         case "easeoutexpo" -> t == 1.0 ? 1.0 : 1.0 - StrictMath.pow(2.0, -10.0 * t);
         default -> t;
      };
   }

   private static double[] mirrored(double[] a) {
      return new double[]{-a[0], a[1], a[2]};
   }

   private static double[] vec(JsonObject json, String key) {
      if (json.has(key) && json.get(key).isJsonArray()) {
         JsonArray a = json.getAsJsonArray(key);
         return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
      } else {
         return new double[3];
      }
   }

   static final class Clip {
      final double length;
      final boolean loop;
      private final int[] bones;
      private final CloverVfxModels.Segment[][][] channels;
      private final double[] value = new double[3];

      Clip(JsonObject raw, Map<String, Integer> boneIndex) {
         List<Integer> bones = new ArrayList<>();
         List<CloverVfxModels.Segment[][]> channels = new ArrayList<>();
         double maxTime = 0.0;
         if (raw.has("bones")) {
            for (Entry<String, JsonElement> e : raw.getAsJsonObject("bones").entrySet()) {
               Integer b = boneIndex.get(e.getKey());
               if (b != null && e.getValue().isJsonObject()) {
                  JsonObject ch = e.getValue().getAsJsonObject();
                  CloverVfxModels.Segment[][] c = new CloverVfxModels.Segment[][]{
                     CloverVfxModels.segments(CloverVfxModels.expand(ch.get("rotation"))),
                     CloverVfxModels.segments(CloverVfxModels.expand(ch.get("position"))),
                     CloverVfxModels.segments(CloverVfxModels.expand(ch.get("scale")))
                  };

                  for (CloverVfxModels.Segment[] s : c) {
                     if (s != null) {
                        maxTime = Math.max(maxTime, s[s.length - 1].end);
                     }
                  }

                  bones.add(b);
                  channels.add(c);
               }
            }
         }

         this.bones = bones.stream().mapToInt(Integer::intValue).toArray();
         this.channels = channels.toArray(new CloverVfxModels.Segment[0][][]);
         double declared = raw.has("animation_length") ? raw.get("animation_length").getAsDouble() : 0.0;
         this.length = declared > 0.0 ? declared : maxTime;
         JsonElement loop = raw.get("loop");
         this.loop = loop != null && loop.isJsonPrimitive() && ("true".equals(loop.getAsString()) || "loop".equals(loop.getAsString()));
      }

      void sample(double time, double[] pose) {
         this.sample(time, pose, false);
      }

      void sample(double time, double[] pose, boolean additive) {
         double[] v = this.value;

         for (int i = 0; i < this.bones.length; i++) {
            int o = this.bones[i] * 9;
            CloverVfxModels.Segment[][] c = this.channels[i];
            if (c[0] != null) {
               CloverVfxModels.eval(c[0], time, v);
               pose[o] = (additive ? pose[o] : 0.0) - v[0] * (Math.PI / 180.0);
               pose[o + 1] = (additive ? pose[o + 1] : 0.0) - v[1] * (Math.PI / 180.0);
               pose[o + 2] = (additive ? pose[o + 2] : 0.0) + v[2] * (Math.PI / 180.0);
            }

            if (c[1] != null) {
               CloverVfxModels.eval(c[1], time, v);
               pose[o + 3] = (additive ? pose[o + 3] : 0.0) - v[0];
               pose[o + 4] = (additive ? pose[o + 4] : 0.0) + v[1];
               pose[o + 5] = (additive ? pose[o + 5] : 0.0) + v[2];
            }

            if (c[2] != null) {
               CloverVfxModels.eval(c[2], time, v);
               pose[o + 6] = (additive ? pose[o + 6] : 1.0) * v[0];
               pose[o + 7] = (additive ? pose[o + 7] : 1.0) * v[1];
               pose[o + 8] = (additive ? pose[o + 8] : 1.0) * v[2];
            }
         }
      }
   }

   private record Key(double time, double[] value, String easing) {
   }

   public static final class Model {
      private final int boneCount;
      private final int[] parent;
      private final double[] restPos;
      private final double[] restRot;
      private final Map<String, Integer> boneIndex;
      private final int[] quadBone;
      private final int[] firstQuad;
      private final int[] quadCount;
      private final float[] quadLocal;
      private final float[] quadSt;
      private final boolean[] quadFlip;
      private final int[] cubeFirst;
      @Nullable
      private float[] quadAxis;
      private final Map<String, CloverVfxModels.Clip> clips;
      private final Matrix4d[] world;
      private final double[] pose;
      private final Vector3d corner = new Vector3d();
      private final double[] xyz = new double[12];
      private final double[] st = new double[8];

      int boneCount() {
         return this.boneCount;
      }

      boolean root(int bone) {
         return this.parent[bone] < 0;
      }

      int parent(int bone) {
         return this.parent[bone];
      }

      double[] drawnOrigin(int bone) {
         Matrix4d m = this.world[bone];
         return new double[]{m.m30(), m.m31(), m.m32()};
      }

      double restPos(int bone, int axis) {
         return this.restPos[bone * 3 + axis];
      }

      double pivotX(int bone) {
         double x = 0.0;
         int b = bone;

         while (b >= 0) {
            x += this.restPos[b * 3];
            b = this.parent[b];
         }

         return -x;
      }

      double pivotY(int bone) {
         double y = 0.0;
         int b = bone;

         while (b >= 0) {
            y += this.restPos[b * 3 + 1];
            b = this.parent[b];
         }

         return y;
      }

      void spaceBoneZ(String name, double[] sampled, double factor) {
         Integer bone = this.boneIndex.get(name);
         if (bone != null) {
            double rest = this.restPos[bone * 3 + 2];
            int z = bone * 9 + 5;
            sampled[z] = (rest + sampled[z]) * factor - rest;
         }
      }

      private Model(
         int[] parent,
         double[] restPos,
         double[] restRot,
         Map<String, Integer> boneIndex,
         int[] quadBone,
         double[] quadLocal,
         double[] quadSt,
         boolean[] quadFlip,
         int[] cubeFirst,
         Map<String, CloverVfxModels.Clip> clips
      ) {
         this.boneCount = parent.length;
         this.parent = parent;
         this.restPos = restPos;
         this.restRot = restRot;
         this.boneIndex = boneIndex;
         this.quadBone = quadBone;
         this.firstQuad = new int[this.boneCount];
         this.quadCount = new int[this.boneCount];

         for (int q = 0; q < quadBone.length; q++) {
            int bone = quadBone[q];
            if (this.quadCount[bone]++ == 0) {
               this.firstQuad[bone] = q;
            }
         }

         this.quadLocal = toFloats(quadLocal);
         this.quadSt = toFloats(quadSt);
         this.quadFlip = quadFlip;
         this.cubeFirst = cubeFirst;
         this.clips = clips;
         this.world = new Matrix4d[this.boneCount];

         for (int i = 0; i < this.boneCount; i++) {
            this.world[i] = new Matrix4d();
         }

         this.pose = new double[this.boneCount * 9];
      }

      public static CloverVfxModels.Model build(JsonObject geoJson, @Nullable JsonObject animationJson) {
         JsonObject geo = geoJson.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
         List<JsonObject> defs = new ArrayList<>();

         for (JsonElement e : geo.has("bones") ? geo.getAsJsonArray("bones") : new JsonArray()) {
            defs.add(e.getAsJsonObject());
         }

         Map<String, JsonObject> byName = new HashMap<>();

         for (JsonObject d : defs) {
            byName.put(d.get("name").getAsString(), d);
         }

         List<JsonObject> ordered = new ArrayList<>();
         Map<String, Integer> index = new LinkedHashMap<>();

         for (JsonObject d : defs) {
            order(d, byName, ordered, index, 0);
         }

         int n = ordered.size();
         int[] parent = new int[n];
         double[] restPos = new double[n * 3];
         double[] restRot = new double[n * 3];
         Matrix4d[] rest = new Matrix4d[n];

         for (int i = 0; i < n; i++) {
            JsonObject d = ordered.get(i);
            String p = d.has("parent") ? d.get("parent").getAsString() : null;
            parent[i] = p != null && index.containsKey(p) ? index.get(p) : -1;
            double[] pivot = CloverVfxModels.mirrored(CloverVfxModels.vec(d, "pivot"));
            double[] parentPivot = parent[i] < 0 ? new double[3] : CloverVfxModels.mirrored(CloverVfxModels.vec(ordered.get(parent[i]), "pivot"));
            double[] r = d.has("rotation") ? CloverVfxModels.vec(d, "rotation") : new double[3];

            for (int k = 0; k < 3; k++) {
               restPos[i * 3 + k] = pivot[k] - parentPivot[k];
            }

            restRot[i * 3] = -r[0] * (Math.PI / 180.0);
            restRot[i * 3 + 1] = -r[1] * (Math.PI / 180.0);
            restRot[i * 3 + 2] = r[2] * (Math.PI / 180.0);
            rest[i] = new Matrix4d(parent[i] < 0 ? new Matrix4d() : rest[parent[i]])
               .translate(restPos[i * 3], restPos[i * 3 + 1], restPos[i * 3 + 2])
               .rotateZ(restRot[i * 3 + 2])
               .rotateY(restRot[i * 3 + 1])
               .rotateX(restRot[i * 3]);
         }

         CloverGeoMesh.Mesh mesh = CloverGeoMesh.build(geoJson);
         int quads = 0;

         for (CloverGeoMesh.Cube cube : mesh.cubes()) {
            quads += cube.quads().size();
         }

         int[] quadBone = new int[quads];
         double[] local = new double[quads * 12];
         double[] st = new double[quads * 8];
         boolean[] flip = new boolean[quads];
         int[] cubeFirst = new int[mesh.cubes().size() + 1];
         Vector3d v = new Vector3d();
         int q = 0;
         int cubes = 0;

         for (CloverGeoMesh.Cube cube : mesh.cubes()) {
            cubeFirst[cubes++] = q;
            int bone = index.getOrDefault(cube.bone(), 0);
            Matrix4d inverse = new Matrix4d(rest[bone]).invert();

            for (CloverGeoMesh.Quad quad : cube.quads()) {
               quadBone[q] = bone;
               double[] a = quad.pos();
               double ux = a[3] - a[0];
               double uy = a[4] - a[1];
               double uz = a[5] - a[2];
               double wx = a[6] - a[0];
               double wy = a[7] - a[1];
               double wz = a[8] - a[2];
               double nx = 0.0;
               double ny = 0.0;
               double nz = 0.0;

               for (int c = 0; c < 4; c++) {
                  nx += quad.normal(c, 0);
                  ny += quad.normal(c, 1);
                  nz += quad.normal(c, 2);
               }

               flip[q] = (uy * wz - uz * wy) * nx + (uz * wx - ux * wz) * ny + (ux * wy - uy * wx) * nz < 0.0;

               for (int c = 0; c < 4; c++) {
                  double[] p = quad.pos();
                  inverse.transformPosition(v.set(-p[c * 3], 24.0 - p[c * 3 + 1], p[c * 3 + 2]));
                  local[q * 12 + c * 3] = v.x;
                  local[q * 12 + c * 3 + 1] = v.y;
                  local[q * 12 + c * 3 + 2] = v.z;
                  st[q * 8 + c * 2] = quad.uv()[c * 2];
                  st[q * 8 + c * 2 + 1] = quad.uv()[c * 2 + 1];
               }

               q++;
            }
         }

         Map<String, CloverVfxModels.Clip> clips = new HashMap<>();
         if (animationJson != null && animationJson.has("animations")) {
            for (Entry<String, JsonElement> e : animationJson.getAsJsonObject("animations").entrySet()) {
               clips.put(e.getKey(), new CloverVfxModels.Clip(e.getValue().getAsJsonObject(), index));
            }
         }

         cubeFirst[cubes] = q;
         return new CloverVfxModels.Model(parent, restPos, restRot, Map.copyOf(index), quadBone, local, st, flip, cubeFirst, Map.copyOf(clips));
      }

      private float[] axisPoints() {
         float[] out = new float[this.quadLocal.length];

         for (int k = 0; k + 1 < this.cubeFirst.length; k++) {
            int from = this.cubeFirst[k] * 12;
            int to = this.cubeFirst[k + 1] * 12;
            double cx = 0.0;
            double cy = 0.0;
            double cz = 0.0;
            double ax = 0.0;
            double ay = 0.0;
            double az = 0.0;

            for (int i = from; i < to; i += 3) {
               cx += this.quadLocal[i];
               cy += this.quadLocal[i + 1];
               cz += this.quadLocal[i + 2];
            }

            double n = Math.max(1, (to - from) / 3);
            cx /= n;
            cy /= n;
            cz /= n;

            for (int q = from; q < to; q += 12) {
               for (int e = 3; e <= 9; e += 6) {
                  double ex = this.quadLocal[q + e] - this.quadLocal[q];
                  double ey = this.quadLocal[q + e + 1] - this.quadLocal[q + 1];
                  double ez = this.quadLocal[q + e + 2] - this.quadLocal[q + 2];
                  if (ex * ex + ey * ey + ez * ez > ax * ax + ay * ay + az * az) {
                     ax = ex;
                     ay = ey;
                     az = ez;
                  }
               }
            }

            double length = Math.sqrt(ax * ax + ay * ay + az * az);
            if (length > 0.0) {
               ax /= length;
               ay /= length;
               az /= length;
            }

            for (int i = from; i < to; i += 3) {
               double along = (this.quadLocal[i] - cx) * ax + (this.quadLocal[i + 1] - cy) * ay + (this.quadLocal[i + 2] - cz) * az;
               out[i] = (float)(cx + ax * along);
               out[i + 1] = (float)(cy + ay * along);
               out[i + 2] = (float)(cz + az * along);
            }
         }

         return out;
      }

      private static void order(JsonObject d, Map<String, JsonObject> byName, List<JsonObject> out, Map<String, Integer> index, int depth) {
         String name = d.get("name").getAsString();
         if (!index.containsKey(name) && depth <= 64) {
            JsonObject p = d.has("parent") ? byName.get(d.get("parent").getAsString()) : null;
            if (p != null && p != d) {
               order(p, byName, out, index, depth + 1);
            }

            if (!index.containsKey(name)) {
               index.put(name, out.size());
               out.add(d);
            }
         }
      }

      public int quadCount() {
         return this.quadBone.length;
      }

      CloverVfxGrowth growth(JsonObject spec, int slot) {
         double[] rest = new double[this.quadLocal.length];
         int[] q = new int[]{0};
         this.draw(null, 0.0, new Matrix4d(), (xyz, stx) -> {
            System.arraycopy(xyz, 0, rest, 12 * q[0], 12);
            q[0]++;
         });
         double[] st = new double[this.quadSt.length];

         for (int i = 0; i < st.length; i++) {
            st[i] = this.quadSt[i];
         }

         return new CloverVfxGrowth(spec, slot, rest, st);
      }

      void drawMorph(int frame, int next, double mix, Matrix4d toSpace, CloverVfxModels.QuadSink sink, boolean backOnly) {
         int bone = this.boneIndex.get("k" + frame);
         int other = this.boneIndex.get("k" + next);
         if (this.quadCount[bone] != this.quadCount[other]) {
            throw new IllegalStateException("Mismatched water mesh frames");
         } else {
            for (int f = 0; f < this.quadCount[bone]; f++) {
               int q = this.firstQuad[bone] + f;
               int nextQ = this.firstQuad[other] + f;

               for (int c = 0; c < 12; c += 3) {
                  int i = q * 12 + c;
                  int j = nextQ * 12 + c;
                  toSpace.transformPosition(
                     this.corner
                        .set(
                           this.quadLocal[i] + mix * (this.quadLocal[j] - this.quadLocal[i]),
                           this.quadLocal[i + 1] + mix * (this.quadLocal[j + 1] - this.quadLocal[i + 1]),
                           this.quadLocal[i + 2] + mix * (this.quadLocal[j + 2] - this.quadLocal[i + 2])
                        )
                  );
                  this.xyz[c] = this.corner.x;
                  this.xyz[c + 1] = this.corner.y;
                  this.xyz[c + 2] = this.corner.z;
               }

               this.emit(q, backOnly, sink);
            }
         }
      }

      public void draw(@Nullable String clipName, double clipTime, Matrix4d toSpace, CloverVfxModels.QuadSink sink) {
         this.draw(clipName, clipTime, toSpace, sink, false);
      }

      public void draw(@Nullable String clipName, double clipTime, Matrix4d toSpace, CloverVfxModels.QuadSink sink, boolean backOnly) {
         this.draw(clipName, clipTime, toSpace, sink, backOnly, null, 0.0, false);
      }

      public void draw(
         @Nullable String clipName,
         double clipTime,
         Matrix4d toSpace,
         CloverVfxModels.QuadSink sink,
         boolean backOnly,
         @Nullable String overlay,
         double overlayTime,
         boolean additive
      ) {
         CloverVfxModels.Clip clip = clipName == null ? null : this.clips.get(clipName);

         for (int b = 0; b < this.boneCount; b++) {
            int o = b * 9;

            for (int k = 0; k < 6; k++) {
               this.pose[o + k] = 0.0;
            }

            this.pose[o + 6] = this.pose[o + 7] = this.pose[o + 8] = 1.0;
         }

         if (clip != null) {
            double t = clip.loop ? clipTime % Math.max(1.0E-6, clip.length) : Math.min(clipTime, clip.length);
            clip.sample(Math.max(0.0, t), this.pose);
         }

         CloverVfxModels.Clip extra = overlay == null ? null : this.clips.get(overlay);
         if (extra != null) {
            extra.sample(overlayTime, this.pose, additive);
         }

         if (CloverVfxModels.poseHook != null) {
            CloverVfxModels.poseHook.accept(this, this.pose);
         }

         for (int b = 0; b < this.boneCount; b++) {
            int o = b * 9;
            int r = b * 3;
            Matrix4d m = this.world[b].set(this.parent[b] < 0 ? toSpace : this.world[this.parent[b]]);
            m.translate(this.restPos[r] + this.pose[o + 3], this.restPos[r + 1] + this.pose[o + 4], this.restPos[r + 2] + this.pose[o + 5])
               .rotateZ(this.restRot[r + 2] + this.pose[o + 2])
               .rotateY(this.restRot[r + 1] + this.pose[o + 1])
               .rotateX(this.restRot[r] + this.pose[o])
               .scale(nonZero(this.pose[o + 6]), nonZero(this.pose[o + 7]), nonZero(this.pose[o + 8]));
         }

         boolean thin = CloverVfxModels.thinK > 0.0;
         if (thin && this.quadAxis == null) {
            this.quadAxis = this.axisPoints();
         }

         for (int q = 0; q < this.quadBone.length; q++) {
            Matrix4d m = this.world[this.quadBone[q]];

            for (int c = 0; c < 4; c++) {
               int i = q * 12 + c * 3;
               m.transformPosition(this.corner.set(this.quadLocal[i], this.quadLocal[i + 1], this.quadLocal[i + 2]));
               double px = this.corner.x;
               double py = this.corner.y;
               double pz = this.corner.z;
               if (thin) {
                  m.transformPosition(this.corner.set(this.quadAxis[i], this.quadAxis[i + 1], this.quadAxis[i + 2]));
                  double ox = px - this.corner.x;
                  double oy = py - this.corner.y;
                  double oz = pz - this.corner.z;
                  double r = Math.sqrt(ox * ox + oy * oy + oz * oz);
                  double limit = CloverVfxModels.thinK
                     * Math.max(0.05, this.corner.x * CloverVfxModels.thinX + this.corner.y * CloverVfxModels.thinY + this.corner.z * CloverVfxModels.thinZ);
                  if (r > limit) {
                     px = this.corner.x + ox * (limit / r);
                     py = this.corner.y + oy * (limit / r);
                     pz = this.corner.z + oz * (limit / r);
                  }
               }

               this.xyz[c * 3] = px;
               this.xyz[c * 3 + 1] = py;
               this.xyz[c * 3 + 2] = pz;
            }

            CloverVfxModels.drawingBone = this.quadBone[q];
            this.emit(q, backOnly, sink);
         }
      }

      private void emit(int q, boolean backOnly, CloverVfxModels.QuadSink sink) {
         if (backOnly) {
            double ux = this.xyz[3] - this.xyz[0];
            double uy = this.xyz[4] - this.xyz[1];
            double uz = this.xyz[5] - this.xyz[2];
            double wx = this.xyz[6] - this.xyz[0];
            double wy = this.xyz[7] - this.xyz[1];
            double wz = this.xyz[8] - this.xyz[2];
            double d = (uy * wz - uz * wy) * this.xyz[0] + (uz * wx - ux * wz) * this.xyz[1] + (ux * wy - uy * wx) * this.xyz[2];
            if (this.quadFlip[q] ? d >= 0.0 : d <= 0.0) {
               return;
            }
         }

         for (int k = 0; k < 8; k++) {
            this.st[k] = this.quadSt[q * 8 + k];
         }

         sink.quad(this.xyz, this.st);
      }

      private static float[] toFloats(double[] values) {
         float[] out = new float[values.length];

         for (int i = 0; i < values.length; i++) {
            out[i] = (float)values[i];
         }

         return out;
      }

      private static double nonZero(double s) {
         return s == 0.0 ? 1.0E-4 : s;
      }
   }

   public interface QuadSink {
      void quad(double[] var1, double[] var2);
   }

   private static final class Segment {
      double start;
      double end;
      double[] from;
      double[] to;
      String easing;
      @Nullable
      double[] p0;
      @Nullable
      double[] p3;
   }
}
