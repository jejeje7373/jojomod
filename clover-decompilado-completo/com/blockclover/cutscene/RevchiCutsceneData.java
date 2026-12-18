package com.blockclover.cutscene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RevchiCutsceneData {
   public static final String RESOURCE = "/assets/blockclover/cutscenes/revchi_ambush.json";
   public static final String CUTSCENE_ID = "chains_in_the_lane";
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   @Nullable
   private static volatile RevchiCutsceneData instance;
   public final double duration;
   public final double entrySeconds;
   public final double returnSeconds;
   public final Vec3 origin;
   private final RevchiCutsceneData.Shot[] shots;
   private final List<RevchiCutsceneData.ActorTrack> actors;
   private final List<RevchiCutsceneData.Caption> captions;
   private final RevchiCutsceneData.MusicCues music;

   private RevchiCutsceneData(JsonObject root) {
      this.duration = root.get("duration").getAsDouble();
      this.entrySeconds = root.get("entrySeconds").getAsDouble();
      this.returnSeconds = root.get("returnSeconds").getAsDouble();
      this.origin = vec3(root.getAsJsonArray("origin"));
      List<RevchiCutsceneData.Shot> shotList = new ArrayList<>();

      for (JsonElement el : root.getAsJsonArray("shots")) {
         JsonObject s = el.getAsJsonObject();
         JsonObject rc = s.has("returnCut") && s.get("returnCut").isJsonObject() ? s.getAsJsonObject("returnCut") : null;
         shotList.add(
            new RevchiCutsceneData.Shot(
               s.get("id").getAsString(),
               s.get("start").getAsDouble(),
               parseTrack(s.getAsJsonArray("eye")),
               parseTrack(s.getAsJsonArray("at")),
               parseTrack(s.getAsJsonArray("fov")),
               rc == null ? 0.0 : rc.get("beforeEnd").getAsDouble(),
               rc == null ? 0.0 : rc.get("fade").getAsDouble(),
               rc == null ? 0.0 : rc.get("hold").getAsDouble()
            )
         );
      }

      this.shots = shotList.toArray(RevchiCutsceneData.Shot[]::new);
      List<RevchiCutsceneData.ActorTrack> actorList = new ArrayList<>();

      for (Entry<String, JsonElement> entry : root.getAsJsonObject("actors").entrySet()) {
         JsonObject a = entry.getValue().getAsJsonObject();
         double start = a.has("start") ? a.get("start").getAsDouble() : 0.0;
         actorList.add(new RevchiCutsceneData.ActorTrack(entry.getKey(), a.get("look").getAsString(), start, parseTrack(a.getAsJsonArray("keys"))));
      }

      this.actors = List.copyOf(actorList);
      List<RevchiCutsceneData.Caption> captionList = new ArrayList<>();

      for (JsonElement el : root.getAsJsonArray("captions")) {
         JsonObject c = el.getAsJsonObject();
         captionList.add(
            new RevchiCutsceneData.Caption(
               c.get("id").getAsString(),
               c.get("start").getAsDouble(),
               c.get("end").getAsDouble(),
               c.get("speaker").getAsString(),
               c.get("speakerKey").getAsString(),
               c.get("key").getAsString()
            )
         );
      }

      this.captions = List.copyOf(captionList);
      if (root.has("music") && root.get("music").isJsonObject()) {
         JsonObject m = root.getAsJsonObject("music");
         this.music = new RevchiCutsceneData.MusicCues(
            m.has("set") ? m.get("set").getAsString() : "revchi",
            m.has("bedAt") ? m.get("bedAt").getAsDouble() : 0.0,
            m.has("fightAt") ? m.get("fightAt").getAsDouble() : 4.2,
            !m.has("carryIntoLiveFight") || m.get("carryIntoLiveFight").getAsBoolean()
         );
      } else {
         this.music = new RevchiCutsceneData.MusicCues("revchi", 0.0, 4.2, true);
      }
   }

   public static RevchiCutsceneData get() {
      RevchiCutsceneData d = instance;
      if (d != null) {
         return d;
      } else {
         try {
            RevchiCutsceneData var2;
            try (InputStreamReader reader = new InputStreamReader(
                  Objects.requireNonNull(
                     RevchiCutsceneData.class.getResourceAsStream("/assets/blockclover/cutscenes/revchi_ambush.json"),
                     "Missing /assets/blockclover/cutscenes/revchi_ambush.json"
                  ),
                  StandardCharsets.UTF_8
               )) {
               d = new RevchiCutsceneData(JsonParser.parseReader(reader).getAsJsonObject());
               instance = d;
               var2 = d;
            }

            return var2;
         } catch (Exception var6) {
            throw new IllegalStateException("Failed to load Revchi ambush cutscene", var6);
         }
      }
   }

   public List<RevchiCutsceneData.Caption> captions() {
      return this.captions;
   }

   public RevchiCutsceneData.MusicCues music() {
      return this.music;
   }

   public int durationTicks() {
      return (int)Math.ceil(this.duration * 20.0);
   }

   public double handoffSeconds() {
      RevchiCutsceneData.Shot last = this.shots[this.shots.length - 1];
      return last.beforeEnd > 0.0 ? this.duration - last.beforeEnd : this.duration;
   }

   public Map<String, RevchiCutsceneData.ActorPose> sampleActors(double rawSeconds, Vec3 anchorOrigin) {
      double seconds = clamp(rawSeconds, 0.0, this.duration);
      Map<String, RevchiCutsceneData.ActorPose> out = new LinkedHashMap<>();

      for (RevchiCutsceneData.ActorTrack a : this.actors) {
         double[] v = a.track.sample(seconds);
         Vec3 local = new Vec3(v[0], v[1], v[2]);
         boolean visible = seconds >= a.start;
         out.put(a.id, new RevchiCutsceneData.ActorPose(anchorOrigin.add(local), local, (float)v[3], actorPose(a.id, seconds), a.look, visible));
      }

      return out;
   }

   public RevchiCutsceneData.CameraFrame sample(double rawSeconds, Vec3 anchorOrigin, RevchiCutsceneData.View entryView) {
      double seconds = clamp(rawSeconds, 0.0, this.duration);
      Map<String, RevchiCutsceneData.ActorPose> sampledActors = this.sampleActors(seconds, anchorOrigin);
      RevchiCutsceneData.Shot shot = this.shots[0];

      for (RevchiCutsceneData.Shot candidate : this.shots) {
         if (candidate.start <= seconds) {
            shot = candidate;
         }
      }

      double localT = seconds - shot.start;
      Vec3 shotEye = anchorOrigin.add(vec3(shot.eye.sample(localT)));
      Vec3 shotAt = anchorOrigin.add(vec3(shot.at.sample(localT)));
      double shotFov = shot.fov.sample(localT)[0];
      RevchiCutsceneData.View authored = new RevchiCutsceneData.View(shotEye, shotAt, shotFov, entryView.thirdPerson);
      RevchiCutsceneData.View finalView = authored;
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

      double chainBind = seconds < 19.7 ? ease(phase(seconds, 4.9, 5.65)) : 0.0;
      double chainShatter = seconds >= 19.6 ? ease(phase(seconds, 19.6, 20.6)) : 0.0;
      double viperLash = seconds >= 10.0 && seconds <= 11.8 ? Math.sin(phase(seconds, 10.0, 11.8) * Math.PI) : 0.0;
      double yunoBookPull = seconds < 19.7 ? ease(phase(seconds, 5.6, 8.0)) : 1.0 - ease(phase(seconds, 19.7, 20.9));
      double fiveLeafOpen = ease(phase(seconds, 15.4, 17.0));
      double swordRise = ease(phase(seconds, 16.6, 18.2));
      boolean swordInHand = seconds >= 18.0;
      RevchiCutsceneData.Caption activeCaption = null;

      for (RevchiCutsceneData.Caption c : this.captions) {
         if (seconds >= c.start && seconds <= c.end) {
            activeCaption = c;
            break;
         }
      }

      return new RevchiCutsceneData.CameraFrame(
         shot.id,
         finalView.eye,
         finalView.at,
         finalView.fov,
         veil,
         restored,
         activeCaption,
         sampledActors,
         new RevchiCutsceneData.Effects(chainBind, chainShatter, viperLash, yunoBookPull, fiveLeafOpen, swordRise, swordInHand)
      );
   }

   public List<String> validateNoHyphens(Map<String, String> lang) {
      List<String> errors = new ArrayList<>();

      for (RevchiCutsceneData.Caption c : this.captions) {
         String text = lang.get(c.key);
         if (text == null || text.isBlank()) {
            errors.add("cutscene " + c.id + ": missing lang key " + c.key);
         } else if (HYPHEN.matcher(text).find()) {
            errors.add("cutscene " + c.id + ": hyphen in " + c.key);
         }
      }

      return errors;
   }

   private static RevchiCutsceneData.View blendView(RevchiCutsceneData.View from, RevchiCutsceneData.View to, double weight) {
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
         if (dot > 0.9999) {
            dir = a.lerp(b, weight);
         } else {
            Vec3 ortho = b.subtract(a.scale(dot));
            if (ortho.length() < 1.0E-7) {
               ortho = Math.abs(a.y) > 0.99 ? new Vec3(0.0, -a.z, a.y) : new Vec3(-a.z, 0.0, a.x);
            }

            ortho = ortho.normalize();
            double angle = Math.acos(dot) * weight;
            dir = a.scale(Math.cos(angle)).add(ortho.scale(Math.sin(angle)));
         }

         return new RevchiCutsceneData.View(eye, eye.add(dir), from.fov + (to.fov - from.fov) * weight, from.thirdPerson);
      }
   }

   private static Vec3 direction(RevchiCutsceneData.View v) {
      Vec3 d = v.at.subtract(v.eye);
      double len = d.length();
      return len > 1.0E-8 ? d.scale(1.0 / len) : new Vec3(0.0, 0.0, -1.0);
   }

   private static String actorPose(String role, double t) {
      if ("revchi".equals(role)) {
         if (t < 2.8) {
            return "walk";
         } else if (t >= 4.2 && t < 6.4) {
            return "cast_bind";
         } else if (t >= 10.0 && t < 11.8) {
            return "cast_viper";
         } else {
            return t >= 19.7 && t < 20.9 ? "recoil" : "combat_idle";
         }
      } else if ("yuno".equals(role)) {
         if (t >= 5.5 && t < 19.7) {
            return "bound";
         } else {
            return t >= 19.7 && t < 20.8 ? "recover" : "combat_idle";
         }
      } else if (t < 8.3) {
         return "absent";
      } else if (t < 10.1) {
         return "charge";
      } else if (t < 11.3) {
         return "knockback";
      } else if (t < 16.0) {
         return "kneel";
      } else if (t < 18.8) {
         return "draw_sword";
      } else {
         return t < 20.2 ? "cleave" : "combat_idle";
      }
   }

   private static RevchiCutsceneData.Track parseTrack(JsonArray arr) {
      RevchiCutsceneData.Key[] keys = new RevchiCutsceneData.Key[arr.size()];

      for (int i = 0; i < arr.size(); i++) {
         JsonArray row = arr.get(i).getAsJsonArray();
         double time = row.get(0).getAsDouble();
         JsonArray vec = row.get(1).getAsJsonArray();
         double[] vals = new double[vec.size()];

         for (int k = 0; k < vec.size(); k++) {
            vals[k] = vec.get(k).getAsDouble();
         }

         keys[i] = new RevchiCutsceneData.Key(time, vals);
      }

      return new RevchiCutsceneData.Track(keys);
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

   public record ActorPose(Vec3 worldFeet, Vec3 localFeet, float yaw, String pose, String look, boolean visible) {
   }

   private record ActorTrack(String id, String look, double start, RevchiCutsceneData.Track track) {
   }

   public record CameraFrame(
      String shot,
      Vec3 eye,
      Vec3 at,
      double fov,
      double veil,
      boolean viewRestored,
      @Nullable RevchiCutsceneData.Caption caption,
      Map<String, RevchiCutsceneData.ActorPose> actors,
      RevchiCutsceneData.Effects effects
   ) {
   }

   public record Caption(String id, double start, double end, String speaker, String speakerKey, String key) {
   }

   public record Effects(
      double chainBind, double chainShatter, double viperLash, double yunoBookPull, double fiveLeafOpen, double swordRise, boolean swordInHand
   ) {
   }

   private record Key(double time, double[] values) {
   }

   public record MusicCues(String set, double bedAt, double fightAt, boolean carryIntoLiveFight) {
   }

   private record Shot(
      String id,
      double start,
      RevchiCutsceneData.Track eye,
      RevchiCutsceneData.Track at,
      RevchiCutsceneData.Track fov,
      double beforeEnd,
      double fade,
      double hold
   ) {
   }

   private record Track(RevchiCutsceneData.Key[] keys) {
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

   public record View(Vec3 eye, Vec3 at, double fov, boolean thirdPerson) {
   }
}
