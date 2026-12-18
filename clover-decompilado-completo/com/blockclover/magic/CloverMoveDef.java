package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public record CloverMoveDef(
   String id,
   String label,
   String castId,
   double targetDistance,
   Map<String, Double> beats,
   double lastTick,
   int density,
   Map<String, int[]> palettes,
   Map<String, CloverMoveDef.Texture> textures,
   List<CloverMoveDef.Layer> layers,
   CloverMoveDef.Halo halo,
   CloverMoveDef.Mode mode,
   @Nullable CloverUnrealMove.Spec unreal,
   @Nullable String bladeTrail,
   @Nullable CloverBookMotion bookMotion,
   @Nullable CloverMoveDef.Track riderEyes,
   double nearEyeFade,
   double nearEyeImpactFade,
   JsonObject json
) {
   public String book() {
      int cut = this.id.indexOf(95);
      return cut > 0 ? this.id.substring(0, cut) : this.id;
   }

   @Nullable
   public double[] rideEye(double tick) {
      if (this.riderEyes != null && this.riderEyes.keyed() && this.riderEyes.xs.length != 0) {
         int i = Arrays.binarySearch(this.riderEyes.xs, tick);
         if (i >= 0) {
            return (double[])((double[])this.riderEyes.values[i]).clone();
         } else {
            int next = -i - 1;
            if (next != 0 && next != this.riderEyes.xs.length) {
               double u = (tick - this.riderEyes.xs[next - 1]) / (this.riderEyes.xs[next] - this.riderEyes.xs[next - 1]);
               double[] a = (double[])this.riderEyes.values[next - 1];
               double[] b = (double[])this.riderEyes.values[next];
               return new double[]{a[0] + u * (b[0] - a[0]), a[1] + u * (b[1] - a[1]), a[2] + u * (b[2] - a[2])};
            } else {
               return (double[])((double[])this.riderEyes.values[next == 0 ? 0 : next - 1]).clone();
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   public CloverMoveDef.Ride ride() {
      JsonObject r = this.json.has("casterRide") ? this.json.getAsJsonObject("casterRide") : null;
      return r != null && r.has("path")
         ? new CloverMoveDef.Ride(
            r.get("path").getAsString(),
            r.has("params") ? new CloverMoveDef.Params(r.getAsJsonObject("params")) : CloverMoveDef.Params.EMPTY,
            bool(r, "figure", false)
         )
         : null;
   }

   public List<CloverMoveDef.Shake> shakes() {
      if (!this.json.has("shake")) {
         return List.of();
      } else {
         List<CloverMoveDef.Shake> out = new ArrayList<>();

         for (JsonElement e : this.json.getAsJsonArray("shake")) {
            JsonObject s = e.getAsJsonObject();
            JsonArray falloff = s.getAsJsonArray("falloff");
            out.add(
               new CloverMoveDef.Shake(
                  when(s.get("at"), this.beats), num(s, "strength", 1.0), num(s, "ticks", 7.0), falloff.get(0).getAsDouble(), falloff.get(1).getAsDouble()
               )
            );
         }

         return List.copyOf(out);
      }
   }

   private static double when(JsonElement at, Map<String, Double> beats) {
      if (at.getAsJsonPrimitive().isNumber()) {
         return at.getAsDouble();
      } else {
         String text = at.getAsString();
         int sign = Math.max(text.indexOf(43), text.indexOf(45));
         Double beat = beats.get(sign < 0 ? text : text.substring(0, sign));
         if (beat == null) {
            throw new IllegalArgumentException("no beat for '" + text + "'");
         } else {
            return beat + (sign < 0 ? 0.0 : Double.parseDouble(text.substring(sign)));
         }
      }
   }

   public double beat(String name) {
      Double v = this.beats.get(name);
      return v == null ? Double.NaN : v;
   }

   public String firstPalette() {
      return this.palettes.isEmpty() ? null : this.palettes.keySet().iterator().next();
   }

   public CloverMoveDef.Texture texture(String name) {
      CloverMoveDef.Texture t = name == null ? null : this.textures.get(name);
      return t == null ? CloverMoveDef.Texture.NONE : t;
   }

   public static CloverMoveDef load(String moveId) throws IOException {
      String path = "/assets/blockclover/moves/" + moveId + ".json";

      CloverMoveDef var4;
      try (InputStream in = CloverMoveDef.class.getResourceAsStream(path)) {
         if (in == null) {
            throw new IOException("missing " + path);
         }

         try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var4 = parse(JsonParser.parseReader(r).getAsJsonObject());
         }
      }

      return var4;
   }

   public static CloverMoveDef parse(JsonObject j) {
      JsonObject cast = j.has("cast") && j.get("cast").isJsonObject() ? j.getAsJsonObject("cast") : new JsonObject();
      Map<String, Double> beats = new LinkedHashMap<>();
      JsonObject b = j.has("beats") ? j.getAsJsonObject("beats") : (cast.has("beats") ? cast.getAsJsonObject("beats") : new JsonObject());

      for (Entry<String, JsonElement> e : b.entrySet()) {
         beats.put(e.getKey(), e.getValue().getAsDouble());
      }

      Map<String, int[]> palettes = new LinkedHashMap<>();
      if (j.has("palettes")) {
         for (Entry<String, JsonElement> e : j.getAsJsonObject("palettes").entrySet()) {
            JsonArray ramp = e.getValue().getAsJsonArray();
            int[] rgb = new int[ramp.size()];

            for (int i = 0; i < rgb.length; i++) {
               rgb[i] = rgb(ramp.get(i).getAsString());
            }

            palettes.put(e.getKey(), rgb);
         }
      }

      Map<String, CloverMoveDef.Texture> textures = new LinkedHashMap<>();
      if (j.has("textures")) {
         for (Entry<String, JsonElement> e : j.getAsJsonObject("textures").entrySet()) {
            JsonObject t = e.getValue().getAsJsonObject();
            JsonArray f = t.getAsJsonArray("frame");
            textures.put(
               e.getKey(),
               new CloverMoveDef.Texture(
                  str(t, "png", null),
                  f.get(0).getAsInt(),
                  f.get(1).getAsInt(),
                  (int)num(t, "frames", 1.0),
                  (int)num(t, "cols", 1.0),
                  (int)num(t, "gutter", 1.0),
                  bool(t, "color", false),
                  num(t, "glowLuma", 0.75),
                  str(t, "blend", "none"),
                  str(t, "faces", "front"),
                  num(t, "halo", 0.0)
               )
            );
         }
      }

      List<CloverMoveDef.Layer> layers = new ArrayList<>();
      JsonArray ls = j.has("layers") ? j.getAsJsonArray("layers") : new JsonArray();

      for (int i = 0; i < ls.size(); i++) {
         layers.add(layer(ls.get(i).getAsJsonObject(), i, beats));
      }

      double lastTick = j.has("lastTick") ? j.get("lastTick").getAsDouble() : beats.getOrDefault("end", 0.0);
      JsonObject nearEye = j.has("nearEye") && j.get("nearEye").isJsonObject() ? j.getAsJsonObject("nearEye") : null;
      return new CloverMoveDef(
         j.get("id").getAsString(),
         str(j, "label", ""),
         str(cast, "id", j.get("id").getAsString()),
         num(cast, "targetDistance", num(j, "targetDistance", 0.0)),
         Collections.unmodifiableMap(beats),
         lastTick,
         (int)num(j, "density", 64.0),
         Collections.unmodifiableMap(palettes),
         Collections.unmodifiableMap(textures),
         List.copyOf(layers),
         halo(j),
         mode(j),
         CloverUnrealMove.parse(j),
         str(j, "bladeTrail", null),
         CloverBookMotion.parse(cast, lastTick),
         j.has("casterRide") ? CloverMoveDef.Track.parse(j.getAsJsonObject("casterRide").get("keys")) : null,
         nearEye == null ? 0.0 : num(nearEye, "fade", 0.0),
         nearEye == null ? 0.0 : num(nearEye, "impactFade", 0.0),
         j
      );
   }

   private static CloverMoveDef.Halo halo(JsonObject j) {
      JsonObject glow = j.has("glow") && j.get("glow").isJsonObject() ? j.getAsJsonObject("glow") : null;
      if (glow != null && glow.has("halo") && glow.get("halo").isJsonObject()) {
         JsonObject h = glow.getAsJsonObject("halo");
         JsonObject r = h.has("rim") && h.get("rim").isJsonObject() ? h.getAsJsonObject("rim") : null;
         return new CloverMoveDef.Halo(
            rgb(h.get("tint").getAsString()),
            num(h, "strength", 0.0),
            num(h, "radius", 0.0),
            r == null ? null : new CloverMoveDef.Halo.Rim(rgb(r.get("tint").getAsString()), num(r, "width", 0.0)),
            h.has("cap") && h.get("cap").getAsBoolean()
         );
      } else {
         return null;
      }
   }

   private static CloverMoveDef.Mode mode(JsonObject j) {
      if (j.has("mode") && j.get("mode").isJsonObject()) {
         JsonObject m = j.getAsJsonObject("mode");
         return new CloverMoveDef.Mode((int)num(m, "hold", 0.0), (int)num(m, "loop", 0.0), (int)num(m, "end", 0.0));
      } else {
         return null;
      }
   }

   private static int rgb(String hex) {
      return Integer.parseInt(hex.substring(1), 16);
   }

   private static CloverMoveDef.Layer layer(JsonObject l, int index, Map<String, Double> beats) {
      String kind = l.get("kind").getAsString();
      String id = l.get("id").getAsString();
      List<CloverMoveDef.Burst> burst = new ArrayList<>();
      if (l.has("burst")) {
         for (JsonElement e : l.getAsJsonArray("burst")) {
            JsonObject o = e.getAsJsonObject();
            burst.add(new CloverMoveDef.Burst(o.get("at").getAsDouble(), (int)o.get("count").getAsDouble()));
         }
      }

      CloverMoveDef.Shape shape = new CloverMoveDef.Shape("point", null, 0.0, false);
      if (l.has("shape") && l.get("shape").isJsonObject()) {
         JsonObject s = l.getAsJsonObject("shape");
         shape = new CloverMoveDef.Shape(str(s, "type", "point"), CloverMoveDef.Track.parse(s.get("radius")), num(s, "lag", 0.0), bool(s, "even", false));
      }

      List<CloverMoveDef.AnchorShare> anchors = null;
      if (l.has("anchors")) {
         anchors = new ArrayList<>();

         for (JsonElement e : l.getAsJsonArray("anchors")) {
            if (e.isJsonPrimitive()) {
               anchors.add(new CloverMoveDef.AnchorShare(e.getAsString(), true, null));
            } else {
               JsonObject o = e.getAsJsonObject();
               anchors.add(new CloverMoveDef.AnchorShare(o.get("anchor").getAsString(), false, o.has("share") ? o.get("share").getAsDouble() : null));
            }
         }
      }

      List<CloverMoveDef.ClipAt> clips = null;
      if (l.has("clips")) {
         clips = new ArrayList<>();

         for (JsonElement ex : l.getAsJsonArray("clips")) {
            JsonObject o = ex.getAsJsonObject();
            clips.add(new CloverMoveDef.ClipAt(o.get("clip").getAsString(), o.get("at").getAsDouble()));
         }
      }

      JsonObject views = l.has("views") && l.get("views").isJsonObject() ? l.getAsJsonObject("views") : new JsonObject();
      double start = l.has("start") ? l.get("start").getAsDouble() : 0.0;
      double end = l.has("end") ? l.get("end").getAsDouble() : beats.getOrDefault("end", 0.0);
      boolean screen = "screen".equals(kind);
      return new CloverMoveDef.Layer(
         id,
         kind,
         index,
         seedOf(id),
         str(l, "texture", null),
         str(l, "anchor", "world"),
         num(l, "rim", 0.0),
         vec(l, "offset", new double[]{0.0, 0.0, 0.0}),
         CloverMoveDef.PaletteTrack.parse(l.get("palette")),
         CloverMoveDef.Track.parse(l.get("shift")),
         CloverMoveDef.Track.parse(l.get("dissolve")),
         start,
         end,
         l.has("params") && l.get("params").isJsonObject() ? new CloverMoveDef.Params(l.getAsJsonObject("params")) : CloverMoveDef.Params.EMPTY,
         bool(views, "firstPerson", true),
         bool(views, "thirdPerson", true),
         (int)num(l, "density", 0.0),
         num(l, "toward", 0.0),
         List.copyOf(burst),
         num(l, "rate", 0.0),
         num(l, "lifetime", 20.0),
         num(l, "lifetimeJitter", 0.0),
         shape,
         vec(l, "velocity", new double[]{0.0, 0.0, 0.0}),
         num(l, "speed", 0.0),
         num(l, "speedJitter", 0.0),
         vec(l, "direction", new double[]{0.0, 1.0, 0.0}),
         num(l, "spread", 180.0),
         truthy(l.get("radial")),
         num(l, "inherit", 0.0),
         num(l, "gravity", 0.0),
         num(l, "drag", 0.0),
         sizeOf(l.get("size")),
         num(l, "max", 256.0),
         bool(l, "local", false),
         anchors == null ? null : List.copyOf(anchors),
         num(l, "tangential", 0.0),
         CloverMoveDef.Track.parse(l.get("sizeOverAge")),
         CloverMoveDef.Track.parse(l.get("frameOverAge")),
         (int)num(l, "frameVariant", 0.0),
         bool(l, "rotate90", false),
         CloverMoveDef.PaletteTrack.parse(l.get("paletteOverAge")),
         CloverMoveDef.Track.parse(l.get("shiftOverAge")),
         CloverMoveDef.Track.parse(l.get("dissolveOverAge")),
         str(l, "face", "camera"),
         str(l, "span", null),
         bool(l, "smooth", false),
         CloverMoveDef.Track.parse(l.get("frames")),
         str(l, "geo", null),
         str(l, "animation", null),
         l.has("scale") ? CloverMoveDef.Track.parse(l.get("scale")) : CloverMoveDef.Track.constant(1.0),
         str(l, "scalePath", null),
         vec(l, "rotation", new double[]{0.0, 0.0, 0.0}),
         vec(l, "spin", new double[]{0.0, 0.0, 0.0}),
         str(l, "clip", null),
         l.has("clipStart") && !l.get("clipStart").isJsonNull() ? l.get("clipStart").getAsDouble() : null,
         clips == null ? null : List.copyOf(clips),
         str(l, "orient", null),
         CloverMoveDef.Track.parse(l.get("orientRoll")),
         screen ? (l.has("mode") ? CloverMoveDef.Track.parse(l.get("mode")) : CloverMoveDef.Track.constant("flash")) : null,
         screen ? (l.has("intensity") ? CloverMoveDef.Track.parse(l.get("intensity")) : CloverMoveDef.Track.constant(1.0)) : null,
         vec(l, "falloff", new double[]{16.0, 48.0}),
         num(l, "rays", 0.0),
         str(l, "element", null),
         l.has("strength") ? CloverMoveDef.Track.parse(l.get("strength")) : CloverMoveDef.Track.constant(1.0),
         num(l, "cullNear", 0.0),
         num(l, "spawnPhase", 0.0),
         num(l, "align", 0.0),
         l.has("settle") ? new double[]{l.getAsJsonObject("settle").get("height").getAsDouble(), l.getAsJsonObject("settle").get("slide").getAsDouble()} : null,
         l.getAsJsonObject("kit"),
         (int)num(l, "seedPeriod", 0.0),
         stringList(l.get("skill")),
         stringList(l.get("skillNot")),
         parseSkillScale(l.get("skillScale")),
         parseSkillExtend(l.get("skillExtend")),
         parseSkillClip(l.get("skillClip")),
         str(l, "lookPath", null),
         num(l, "recipientEyeFade", 0.0),
         num(l, "impactFade", 0.0),
         parseDefenderSightline(l.get("defenderSightline")),
         bool(views, "caster", true),
         bool(views, "others", true),
         bool(l, "overArm", false),
         str(l, "bonePitch", null),
         parseKitSpec(l.get("kit")),
         bool(l, "requiresSwordHit", false),
         str(l, "hiltCheck", null),
         bool(l, "hiltClip", false)
      );
   }

   private static List<String> stringList(@Nullable JsonElement e) {
      if (e != null && !e.isJsonNull()) {
         if (e.isJsonPrimitive()) {
            return List.of(e.getAsString());
         } else if (!e.isJsonArray()) {
            return List.of();
         } else {
            JsonArray a = e.getAsJsonArray();
            List<String> out = new ArrayList<>(a.size());

            for (JsonElement item : a) {
               if (item.isJsonPrimitive()) {
                  out.add(item.getAsString());
               }
            }

            return List.copyOf(out);
         }
      } else {
         return List.of();
      }
   }

   @Nullable
   private static CloverMoveDef.SkillScale parseSkillScale(@Nullable JsonElement e) {
      if (e != null && e.isJsonObject()) {
         JsonObject o = e.getAsJsonObject();
         double base = num(o, "base", 0.0);
         if (base > 0.0 && o.has("add") && o.get("add").isJsonArray()) {
            List<CloverMoveDef.HookRef> refs = new ArrayList<>();

            for (JsonElement item : o.getAsJsonArray("add")) {
               if (item.isJsonObject()) {
                  JsonObject r = item.getAsJsonObject();
                  String hook = str(r, "hook", null);
                  String key = str(r, "key", null);
                  if (hook != null && key != null) {
                     refs.add(new CloverMoveDef.HookRef(hook, key, ""));
                  }
               }
            }

            return refs.isEmpty() ? null : new CloverMoveDef.SkillScale(base, List.copyOf(refs));
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static List<CloverMoveDef.HookRef> parseSkillExtend(@Nullable JsonElement e) {
      if (e != null && e.isJsonArray()) {
         List<CloverMoveDef.HookRef> refs = new ArrayList<>();

         for (JsonElement item : e.getAsJsonArray()) {
            if (item.isJsonObject()) {
               JsonObject r = item.getAsJsonObject();
               String hook = str(r, "hook", null);
               String key = str(r, "key", null);
               if (hook != null && key != null) {
                  refs.add(new CloverMoveDef.HookRef(hook, key, str(r, "unit", "ticks")));
               }
            }
         }

         return refs.isEmpty() ? List.of() : List.copyOf(refs);
      } else {
         return List.of();
      }
   }

   @Nullable
   private static CloverMoveDef.SkillClip parseSkillClip(@Nullable JsonElement e) {
      if (e != null && e.isJsonObject()) {
         JsonObject o = e.getAsJsonObject();
         String skill = str(o, "skill", null);
         String clip = str(o, "clip", null);
         return skill != null && clip != null ? new CloverMoveDef.SkillClip(skill, clip, num(o, "recipientEyeFade", 0.0)) : null;
      } else {
         return null;
      }
   }

   @Nullable
   public static CloverMoveDef.DefenderSightline parseDefenderSightline(@Nullable JsonElement e) {
      if (e != null && e.isJsonObject()) {
         JsonObject o = e.getAsJsonObject();
         boolean hasOutside = o.has("outside") && o.get("outside").isJsonPrimitive();
         return new CloverMoveDef.DefenderSightline(
            num(o, "width", 0.0),
            num(o, "range", 0.0),
            num(o, "height", 0.0),
            hasOutside ? o.get("outside").getAsDouble() : 0.0,
            hasOutside,
            bool(o, "afterRelease", false),
            bool(o, "afterLift", false),
            bool(o, "afterImpact", false)
         );
      } else {
         return null;
      }
   }

   @Nullable
   private static CloverMoveDef.KitSpec parseKitSpec(@Nullable JsonElement e) {
      if (e != null && e.isJsonObject()) {
         JsonObject k = e.getAsJsonObject();
         return new CloverMoveDef.KitSpec(
            str(k, "fallback", "normal"),
            str(k, "each", null),
            stringList(k.get("kinds")),
            str(k, "at", null),
            bool(k, "own", false),
            (int)num(k, "after", 0.0),
            (int)num(k, "max", 12.0),
            bool(k, "turn", false),
            bool(k, "fixed", false),
            bool(k, "hideRecipientEyes", false),
            bool(k, "onlyRecipientEyes", false),
            str(k, "on", "enter"),
            stringList(k.get("reason")),
            num(k, "out", 0.0)
         );
      } else {
         return null;
      }
   }

   public static long seedOf(String text) {
      int h = -2128831035;

      for (int i = 0; i < text.length(); i++) {
         h = (h ^ text.charAt(i)) * 16777619;
      }

      return h & 4294967295L;
   }

   private static Object value(JsonElement e) {
      if (e == null || e.isJsonNull()) {
         return null;
      } else if (e.isJsonPrimitive()) {
         return e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : e.getAsString();
      } else if (e.isJsonArray()) {
         return numbers(e.getAsJsonArray());
      } else {
         JsonObject o = e.getAsJsonObject();
         JsonElement loop = o.get("loop");
         boolean range = loop != null && loop.isJsonArray();
         return new CloverMoveDef.FrameSpec(
            range,
            range ? loop.getAsJsonArray().get(0).getAsInt() : 0,
            range ? loop.getAsJsonArray().get(1).getAsInt() : 0,
            num(o, "fps", 0.0),
            num(o, "ticksPerFrame", 0.0),
            loop != null && !loop.isJsonNull() && (!loop.isJsonPrimitive() || !loop.getAsJsonPrimitive().isBoolean() || loop.getAsBoolean())
         );
      }
   }

   private static double[] sizeOf(JsonElement e) {
      if (e != null && !e.isJsonNull()) {
         return e.isJsonArray() ? numbers(e.getAsJsonArray()) : new double[]{e.getAsDouble()};
      } else {
         return null;
      }
   }

   static double[] numbers(JsonArray a) {
      double[] out = new double[a.size()];

      for (int i = 0; i < out.length; i++) {
         out[i] = a.get(i).getAsDouble();
      }

      return out;
   }

   private static double num(JsonObject o, String key, double fallback) {
      JsonElement e = o.get(key);
      return e != null && !e.isJsonNull() ? e.getAsDouble() : fallback;
   }

   private static String str(JsonObject o, String key, String fallback) {
      JsonElement e = o.get(key);
      return e != null && !e.isJsonNull() ? e.getAsString() : fallback;
   }

   private static boolean bool(JsonObject o, String key, boolean fallback) {
      JsonElement e = o.get(key);
      return e != null && !e.isJsonNull() ? e.getAsBoolean() : fallback;
   }

   private static boolean truthy(JsonElement e) {
      return e != null && e.isJsonPrimitive() && (e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() != 0.0 : e.getAsBoolean());
   }

   private static double[] vec(JsonObject o, String key, double[] fallback) {
      JsonElement e = o.get(key);
      return e != null && !e.isJsonNull() ? numbers(e.getAsJsonArray()) : fallback;
   }

   public record AnchorShare(String anchor, boolean named, Double share) {
   }

   public record Burst(double at, int count) {
   }

   public record ClipAt(String clip, double at) {
   }

   public record DefenderSightline(
      double width, double range, double height, double outside, boolean hasOutside, boolean afterRelease, boolean afterLift, boolean afterImpact
   ) {
   }

   public record FrameSpec(boolean hasRange, int from, int to, double fps, double ticksPerFrame, boolean loop) {
   }

   public record Halo(int tint, double strength, double radius, CloverMoveDef.Halo.Rim rim, boolean cap) {
      public record Rim(int tint, double width) {
      }
   }

   public record HookRef(String hook, String key, String unit) {
   }

   public record KitSpec(
      String fallback,
      @Nullable String each,
      List<String> kinds,
      @Nullable String at,
      boolean own,
      int after,
      int max,
      boolean turn,
      boolean fixed,
      boolean hideRecipientEyes,
      boolean onlyRecipientEyes,
      String on,
      List<String> reason,
      double out
   ) {
      public static final int DEFAULT_MAX = 12;

      public boolean matchesKind(String kind) {
         return this.kinds.isEmpty() || this.kinds.contains(kind);
      }
   }

   public record Layer(
      String id,
      String kind,
      int index,
      long seed,
      String texture,
      String anchor,
      double rim,
      double[] offset,
      CloverMoveDef.PaletteTrack palette,
      CloverMoveDef.Track shift,
      CloverMoveDef.Track dissolve,
      double start,
      double end,
      CloverMoveDef.Params params,
      boolean firstPerson,
      boolean thirdPerson,
      int density,
      double toward,
      List<CloverMoveDef.Burst> burst,
      double rate,
      double lifetime,
      double lifetimeJitter,
      CloverMoveDef.Shape shape,
      double[] velocity,
      double speed,
      double speedJitter,
      double[] direction,
      double spread,
      boolean radial,
      double inherit,
      double gravity,
      double drag,
      double[] size,
      double max,
      boolean local,
      List<CloverMoveDef.AnchorShare> anchors,
      double tangential,
      CloverMoveDef.Track sizeOverAge,
      CloverMoveDef.Track frameOverAge,
      int frameVariant,
      boolean rotate90,
      CloverMoveDef.PaletteTrack paletteOverAge,
      CloverMoveDef.Track shiftOverAge,
      CloverMoveDef.Track dissolveOverAge,
      String face,
      String span,
      boolean smooth,
      CloverMoveDef.Track frames,
      String geo,
      String animation,
      CloverMoveDef.Track scale,
      String scalePath,
      double[] rotation,
      double[] spin,
      String clip,
      Double clipStart,
      List<CloverMoveDef.ClipAt> clips,
      String orient,
      CloverMoveDef.Track orientRoll,
      CloverMoveDef.Track mode,
      CloverMoveDef.Track intensity,
      double[] falloff,
      double rays,
      String element,
      CloverMoveDef.Track strength,
      double cullNear,
      double spawnPhase,
      double align,
      @Nullable double[] settle,
      @Nullable JsonObject kit,
      int seedPeriod,
      List<String> skill,
      List<String> skillNot,
      @Nullable CloverMoveDef.SkillScale skillScale,
      List<CloverMoveDef.HookRef> skillExtend,
      @Nullable CloverMoveDef.SkillClip skillClip,
      @Nullable String lookPath,
      double recipientEyeFade,
      double impactFade,
      @Nullable CloverMoveDef.DefenderSightline defenderSightline,
      boolean viewsCaster,
      boolean viewsOthers,
      boolean overArm,
      @Nullable String bonePitch,
      @Nullable CloverMoveDef.KitSpec kitSpec,
      boolean requiresSwordHit,
      @Nullable String hiltCheck,
      boolean hiltClip
   ) {
      public boolean isEmitter() {
         return "emitter".equals(this.kind);
      }

      public boolean activeFor(@Nullable SkillBuild build) {
         if (!this.skill.isEmpty()) {
            if (build == null || build.isEmpty()) {
               return false;
            }

            boolean matched = false;

            for (String node : this.skill) {
               if (build.active(node)) {
                  matched = true;
                  break;
               }
            }

            if (!matched) {
               return false;
            }
         }

         if (!this.skillNot.isEmpty() && build != null && !build.isEmpty()) {
            for (String nodex : this.skillNot) {
               if (build.active(nodex)) {
                  return false;
               }
            }
         }

         return true;
      }

      public boolean isSkillCueLayer() {
         return this.kitSpec != null && "skills".equals(this.kitSpec.each());
      }
   }

   public record Mode(int hold, int loop, int end) {
   }

   public record PaletteTrack(String name, double[] xs, String[] names, double[] blends) {
      static CloverMoveDef.PaletteTrack parse(JsonElement e) {
         if (e != null && !e.isJsonNull()) {
            if (e.isJsonPrimitive()) {
               return new CloverMoveDef.PaletteTrack(e.getAsString(), null, null, null);
            } else {
               JsonArray a = e.getAsJsonArray();
               double[] xs = new double[a.size()];
               String[] names = new String[a.size()];
               double[] blends = new double[a.size()];

               for (int i = 0; i < a.size(); i++) {
                  JsonArray k = a.get(i).getAsJsonArray();
                  xs[i] = k.get(0).getAsDouble();
                  names[i] = k.get(1).getAsString();
                  blends[i] = k.size() > 2 && k.get(2).isJsonPrimitive() ? k.get(2).getAsDouble() : 0.0;
               }

               return new CloverMoveDef.PaletteTrack(null, xs, names, blends);
            }
         } else {
            return null;
         }
      }
   }

   public record Params(JsonObject json) {
      static final CloverMoveDef.Params EMPTY = new CloverMoveDef.Params(new JsonObject());

      public double num(String key, double fallback) {
         JsonElement e = this.json.get(key);
         return e != null && !e.isJsonNull() ? e.getAsDouble() : fallback;
      }

      public double[] vec(String key, double[] fallback) {
         JsonElement e = this.json.get(key);
         return e != null && !e.isJsonNull() ? CloverMoveDef.numbers(e.getAsJsonArray()) : fallback;
      }

      public String str(String key, String fallback) {
         JsonElement e = this.json.get(key);
         return e != null && !e.isJsonNull() ? e.getAsString() : fallback;
      }

      public double[] row(String key, int index) {
         return CloverMoveDef.numbers(this.json.getAsJsonArray(key).get(index).getAsJsonArray());
      }
   }

   public record Ride(String path, CloverMoveDef.Params params, boolean figure) {
      @Nullable
      public double[] at(CloverMoveDef def, double tick, CloverMoveCore.Env env, CloverMoveMotion motion) {
         return motion.path(this.path, tick, new CloverMoveMotion.Context(0.0, def.lastTick, def, this.params, env));
      }
   }

   public record Shake(double at, double strength, double ticks, double near, double far) {
   }

   public record Shape(String type, CloverMoveDef.Track radius, double lag, boolean even) {
   }

   public record SkillClip(String skill, String clip, double recipientEyeFade) {
   }

   public record SkillScale(double base, List<CloverMoveDef.HookRef> add) {
   }

   public record Texture(
      String png, int frameW, int frameH, int frames, int cols, int gutter, boolean color, double glowLuma, String blend, String faces, double halo
   ) {
      static final CloverMoveDef.Texture NONE = new CloverMoveDef.Texture(null, 1, 1, 1, 1, 1, false, 0.75, "none", "front", 0.0);
   }

   public static final class Track {
      final Object constant;
      final double[] xs;
      final Object[] values;
      final String[] eases;

      private Track(Object constant, double[] xs, Object[] values, String[] eases) {
         this.constant = constant;
         this.xs = xs;
         this.values = values;
         this.eases = eases;
      }

      public static CloverMoveDef.Track constant(Object value) {
         return new CloverMoveDef.Track(value, null, null, null);
      }

      public boolean keyed() {
         return this.xs != null;
      }

      public static CloverMoveDef.Track parse(JsonElement e) {
         if (e != null && !e.isJsonNull()) {
            if (e.isJsonArray() && !e.getAsJsonArray().isEmpty() && e.getAsJsonArray().get(0).isJsonArray()) {
               JsonArray a = e.getAsJsonArray();
               double[] xs = new double[a.size()];
               Object[] vs = new Object[a.size()];
               String[] es = new String[a.size()];

               for (int i = 0; i < a.size(); i++) {
                  JsonArray k = a.get(i).getAsJsonArray();
                  xs[i] = k.get(0).getAsDouble();
                  vs[i] = CloverMoveDef.value(k.get(1));
                  es[i] = k.size() > 2 && !k.get(2).isJsonNull() ? k.get(2).getAsString() : null;
               }

               return new CloverMoveDef.Track(null, xs, vs, es);
            } else {
               return constant(CloverMoveDef.value(e));
            }
         } else {
            return null;
         }
      }
   }
}
