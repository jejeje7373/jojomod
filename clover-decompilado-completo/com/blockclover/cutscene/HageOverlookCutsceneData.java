package com.blockclover.cutscene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class HageOverlookCutsceneData {
   public static final String RESOURCE = "/assets/blockclover/cutscenes/hage_overlook.json";
   public static final String CUTSCENE_ID = "hage_overlook_demon_skull";
   public static final String SKULL_REVEAL = "skull_reveal";
   public static final String HAGE_OVERLOOK = "hage_overlook";
   public static final double DEFAULT_MAX_RADIUS_BLOCKS = 75.0;
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   @Nullable
   private static volatile HageOverlookCutsceneData instance;
   private static final Map<String, HageOverlookCutsceneData> SCENES = new ConcurrentHashMap<>();
   public final double duration;
   public final double entrySeconds;
   public final double returnSeconds;
   private final double glideEdge;
   private final double cutDissolve;
   public final double maxRadiusBlocks;
   public final Vec3 origin;
   @Nullable
   public final Vec3 viewCentre;
   public final List<HageOverlookCutsceneData.Veil> veils;
   public final double overlayFadeOutSeconds;
   private final HageOverlookCutsceneData.Shot[] shots;
   private final List<HageOverlookCutsceneData.TitleCard> titles;
   private final List<HageOverlookCutsceneData.Caption> captions;

   private HageOverlookCutsceneData(JsonObject root) {
      this.duration = root.get("duration").getAsDouble();
      this.entrySeconds = root.get("entrySeconds").getAsDouble();
      this.returnSeconds = root.get("returnSeconds").getAsDouble();
      this.glideEdge = root.has("glideEdge") ? root.get("glideEdge").getAsDouble() : 0.0;
      this.cutDissolve = root.has("cutDissolve") ? root.get("cutDissolve").getAsDouble() : 0.0;
      if (this.glideEdge >= 0.0 && this.glideEdge <= 0.5 && this.cutDissolve >= 0.0) {
         this.maxRadiusBlocks = root.has("maxRadiusBlocks") ? root.get("maxRadiusBlocks").getAsDouble() : 75.0;
         this.origin = vec3(root.getAsJsonArray("origin"));
         this.viewCentre = root.has("viewCentre") ? vec3(root.getAsJsonArray("viewCentre")) : null;
         List<HageOverlookCutsceneData.Veil> veilList = new ArrayList<>();
         if (root.has("veils")) {
            for (JsonElement el : root.getAsJsonArray("veils")) {
               JsonObject v = el.getAsJsonObject();
               veilList.add(
                  new HageOverlookCutsceneData.Veil(
                     v.get("id").getAsString(),
                     v.get("at").getAsDouble(),
                     v.get("hold").getAsDouble(),
                     v.get("fade").getAsDouble(),
                     v.get("viewCentre").getAsString()
                  )
               );
            }
         }

         this.veils = List.copyOf(veilList);
         this.overlayFadeOutSeconds = root.has("overlayFadeOutSeconds") ? root.get("overlayFadeOutSeconds").getAsDouble() : -1.0;
         List<HageOverlookCutsceneData.Shot> shotList = new ArrayList<>();

         for (JsonElement el : root.getAsJsonArray("shots")) {
            JsonObject s = el.getAsJsonObject();
            JsonObject rc = s.has("returnCut") && s.get("returnCut").isJsonObject() ? s.getAsJsonObject("returnCut") : null;
            shotList.add(
               new HageOverlookCutsceneData.Shot(
                  s.get("id").getAsString(),
                  s.get("start").getAsDouble(),
                  vec3(s.getAsJsonArray("stageAnchor")),
                  s.has("cutTransition") && s.get("cutTransition").getAsBoolean(),
                  s.has("region") ? s.get("region").getAsString() : "overlook",
                  s.has("player") && s.get("player").getAsBoolean(),
                  s.has("exposure") ? s.get("exposure").getAsFloat() : 1.0F,
                  parseTrack(s.getAsJsonArray("eye")),
                  parseTrack(s.getAsJsonArray("at")),
                  parseTrack(s.getAsJsonArray("fov")),
                  rc == null ? 0.0 : rc.get("beforeEnd").getAsDouble(),
                  rc == null ? 0.0 : rc.get("fade").getAsDouble(),
                  rc == null ? 0.0 : rc.get("hold").getAsDouble()
               )
            );
         }

         this.shots = shotList.toArray(HageOverlookCutsceneData.Shot[]::new);
         if (this.glideEdge > 0.0) {
            for (int i = 0; i < this.shots.length; i++) {
               HageOverlookCutsceneData.Shot s = this.shots[i];
               if (s.eye.keys.length != 2 || s.at.keys.length != 2 || s.fov.keys.length != 2 || s.start >= this.shotEnd(i)) {
                  throw new IllegalArgumentException("A camera glide needs two endpoints and positive duration: " + s.id);
               }
            }
         }

         List<HageOverlookCutsceneData.TitleCard> titleList = new ArrayList<>();

         for (JsonElement el : root.getAsJsonArray("titles")) {
            JsonObject t = el.getAsJsonObject();
            titleList.add(
               new HageOverlookCutsceneData.TitleCard(
                  t.get("id").getAsString(),
                  t.get("start").getAsDouble(),
                  t.get("end").getAsDouble(),
                  t.get("subKey").getAsString(),
                  t.get("mainKey").getAsString()
               )
            );
         }

         this.titles = List.copyOf(titleList);
         List<HageOverlookCutsceneData.Caption> captionList = new ArrayList<>();

         for (JsonElement el : root.getAsJsonArray("captions")) {
            JsonObject c = el.getAsJsonObject();
            captionList.add(
               new HageOverlookCutsceneData.Caption(
                  c.get("id").getAsString(), c.get("start").getAsDouble(), c.get("end").getAsDouble(), c.get("key").getAsString()
               )
            );
         }

         this.captions = List.copyOf(captionList);
      } else {
         throw new IllegalArgumentException("Invalid camera glide or dissolve duration");
      }
   }

   public static HageOverlookCutsceneData get() {
      HageOverlookCutsceneData d = instance;
      if (d != null) {
         return d;
      } else {
         d = load("/assets/blockclover/cutscenes/hage_overlook.json");
         instance = d;
         return d;
      }
   }

   public static HageOverlookCutsceneData scene(String id) {
      if ("hage_overlook".equals(id)) {
         return get();
      } else if (!id.matches("[a-z0-9_]+")) {
         throw new IllegalArgumentException("Bad scene id " + id);
      } else {
         return SCENES.computeIfAbsent(id, key -> load("/assets/blockclover/cutscenes/" + key + ".json"));
      }
   }

   public static boolean exists(String id) {
      return id.matches("[a-z0-9_]+") && HageOverlookCutsceneData.class.getResource("/assets/blockclover/cutscenes/" + id + ".json") != null;
   }

   private static HageOverlookCutsceneData load(String resource) {
      try {
         HageOverlookCutsceneData var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(HageOverlookCutsceneData.class.getResourceAsStream(resource), "Missing " + resource), StandardCharsets.UTF_8
            )) {
            var2 = new HageOverlookCutsceneData(JsonParser.parseReader(reader).getAsJsonObject());
         }

         return var2;
      } catch (Exception var6) {
         throw new IllegalStateException("Failed to load cutscene " + resource, var6);
      }
   }

   public double dissolveAt(double seconds) {
      return this.dissolveAt(seconds, 0.0);
   }

   public double dissolveAt(double seconds, double readyAt) {
      HageOverlookCutsceneData.Shot shot = this.shots[this.shotIndex(seconds)];
      if (!shot.cutTransition) {
         return 0.0;
      } else {
         double progress = seconds - Math.max(shot.start, readyAt);

         for (HageOverlookCutsceneData.Veil v : this.veils) {
            if (v.at == shot.start) {
               return 1.0 - ease((progress - v.hold) / v.fade);
            }
         }

         return this.cutDissolve > 0.0 ? 1.0 - ease(progress / this.cutDissolve) : 0.0;
      }
   }

   public double playbackTime(double raw, int completedTransfers) {
      int count = Math.clamp((long)completedTransfers, 0, this.veils.size());
      double lower = count > 0 ? this.veils.get(count - 1).at() : 0.0;
      double upper = count < this.veils.size() ? Math.nextDown(this.veils.get(count).at()) : this.duration;
      return Math.clamp(raw, lower, upper);
   }

   public boolean usesGlides() {
      return this.glideEdge > 0.0;
   }

   public double glideTime(double raw, int completedTransfers, double previous, double elapsed, double lastElapsed) {
      double step = Math.clamp(elapsed, 0.0, Math.clamp(1.5 * lastElapsed, 0.1, 0.5));
      double error = raw - (previous + step);
      double correction = error < -0.05 ? Math.max(-1.0, (error + 0.05) * 4.0) : Math.clamp(error - 0.05, 0.0, 0.1);
      return this.playbackTime(previous + step * (1.0 + correction), completedTransfers);
   }

   public float exposure(String id) {
      for (HageOverlookCutsceneData.Shot shot : this.shots) {
         if (shot.id.equals(id)) {
            return shot.exposure;
         }
      }

      return 1.0F;
   }

   public boolean insidePreload(Vec3 eye) {
      if (this.viewCentre == null) {
         return false;
      } else {
         int dx = ((int)Math.floor(eye.x) >> 4) - ((int)Math.floor(this.viewCentre.x) >> 4);
         int dz = ((int)Math.floor(eye.z) >> 4) - ((int)Math.floor(this.viewCentre.z) >> 4);
         return SceneFootprint.contains(dx, dz, SceneCamera.PRELOAD_RADIUS);
      }
   }

   public Vec3 trackingCentre(double seconds, int distance) {
      if (this.viewCentre == null) {
         return null;
      } else {
         HageOverlookCutsceneData.Shot shot = this.shots[0];

         for (HageOverlookCutsceneData.Shot candidate : this.shots) {
            if (candidate.start <= seconds) {
               shot = candidate;
            }
         }

         if (distance >= 13) {
            return shot.region.equals("skull") ? shot.stageAnchor : this.viewCentre;
         } else {
            HageOverlookCutsceneData.Key[] rail = shot.eye.keys;
            Vec3 middle = vec3(rail[0].values).lerp(vec3(rail[rail.length - 1].values), 0.5);
            if (distance < 8) {
               return middle;
            } else if (shot.id.equals("rib_summit")) {
               return shot.stageAnchor;
            } else if (shot.id.equals("horn_pass")) {
               return this.viewCentre.add(64.0, 0.0, -48.0);
            } else if (middle.x > this.viewCentre.x + 64.0) {
               return this.viewCentre.add(64.0, 0.0, 16.0);
            } else {
               return middle.x < this.viewCentre.x - 48.0 ? this.viewCentre.add(-80.0, 0.0, 0.0) : this.viewCentre;
            }
         }
      }
   }

   public double maxRadiusBlocks() {
      return this.maxRadiusBlocks;
   }

   public List<HageOverlookCutsceneData.TitleCard> titles() {
      return this.titles;
   }

   public List<HageOverlookCutsceneData.Caption> captions() {
      return this.captions;
   }

   public int durationTicks() {
      return (int)Math.ceil(this.duration * 20.0);
   }

   public List<HageOverlookCutsceneData.ShotMeta> shots() {
      List<HageOverlookCutsceneData.ShotMeta> out = new ArrayList<>(this.shots.length);

      for (HageOverlookCutsceneData.Shot s : this.shots) {
         out.add(new HageOverlookCutsceneData.ShotMeta(s.id, s.start, s.stageAnchor, s.cutTransition, s.region, s.player));
      }

      return List.copyOf(out);
   }

   public HageOverlookCutsceneData.ShotMeta shotAt(double rawSeconds) {
      HageOverlookCutsceneData.Shot shot = this.shots[this.shotIndex(rawSeconds)];
      return new HageOverlookCutsceneData.ShotMeta(shot.id, shot.start, shot.stageAnchor, shot.cutTransition, shot.region, shot.player);
   }

   private int shotIndex(double seconds) {
      int i = 0;

      while (i + 1 < this.shots.length && this.shots[i + 1].start <= seconds) {
         i++;
      }

      return i;
   }

   private double shotEnd(int index) {
      return index + 1 < this.shots.length ? this.shots[index + 1].start : this.duration;
   }

   private double railProgress(double fraction) {
      double u = clamp(fraction, 0.0, 1.0);
      double t = Math.min(u, 1.0 - u);
      double q = t / this.glideEdge;
      double distance = t < this.glideEdge ? this.glideEdge * q * q * q * (1.0 - 0.5 * q) : t - 0.5 * this.glideEdge;
      double progress = distance / (1.0 - this.glideEdge);
      return u < 0.5 ? progress : 1.0 - progress;
   }

   public HageOverlookCutsceneData.CameraFrame sample(double rawSeconds, HageOverlookCutsceneData.View entryView) {
      return this.sample(rawSeconds, entryView, this.origin);
   }

   public HageOverlookCutsceneData.CameraFrame sample(double rawSeconds, HageOverlookCutsceneData.View entryView, Vec3 playerFeet) {
      double seconds = clamp(rawSeconds, 0.0, this.duration);
      int index = this.shotIndex(seconds);
      HageOverlookCutsceneData.Shot shot = this.shots[index];
      if (this.glideEdge > 0.0) {
         Vec3 offset = shot.player ? playerFeet.subtract(this.origin) : Vec3.ZERO;
         HageOverlookCutsceneData.View from = index == 0 ? entryView : shot.endpoint(0, offset, entryView.thirdPerson);
         HageOverlookCutsceneData.View to = index + 1 == this.shots.length ? entryView : shot.endpoint(1, offset, entryView.thirdPerson);
         double t = this.railProgress((seconds - shot.start) / (this.shotEnd(index) - shot.start));
         return this.frame(shot, seconds, blendView(from, to, t, true), 0.0, seconds >= this.duration);
      } else {
         double localT = seconds - shot.start;
         Vec3 shotEye = vec3(shot.eye.sample(localT));
         Vec3 shotAt = vec3(shot.at.sample(localT));
         if (shot.player) {
            Vec3 offset = playerFeet.subtract(this.origin);
            shotEye = shotEye.add(offset);
            shotAt = shotAt.add(offset);
         }

         double shotFov = shot.fov.sample(localT)[0];
         HageOverlookCutsceneData.View authored = new HageOverlookCutsceneData.View(shotEye, shotAt, shotFov, entryView.thirdPerson);
         HageOverlookCutsceneData.View finalView = authored;
         double veil = 0.0;
         boolean restored = false;
         if (seconds >= this.duration) {
            finalView = blendView(authored, entryView, 1.0);
            restored = true;
         } else if (seconds < this.entrySeconds) {
            finalView = blendView(entryView, authored, ease(seconds / this.entrySeconds));
         } else if (shot.beforeEnd > 0.0) {
            double offset = seconds - (this.duration - shot.beforeEnd);
            restored = offset >= 0.0;
            veil = 1.0 - ease(phase(Math.abs(offset), shot.hold / 2.0, shot.hold / 2.0 + shot.fade));
            if (restored) {
               finalView = blendView(authored, entryView, 1.0);
            }
         } else if (seconds >= this.duration - this.returnSeconds) {
            double w = ease((seconds - (this.duration - this.returnSeconds)) / this.returnSeconds);
            finalView = blendView(authored, entryView, w);
         }

         return this.frame(shot, seconds, finalView, veil, restored);
      }
   }

   private HageOverlookCutsceneData.CameraFrame frame(
      HageOverlookCutsceneData.Shot shot, double seconds, HageOverlookCutsceneData.View finalView, double veil, boolean restored
   ) {
      HageOverlookCutsceneData.TitleCard activeTitle = null;

      for (HageOverlookCutsceneData.TitleCard t : this.titles) {
         if (seconds >= t.start && seconds <= t.end) {
            activeTitle = t;
            break;
         }
      }

      HageOverlookCutsceneData.Caption activeCaption = null;

      for (HageOverlookCutsceneData.Caption c : this.captions) {
         if (seconds >= c.start && seconds <= c.end) {
            activeCaption = c;
            break;
         }
      }

      return new HageOverlookCutsceneData.CameraFrame(
         shot.id, shot.stageAnchor, finalView.eye, finalView.at, finalView.fov, veil, restored, activeTitle, activeCaption
      );
   }

   public static double playerOpacity(Vec3 eye, Vec3 head) {
      return Math.min(1.0, (eye.distanceTo(head) - 0.6) / 0.85);
   }

   public List<String> validateNoHyphens(Map<String, String> lang) {
      List<String> errors = new ArrayList<>();

      for (HageOverlookCutsceneData.TitleCard t : this.titles) {
         for (String key : List.of(t.subKey, t.mainKey)) {
            String text = lang.get(key);
            if (text == null || text.isBlank()) {
               errors.add("overlook title " + t.id + ": missing " + key);
            } else if (HYPHEN.matcher(text).find()) {
               errors.add("overlook title " + t.id + ": hyphen in " + key);
            }
         }
      }

      for (HageOverlookCutsceneData.Caption c : this.captions) {
         String text = lang.get(c.key);
         if (text == null || text.isBlank()) {
            errors.add("overlook caption " + c.id + ": missing " + c.key);
         } else if (HYPHEN.matcher(text).find()) {
            errors.add("overlook caption " + c.id + ": hyphen in " + c.key);
         }
      }

      return errors;
   }

   private static HageOverlookCutsceneData.View blendView(HageOverlookCutsceneData.View from, HageOverlookCutsceneData.View to, double weight) {
      return blendView(from, to, weight, false);
   }

   private static HageOverlookCutsceneData.View blendView(HageOverlookCutsceneData.View from, HageOverlookCutsceneData.View to, double weight, boolean glide) {
      if (weight <= 0.0) {
         return from;
      } else if (weight >= 1.0) {
         return to;
      } else {
         Vec3 eye = from.eye.lerp(to.eye, weight);
         Vec3 a = direction(from);
         Vec3 b = direction(to);
         double dot = clamp(a.dot(b), -1.0, 1.0);
         Vec3 dir;
         if (dot > (glide ? 0.9999999999 : 0.9999)) {
            dir = a.lerp(b, weight);
            if (glide) {
               dir = dir.normalize();
            }
         } else {
            Vec3 ortho = b.subtract(a.scale(dot));
            if (ortho.length() < 1.0E-7) {
               ortho = Math.abs(a.y) > 0.99 ? new Vec3(0.0, -a.z, a.y) : new Vec3(-a.z, 0.0, a.x);
               if (glide && Math.abs(a.y) > 0.99) {
                  ortho = ortho.scale(-1.0);
               }
            }

            ortho = glide ? ortho.scale(1.0 / ortho.length()) : ortho.normalize();
            double angle = Math.acos(dot) * weight;
            dir = a.scale(Math.cos(angle)).add(ortho.scale(Math.sin(angle)));
         }

         if (glide) {
            double range = from.eye.distanceTo(from.at) * (1.0 - weight) + to.eye.distanceTo(to.at) * weight;
            dir = dir.scale(range);
         }

         return new HageOverlookCutsceneData.View(eye, eye.add(dir), from.fov + (to.fov - from.fov) * weight, from.thirdPerson);
      }
   }

   private static Vec3 direction(HageOverlookCutsceneData.View v) {
      Vec3 d = v.at.subtract(v.eye);
      double len = d.length();
      return len > 1.0E-8 ? d.scale(1.0 / len) : new Vec3(0.0, 0.0, -1.0);
   }

   private static HageOverlookCutsceneData.Track parseTrack(JsonArray arr) {
      HageOverlookCutsceneData.Key[] keys = new HageOverlookCutsceneData.Key[arr.size()];

      for (int i = 0; i < arr.size(); i++) {
         JsonArray row = arr.get(i).getAsJsonArray();
         double time = row.get(0).getAsDouble();
         JsonArray vec = row.get(1).getAsJsonArray();
         double[] vals = new double[vec.size()];

         for (int k = 0; k < vec.size(); k++) {
            vals[k] = vec.get(k).getAsDouble();
         }

         keys[i] = new HageOverlookCutsceneData.Key(time, vals);
      }

      return new HageOverlookCutsceneData.Track(keys);
   }

   private static Vec3 vec3(JsonArray arr) {
      return new Vec3(arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble());
   }

   private static Vec3 vec3(double[] v) {
      return new Vec3(v[0], v[1], v[2]);
   }

   private static double clamp(double v, double lo, double hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   private static double ease(double v) {
      double u = clamp(v, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   private static double phase(double t, double start, double end) {
      return clamp((t - start) / (end - start), 0.0, 1.0);
   }

   public record CameraFrame(
      String shot,
      Vec3 stageAnchor,
      Vec3 eye,
      Vec3 at,
      double fov,
      double veil,
      boolean viewRestored,
      @Nullable HageOverlookCutsceneData.TitleCard title,
      @Nullable HageOverlookCutsceneData.Caption caption
   ) {
   }

   public record Caption(String id, double start, double end, String key) {
   }

   private record Key(double time, double[] values) {
   }

   private record Shot(
      String id,
      double start,
      Vec3 stageAnchor,
      boolean cutTransition,
      String region,
      boolean player,
      float exposure,
      HageOverlookCutsceneData.Track eye,
      HageOverlookCutsceneData.Track at,
      HageOverlookCutsceneData.Track fov,
      double beforeEnd,
      double fade,
      double hold
   ) {
      HageOverlookCutsceneData.View endpoint(int index, Vec3 offset, boolean thirdPerson) {
         return new HageOverlookCutsceneData.View(
            HageOverlookCutsceneData.vec3(this.eye.keys[index].values).add(offset),
            HageOverlookCutsceneData.vec3(this.at.keys[index].values).add(offset),
            this.fov.keys[index].values[0],
            thirdPerson
         );
      }
   }

   public record ShotMeta(String id, double start, Vec3 stageAnchor, boolean cutTransition, String region, boolean player) {
   }

   public record TitleCard(String id, double start, double end, String subKey, String mainKey) {
   }

   private record Track(HageOverlookCutsceneData.Key[] keys) {
      double[] sample(double time) {
         int last = this.keys.length - 1;
         if (time <= this.keys[0].time) {
            return (double[])this.keys[0].values.clone();
         } else if (time >= this.keys[last].time) {
            return (double[])this.keys[last].values.clone();
         } else {
            int next = 1;

            while (this.keys[next].time <= time) {
               next++;
            }

            int i = next - 1;
            int p = Math.max(0, i - 1);
            int n = Math.min(last, next + 1);
            double[] a = this.keys[i].values;
            double[] b = this.keys[next].values;
            double[] before = this.keys[p].values;
            double[] after = this.keys[n].values;
            double duration = this.keys[next].time - this.keys[i].time;
            double u = (time - this.keys[i].time) / duration;
            double u2 = u * u;
            double u3 = u2 * u;
            double[] out = new double[a.length];

            for (int axis = 0; axis < a.length; axis++) {
               double outgoing = (b[axis] - before[axis]) * duration / (this.keys[next].time - this.keys[p].time);
               double incoming = (after[axis] - a[axis]) * duration / (this.keys[n].time - this.keys[i].time);
               out[axis] = (2.0 * u3 - 3.0 * u2 + 1.0) * a[axis] + (u3 - 2.0 * u2 + u) * outgoing + (-2.0 * u3 + 3.0 * u2) * b[axis] + (u3 - u2) * incoming;
            }

            return out;
         }
      }
   }

   public record Veil(String id, double at, double hold, double fade, String viewCentre) {
      public boolean toScene() {
         return !"player".equals(this.viewCentre);
      }
   }

   public record View(Vec3 eye, Vec3 at, double fov, boolean thirdPerson) {
   }
}
