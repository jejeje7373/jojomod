package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

public final class CloverClipCore {
   public static final int CLIP_BLEND_TICKS = 2;
   public static final double WALK_SPEED = 4.317;
   public static final double SPRINT_SPEED = 5.612;
   private static final double DEG = Math.PI / 180.0;
   public static final CloverClipCore.Source CLASSPATH = CloverClipCore::resource;

   private CloverClipCore() {
   }

   private static double num(JsonElement v) {
      if (v.getAsJsonPrimitive().isNumber()) {
         return v.getAsDouble();
      } else {
         try {
            double n = Double.parseDouble(v.getAsString().trim());
            return Double.isFinite(n) ? n : 0.0;
         } catch (NumberFormatException var3) {
            return 0.0;
         }
      }
   }

   private static double[] vec(JsonElement raw) {
      if (raw == null || raw.isJsonNull()) {
         return null;
      } else if (raw.isJsonArray()) {
         JsonArray a = raw.getAsJsonArray();
         if (a.size() == 1) {
            double n = num(a.get(0));
            return new double[]{n, n, n};
         } else {
            double[] out = new double[a.size()];

            for (int i = 0; i < out.length; i++) {
               out[i] = num(a.get(i));
            }

            return out;
         }
      } else if (raw.isJsonPrimitive()) {
         double n = num(raw);
         return new double[]{n, n, n};
      } else {
         JsonObject o = raw.getAsJsonObject();
         return o.has("vector") && !o.get("vector").isJsonNull() ? vec(o.get("vector")) : null;
      }
   }

   private static String easingOf(JsonElement o) {
      if (o != null && o.isJsonObject()) {
         JsonObject j = o.getAsJsonObject();
         if (j.has("lerp_mode") && !j.get("lerp_mode").isJsonNull()) {
            return j.get("lerp_mode").getAsString();
         } else {
            return j.has("easing") && !j.get("easing").isJsonNull() ? j.get("easing").getAsString() : "linear";
         }
      } else {
         return "linear";
      }
   }

   private static List<CloverClipCore.Key> expand(JsonElement raw) {
      if (raw != null && !raw.isJsonNull()) {
         double[] direct = vec(raw);
         if (direct != null) {
            return List.of(new CloverClipCore.Key(0.0, direct, "linear"));
         } else if (!raw.isJsonObject()) {
            return null;
         } else {
            List<Entry<Double, JsonElement>> entries = new ArrayList<>();

            for (Entry<String, JsonElement> e : raw.getAsJsonObject().entrySet()) {
               double t;
               try {
                  t = Double.parseDouble(e.getKey());
               } catch (NumberFormatException var10) {
                  continue;
               }

               if (Double.isFinite(t)) {
                  entries.add(Map.entry(t, e.getValue()));
               }
            }

            entries.sort(Entry.comparingByKey());
            List<CloverClipCore.Key> out = new ArrayList<>();

            for (Entry<Double, JsonElement> e : entries) {
               double time = e.getKey();
               JsonElement v = e.getValue();
               if (v.isJsonObject() && (has(v, "pre") || has(v, "post"))) {
                  JsonObject o = v.getAsJsonObject();
                  if (has(v, "pre")) {
                     out.add(
                        new CloverClipCore.Key(time - 1.0E-5, vec(o.get("pre")), "linear".equals(easingOf(o.get("pre"))) ? easingOf(v) : easingOf(o.get("pre")))
                     );
                  }

                  if (has(v, "vector")) {
                     out.add(new CloverClipCore.Key(time, vec(o.get("vector")), easingOf(v)));
                  }

                  if (has(v, "post")) {
                     out.add(new CloverClipCore.Key(time + 1.0E-5, vec(o.get("post")), easingOf(o.get("post"))));
                  }
               } else {
                  double[] value = vec(v);
                  if (value != null) {
                     out.add(new CloverClipCore.Key(time, value, easingOf(v)));
                  }
               }
            }

            return out.isEmpty() ? null : out;
         }
      } else {
         return null;
      }
   }

   private static boolean has(JsonElement o, String key) {
      return o.getAsJsonObject().has(key) && !o.getAsJsonObject().get(key).isJsonNull();
   }

   private static CloverClipCore.Segment[] segments(List<CloverClipCore.Key> keys) {
      if (keys == null) {
         return null;
      } else {
         boolean single = keys.size() == 1;
         CloverClipCore.Segment[] segs = new CloverClipCore.Segment[keys.size()];

         for (int i = 0; i < segs.length; i++) {
            CloverClipCore.Key k = keys.get(i);
            segs[i] = new CloverClipCore.Segment(
               i == 0 ? 0.0 : keys.get(i - 1).time(),
               k.time(),
               i == 0 ? k.value() : keys.get(i - 1).value(),
               k.value(),
               single ? "linear" : String.valueOf(k.easing()).toLowerCase(Locale.ROOT),
               null,
               null
            );
         }

         for (int i = 0; i < segs.length; i++) {
            CloverClipCore.Segment s = segs[i];
            if (s.easing().equals("catmullrom")) {
               segs[i] = new CloverClipCore.Segment(
                  s.start(), s.end(), s.from(), s.to(), s.easing(), i == 0 ? s.from() : segs[i - 1].to(), i + 1 < segs.length ? segs[i + 1].to() : s.to()
               );
            }
         }

         return segs;
      }
   }

   private static double spline(double t, double p0, double p1, double p2, double p3) {
      return 0.5 * (2.0 * p1 + (p2 - p0) * t + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t * t + (3.0 * p1 - p0 - 3.0 * p2 + p3) * t * t * t);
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

   private static double[] evalSegs(CloverClipCore.Segment[] segs, double time, int mode) {
      CloverClipCore.Segment s = segs[segs.length - 1];
      double x;
      double y;
      double z;
      if (time >= s.end()) {
         double[] to = s.to();
         x = to[0];
         y = to[1];
         z = to[2];
      } else {
         for (CloverClipCore.Segment candidate : segs) {
            if (time < candidate.end()) {
               s = candidate;
               break;
            }
         }

         double len = s.end() - s.start();
         double d = len <= 0.0 ? 1.0 : Math.min(1.0, Math.max(0.0, (time - s.start()) / len));
         if (d >= 1.0) {
            double[] to = s.to();
            x = to[0];
            y = to[1];
            z = to[2];
         } else if (s.easing().equals("catmullrom")) {
            double[] p0 = s.p0();
            double[] from = s.from();
            double[] to = s.to();
            double[] p3 = s.p3();
            x = spline(d, p0[0], from[0], to[0], p3[0]);
            y = spline(d, p0[1], from[1], to[1], p3[1]);
            z = spline(d, p0[2], from[2], to[2], p3[2]);
         } else {
            double k = ease(s.easing(), d);
            double[] from = s.from();
            double[] to = s.to();
            x = from[0] + (to[0] - from[0]) * k;
            y = from[1] + (to[1] - from[1]) * k;
            z = from[2] + (to[2] - from[2]) * k;
         }
      }
      return switch (mode) {
         case 1 -> new double[]{-x * (Math.PI / 180.0), -y * (Math.PI / 180.0), z * (Math.PI / 180.0)};
         case 2 -> new double[]{-x, y, z};
         default -> new double[]{x, y, z};
      };
   }

   public static Map<String, CloverClipCore.Clip> parseAnimations(JsonObject json) {
      Map<String, CloverClipCore.Clip> clips = new LinkedHashMap<>();
      if (json.has("animations")) {
         for (Entry<String, JsonElement> e : json.getAsJsonObject("animations").entrySet()) {
            clips.put(e.getKey(), new CloverClipCore.Clip(e.getKey(), e.getValue().getAsJsonObject()));
         }
      }

      return Collections.unmodifiableMap(clips);
   }

   public static CloverClipCore.ArmPose fpArmAt(JsonObject fpArm, double tick, boolean off) {
      JsonArray keys = null;
      if (fpArm != null) {
         JsonObject row = off ? (fpArm.has("off") && fpArm.get("off").isJsonObject() ? fpArm.getAsJsonObject("off") : null) : fpArm;
         if (row != null && row.has("keys") && row.get("keys").isJsonArray()) {
            keys = row.getAsJsonArray("keys");
         }
      }

      if (keys != null && !keys.isEmpty()) {
         if (tick <= keyTick(keys, 0)) {
            return armVal(keys, 0);
         } else {
            for (int i = 1; i < keys.size(); i++) {
               if (!(tick > keyTick(keys, i))) {
                  CloverClipCore.ArmPose a = armVal(keys, i - 1);
                  CloverClipCore.ArmPose b = armVal(keys, i);
                  double span = keyTick(keys, i) - keyTick(keys, i - 1);
                  JsonArray k = keys.get(i).getAsJsonArray();
                  String e = k.size() > 2 && !k.get(2).isJsonNull() ? k.get(2).getAsString().toLowerCase(Locale.ROOT) : "linear";
                  double x = span > 0.0 ? (tick - keyTick(keys, i - 1)) / span : 1.0;
                  double f = e.equals("catmullrom") ? x * x * (3.0 - 2.0 * x) : ease(e, x);
                  double[] rot = new double[3];
                  double[] pos = new double[3];

                  for (int j = 0; j < 3; j++) {
                     rot[j] = a.rot()[j] + (b.rot()[j] - a.rot()[j]) * f;
                     pos[j] = a.pos()[j] + (b.pos()[j] - a.pos()[j]) * f;
                  }

                  return new CloverClipCore.ArmPose(rot, pos);
               }
            }

            return armVal(keys, keys.size() - 1);
         }
      } else {
         return new CloverClipCore.ArmPose(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, 0.0});
      }
   }

   private static double keyTick(JsonArray keys, int i) {
      return keys.get(i).getAsJsonArray().get(0).getAsDouble();
   }

   private static CloverClipCore.ArmPose armVal(JsonArray keys, int i) {
      JsonObject v = keys.get(i).getAsJsonArray().get(1).getAsJsonObject();
      return new CloverClipCore.ArmPose(
         v.has("rot") ? CloverMoveDef.numbers(v.getAsJsonArray("rot")) : new double[]{0.0, 0.0, 0.0},
         v.has("pos") ? CloverMoveDef.numbers(v.getAsJsonArray("pos")) : new double[]{0.0, 0.0, 0.0}
      );
   }

   public static CloverClipCore.BodyClip loadBodyClip(String id) throws IOException {
      return loadBodyClip(id, CLASSPATH);
   }

   public static CloverClipCore.BodyClip loadBodyClip(String id, CloverClipCore.Source source) throws IOException {
      JsonObject clip = source.read("/assets/blockclover/clips/" + id + ".json");
      CloverClipCore.Clip anim = parseAnimations(source.read("/assets/blockclover/clips/" + id + ".animation.json")).get("clip_" + id);
      if (anim == null) {
         throw new IOException("clips/" + id + ".animation.json has no clip_" + id);
      } else {
         double lastPlantTick = 0.0;
         if (clip.has("planted")) {
            for (JsonElement contact : clip.getAsJsonArray("planted")) {
               lastPlantTick = Math.max(lastPlantTick, contact.getAsJsonObject().get("to").getAsDouble());
            }
         }

         return new CloverClipCore.BodyClip(
            id,
            clip.get("length").getAsInt(),
            clip.has("speed") ? clip.get("speed").getAsDouble() : 0.0,
            !clip.has("loop") || clip.get("loop").getAsBoolean(),
            lastPlantTick,
            clip.has("fpArm") && clip.get("fpArm").isJsonObject() ? clip.getAsJsonObject("fpArm") : null,
            anim
         );
      }
   }

   static JsonObject resource(String path) throws IOException {
      JsonObject var3;
      try (InputStream in = CloverClipCore.class.getResourceAsStream(path)) {
         if (in == null) {
            throw new IOException("missing " + path);
         }

         try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var3 = JsonParser.parseReader(r).getAsJsonObject();
         }
      }

      return var3;
   }

   public static double wrapDegrees(double v) {
      double f = v % 360.0;
      return f >= 180.0 ? f - 360.0 : (f < -180.0 ? f + 360.0 : f);
   }

   public static Map<String, CloverClipCore.BonePose> blend(Map<String, CloverClipCore.BonePose> from, Map<String, CloverClipCore.BonePose> to, double since) {
      double k = since / 2.0;
      if (!(k >= 1.0) && from != null) {
         k = Math.max(0.0, k);
         Map<String, CloverClipCore.BonePose> out = new LinkedHashMap<>();
         Set<String> names = new LinkedHashSet<>(from.keySet());
         names.addAll(to.keySet());
         double[] zero = new double[]{0.0, 0.0, 0.0};
         double[] one = new double[]{1.0, 1.0, 1.0};

         for (String name : names) {
            CloverClipCore.BonePose a = from.get(name);
            CloverClipCore.BonePose b = to.get(name);
            double[] ar = a != null && a.rot() != null ? wrapRot(a.rot()) : zero;
            double[] ap = a != null && a.pos() != null ? a.pos() : zero;
            double[] as = a != null && a.scale() != null ? a.scale() : one;
            double[] br = b != null && b.rot() != null ? b.rot() : zero;
            double[] bp = b != null && b.pos() != null ? b.pos() : zero;
            double[] bs = b != null && b.scale() != null ? b.scale() : one;
            out.put(name, new CloverClipCore.BonePose(lerp3(ar, br, k), lerp3(ap, bp, k), lerp3(as, bs, k)));
         }

         return out;
      } else {
         return to;
      }
   }

   private static double[] wrapRot(double[] rot) {
      return new double[]{
         wrapDegrees(rot[0] / (Math.PI / 180.0)) * (Math.PI / 180.0),
         wrapDegrees(rot[1] / (Math.PI / 180.0)) * (Math.PI / 180.0),
         wrapDegrees(rot[2] / (Math.PI / 180.0)) * (Math.PI / 180.0)
      };
   }

   private static double[] lerp3(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   public record ArmPose(double[] rot, double[] pos) {
   }

   public record BodyClip(String id, int length, double speed, boolean loop, double lastPlantTick, JsonObject fpArm, CloverClipCore.Clip animation) {
      public double tickAt(double tick) {
         if (!this.loop) {
            return Math.clamp(tick, 0.0, (double)this.length);
         } else {
            double t = tick % this.length;
            return t < 0.0 ? t + this.length : t;
         }
      }

      public Map<String, CloverClipCore.BonePose> sampleTick(double tick) {
         return this.animation.sample(this.tickAt(tick) / 20.0);
      }
   }

   public record BonePose(double[] rot, double[] pos, double[] scale) {
   }

   public static final class Clip {
      public final String name;
      public final double length;
      private final CloverClipCore.Clip.BoneEntry[] entries;

      Clip(String name, JsonObject raw) {
         this.name = name;
         double maxTime = 0.0;
         JsonObject bs = raw.has("bones") ? raw.getAsJsonObject("bones") : new JsonObject();
         List<CloverClipCore.Clip.BoneEntry> list = new ArrayList<>(bs.size());

         for (Entry<String, JsonElement> e : bs.entrySet()) {
            JsonObject ch = e.getValue().getAsJsonObject();
            CloverClipCore.Clip.Channels c = new CloverClipCore.Clip.Channels(
               CloverClipCore.segments(CloverClipCore.expand(ch.get("rotation"))),
               CloverClipCore.segments(CloverClipCore.expand(ch.get("position"))),
               CloverClipCore.segments(CloverClipCore.expand(ch.get("scale")))
            );
            if (c.rotation() != null) {
               maxTime = Math.max(maxTime, c.rotation()[c.rotation().length - 1].end());
            }

            if (c.position() != null) {
               maxTime = Math.max(maxTime, c.position()[c.position().length - 1].end());
            }

            if (c.scale() != null) {
               maxTime = Math.max(maxTime, c.scale()[c.scale().length - 1].end());
            }

            list.add(new CloverClipCore.Clip.BoneEntry(e.getKey(), c));
         }

         this.entries = list.toArray(CloverClipCore.Clip.BoneEntry[]::new);
         double fileLength = raw.has("animation_length") ? raw.get("animation_length").getAsDouble() : 0.0;
         this.length = fileLength != 0.0 ? fileLength : maxTime;
      }

      public Map<String, CloverClipCore.BonePose> sample(double t) {
         double time = Math.max(0.0, t);
         Map<String, CloverClipCore.BonePose> pose = new LinkedHashMap<>(this.entries.length * 2);

         for (CloverClipCore.Clip.BoneEntry e : this.entries) {
            CloverClipCore.Clip.Channels ch = e.channels();
            double[] rot = ch.rotation() != null ? CloverClipCore.evalSegs(ch.rotation(), time, 1) : null;
            double[] pos = ch.position() != null ? CloverClipCore.evalSegs(ch.position(), time, 2) : null;
            double[] scale = ch.scale() != null ? CloverClipCore.evalSegs(ch.scale(), time, 0) : null;
            pose.put(e.name(), new CloverClipCore.BonePose(rot, pos, scale));
         }

         return pose;
      }

      private record BoneEntry(String name, CloverClipCore.Clip.Channels channels) {
      }

      private record Channels(CloverClipCore.Segment[] rotation, CloverClipCore.Segment[] position, CloverClipCore.Segment[] scale) {
      }
   }

   private record Key(double time, double[] value, String easing) {
   }

   private record Segment(double start, double end, double[] from, double[] to, String easing, double[] p0, double[] p3) {
   }

   @FunctionalInterface
   public interface Source {
      JsonObject read(String var1) throws IOException;
   }
}
