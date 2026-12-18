package com.blockclover.client.ceremony;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;

public final class CeremonyDirector {
   private static final JsonObject DATA;
   private static final JsonObject BEATS;
   private static final Vec3 MASTER_START;
   private static final Vec3 MASTER_END;
   private static final Vec3 SKYLIGHT;
   private static final double FLOOR;
   private static final double CROWD_TOP = 3.1;
   private static final double LENS_ROOM = 1.5;
   private static final List<Vec3> CROWD = new ArrayList<>();
   private static final CeremonyDirector.Take[] TAKES = new CeremonyDirector.Take[6];
   static final double MUSIC_GAIN;
   static final double MUSIC_FADE;
   static final double ROOM_WALK;
   static final double ROOM_SCENE;
   static final double ROOM_HUSH;
   static final double ROOM_FADE_AT;
   static final double ROOM_FADE;
   private final Vec3 feet;
   private final double yaw;
   private final CeremonyDirector.View entry;
   private final CeremonyDirector.Take take;
   private final CeremonyDirector.Route[] routes;
   private final CeremonyDirector.Pan[] pans;

   private static double value(JsonObject o, String key) {
      return o.get(key).getAsDouble();
   }

   private static StoryCameraTrack keys(JsonObject o, String track) {
      return o.has(track) ? new StoryCameraTrack(o.getAsJsonArray(track)) : null;
   }

   public static double duration(int leaf) {
      return TAKES[leaf].duration;
   }

   static List<CeremonyDirector.Cue> cues(int leaf) {
      return TAKES[leaf].cues;
   }

   static double beat(String name) {
      return value(BEATS, name);
   }

   static double phase(double x, double a, double b) {
      return Math.clamp((x - a) / (b - a), 0.0, 1.0);
   }

   private static double ease(double t) {
      return t * t * (3.0 - 2.0 * t);
   }

   public CeremonyDirector(Vec3 feet, double yaw, CeremonyDirector.View entry, int leaf) {
      this.feet = feet;
      this.yaw = yaw;
      this.entry = entry;
      this.take = TAKES[leaf];
      this.routes = new CeremonyDirector.Route[this.take.shots.length];
      this.pans = new CeremonyDirector.Pan[this.routes.length];

      for (int i = 0; i < this.routes.length; i++) {
         CeremonyDirector.Shot shot = this.take.shots[i];
         if (shot.portrait != null) {
            CeremonyDirector.Portrait p = shot.portrait;
            this.routes[i] = this.chooseRoute(p, shot.id.equals("your-grimoire") ? 31.0 : -81.0);
            if (shot.at.first().fixed()) {
               Vec3 eye = this.portraitEye(p.from, this.routes[i]);
               Vec3 hand = this.local(p.lookTo);
               CeremonyDirector.Pan target = direction(eye, hand);
               CeremonyDirector.Pan pickup = direction(eye, shot.at.first().offset());
               CeremonyDirector.Pan offset = difference(pickup, target);
               double distance = Math.hypot(offset.yaw, offset.pitch);
               if (!(distance > Math.toRadians(63.5)) && !(offset.pitch > Math.toRadians(55.0))) {
                  double scale = Math.min(1.0, Math.toRadians(46.0) / distance);
                  this.pans[i] = new CeremonyDirector.Pan(offset.yaw * scale, offset.pitch * scale);
               } else {
                  this.pans[i] = difference(direction(eye, this.local(new Vec3(-0.38, 2.19, -0.16))), target);
               }
            }
         }
      }
   }

   private Vec3 local(Vec3 d) {
      double c = Math.cos(this.yaw);
      double s = Math.sin(this.yaw);
      return this.feet.add(d.x * c + d.z * s, d.y, -d.x * s + d.z * c);
   }

   private static CeremonyDirector.Pan direction(Vec3 eye, Vec3 at) {
      Vec3 d = at.subtract(eye);
      return new CeremonyDirector.Pan(Math.atan2(d.x, -d.z), Math.atan2(d.y, Math.hypot(d.x, d.z)));
   }

   private static CeremonyDirector.Pan difference(CeremonyDirector.Pan to, CeremonyDirector.Pan from) {
      double turn = to.yaw - from.yaw;
      return new CeremonyDirector.Pan(Math.atan2(Math.sin(turn), Math.cos(turn)), to.pitch - from.pitch);
   }

   private static Vec3 look(double heading, double elevation) {
      return new Vec3(Math.sin(heading) * Math.cos(elevation), Math.sin(elevation), -Math.cos(heading) * Math.cos(elevation));
   }

   private Vec3 portraitEye(Vec3 mark, CeremonyDirector.Route route) {
      double a = Math.toRadians(mark.x + route.turn) - this.yaw;
      return this.feet.add(mark.y * route.scale * Math.sin(a), mark.z + route.lift, -mark.y * route.scale * Math.cos(a));
   }

   private CeremonyDirector.Route chooseRoute(CeremonyDirector.Portrait portrait, double min) {
      Vec3 face = this.feet.add(0.0, 1.56, 0.0);
      Vec3 hand = this.local(new Vec3(0.15, 1.2, -0.58));

      for (double lift : new double[]{0.0, 0.48, 0.96, 1.48, 2.05, 2.7}) {
         for (double scale : new double[]{1.0, 0.88, 0.76, 0.7}) {
            for (double turn : new double[]{0.0, 10.0, -10.0, 21.0, -21.0, 33.0, -33.0, 46.0, -46.0, 60.0, -60.0}) {
               if (!(Math.min(portrait.from.x, portrait.to.x) + turn < min) && !(Math.max(portrait.from.x, portrait.to.x) + turn > 81.0)) {
                  CeremonyDirector.Route route = new CeremonyDirector.Route(turn, scale, lift);
                  boolean clear = true;

                  for (int i = 0; i <= 16 && clear; i++) {
                     Vec3 eye = this.portraitEye(portrait.from.lerp(portrait.to, i / 16.0), route);
                     clear = visible(eye, face) && visible(eye, hand);
                  }

                  if (clear) {
                     return route;
                  }
               }
            }
         }
      }

      return new CeremonyDirector.Route(0.0, 0.7, 2.7);
   }

   private static boolean visible(Vec3 eye, Vec3 subject) {
      Vec3 d = eye.subtract(subject);
      double horizontal = d.horizontalDistanceSqr();

      for (Vec3 candidate : CROWD) {
         double projected = (candidate.x - subject.x) * d.x + (candidate.z - subject.z) * d.z;
         double t = Math.clamp(projected / horizontal, 0.0, 1.0);
         double x = subject.x + t * d.x - candidate.x;
         double z = subject.z + t * d.z - candidate.z;
         if (!(x * x + z * z >= 0.4760999999999999)) {
            double head = candidate.y + 1.6;
            if (subject.y + t * d.y <= head) {
               return false;
            }

            double u = Math.clamp((projected + (head - subject.y) * d.y) / d.lengthSqr(), 0.0, 1.0);
            if (subject.add(d.scale(u)).distanceToSqr(candidate.add(0.0, 1.6, 0.0)) < 0.4760999999999999) {
               return false;
            }
         }
      }

      return true;
   }

   private Vec3 resolve(StoryCameraTrack.Point key, Vec3 master) {
      String var3 = key.role();

      return switch (var3) {
         case "master" -> master.add(key.offset());
         case "player" -> key.local() ? this.local(key.offset()) : this.feet.add(key.offset());
         default -> throw new IllegalArgumentException("Unknown tower role " + key.role());
      };
   }

   private double climb() {
      return this.entry.thirdPerson ? Math.max(0.0, FLOOR + 3.1 - this.entry.eye.y) : 0.0;
   }

   static boolean crowdsLens(CeremonyDirector.Frame frame, Vec3 foot) {
      return frame != null && frame.shot.equals(TAKES[3].shots[0].id) && Math.hypot(foot.x - frame.eye.x, foot.z - frame.eye.z) < 1.5;
   }

   private Vec3 openingEye(double t) {
      return t == 0.0 ? this.entry.eye : this.entry.eye.add(0.0, this.climb() * ease(phase(t, 0.0, 0.44)), 0.0);
   }

   private Vec3 openingLook(double t, Vec3 eye) {
      if (t == 0.0) {
         return this.entry.at;
      } else {
         Vec3 top = this.entry.eye.add(0.0, this.climb(), 0.0);
         CeremonyDirector.Pan start = direction(this.entry.eye, this.entry.at);
         CeremonyDirector.Pan end = direction(top, SKYLIGHT);
         double offset = Math.clamp(difference(end, start).yaw, -0.32, 0.32);
         double endYaw = start.yaw + offset;
         Vec3 delta = SKYLIGHT.subtract(top);
         double forward = delta.x * Math.sin(endYaw) - delta.z * Math.cos(endYaw);
         double endPitch = Math.min(Math.atan2(delta.y, forward) - 0.018, 1.5457963267948966);
         t += 0.2 * t * (1.0 - t);
         double u = t * t * t * (10.0 + t * (6.0 * t - 15.0)) + 0.18 * t * t * t * (t - 1.0) * (4.0 - 3.0 * t);
         return eye.add(look(start.yaw + offset * u, start.pitch + (endPitch - start.pitch) * u));
      }
   }

   public CeremonyDirector.Frame sample(double time) {
      int i = this.take.shots.length - 1;

      while (i > 0 && time < this.take.shots[i].start) {
         i--;
      }

      CeremonyDirector.Shot shot = this.take.shots[i];
      double t = Math.clamp(time, 0.0, this.take.duration) - shot.start;
      double veil = 0.0;
      if (shot.beforeEnd > 0.0) {
         double offset = time - (this.take.duration - shot.beforeEnd);
         veil = 1.0 - ease(phase(Math.abs(offset), shot.hold / 2.0, shot.hold / 2.0 + shot.fade));
         if (offset >= 0.0) {
            return new CeremonyDirector.Frame(shot.id, this.entry.eye, this.entry.at, this.entry.fov, veil, this.entry.thirdPerson);
         }
      }

      Vec3 at;
      double fov;
      Vec3 eye;
      if (i == 0) {
         eye = this.openingEye(t / beat("gallery"));
         at = this.openingLook(t / beat("gallery"), eye);
         fov = this.entry.fov;
      } else {
         Vec3 master = MASTER_START.lerp(MASTER_END, ease(phase(time, beat("descentStart"), beat("descentEnd"))));
         StoryCameraTrack.Bindings actors = point -> this.resolve(point, master);
         fov = shot.fov.sample(t, actors).x;
         if (shot.portrait == null) {
            eye = shot.eye.sample(t, actors);
            at = shot.at.sample(t, actors);
         } else {
            CeremonyDirector.Portrait p = shot.portrait;
            double u = phase(t, 0.0, p.travel);
            double pan = phase(t, 0.0, p.pan);
            if (shot.id.equals("your-grimoire")) {
               double faster = u < 0.3 ? u : (u < 0.68 ? u - (u - 0.3) * (u - 0.3) / 0.76 : 0.49);
               u = (0.52 * u + 0.84 * faster) / 0.9316;
            }

            eye = this.portraitEye(p.from.lerp(p.to, u), this.routes[i]);
            Vec3 hand = this.local(p.lookTo);
            if (this.pans[i] == null) {
               at = this.local(shot.at.first().offset()).lerp(hand, shot.id.equals("still-one-to-choose") ? pan * pan * pan : u);
            } else {
               double rest = 1.0 - ease(pan) - 0.24 * pan * (1.0 - pan) * (1.0 - pan);
               CeremonyDirector.Pan base = direction(eye, hand);
               at = eye.add(look(base.yaw + this.pans[i].yaw * rest, base.pitch + this.pans[i].pitch * rest).scale(eye.distanceTo(hand)));
            }
         }
      }

      return new CeremonyDirector.Frame(shot.id, eye, at, fov, veil, eye.distanceToSqr(this.feet.add(0.0, 1.62, 0.0)) > 0.24009999999999998);
   }

   static {
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(CeremonyDirector.class.getResourceAsStream("/assets/blockclover/ceremony/director.json")), StandardCharsets.UTF_8
         )) {
         DATA = JsonParser.parseReader(reader).getAsJsonObject();
      } catch (Exception var16) {
         throw new IllegalStateException("Missing ceremony director", var16);
      }

      BEATS = DATA.getAsJsonObject("beats");
      JsonObject marks = DATA.getAsJsonObject("marks");
      MASTER_START = StoryCameraTrack.vector(marks.get("masterStart"));
      MASTER_END = StoryCameraTrack.vector(marks.get("master"));
      SKYLIGHT = StoryCameraTrack.vector(marks.get("skylight"));
      FLOOR = StoryCameraTrack.vector(marks.get("player")).y;
      CROWD.add(StoryCameraTrack.vector(marks.get("talker")));
      marks.getAsJsonArray("crowd").forEach(px -> CROWD.add(StoryCameraTrack.vector(px)));
      JsonObject music = DATA.getAsJsonObject("towerMusic");
      MUSIC_GAIN = value(music, "gain");
      MUSIC_FADE = value(music, "fadeSeconds");
      JsonObject room = DATA.getAsJsonObject("hallMix");
      ROOM_WALK = value(room, "walk");
      ROOM_SCENE = value(room, "ceremony");
      ROOM_HUSH = value(room, "hush");
      ROOM_FADE_AT = value(room, "fadeAt");
      ROOM_FADE = value(room, "fadeSeconds");

      for (Entry<String, JsonElement> entry : DATA.getAsJsonObject("takes").entrySet()) {
         JsonObject data = entry.getValue().getAsJsonObject();
         List<CeremonyDirector.Cue> cues = new ArrayList<>();

         for (JsonElement row : data.getAsJsonArray("cues")) {
            JsonArray a = row.getAsJsonArray();
            cues.add(new CeremonyDirector.Cue(a.get(0).getAsDouble(), a.get(1).getAsString(), a.get(2).getAsFloat()));
         }

         List<CeremonyDirector.Shot> shots = new ArrayList<>();

         for (JsonElement element : data.getAsJsonArray("shots")) {
            JsonObject s = element.getAsJsonObject();
            JsonObject p = s.getAsJsonObject("portrait");
            JsonObject end = s.getAsJsonObject("returnCut");
            CeremonyDirector.Portrait rail = p == null
               ? null
               : new CeremonyDirector.Portrait(
                  StoryCameraTrack.vector(p.get("from")),
                  StoryCameraTrack.vector(p.get("to")),
                  StoryCameraTrack.vector(p.get("lookTo")),
                  value(p, "travel"),
                  value(p, "pan")
               );
            shots.add(
               new CeremonyDirector.Shot(
                  s.get("id").getAsString(),
                  value(s, "start"),
                  keys(s, "eye"),
                  keys(s, "at"),
                  keys(s, "fov"),
                  rail,
                  end == null ? 0.0 : value(end, "beforeEnd"),
                  end == null ? 0.0 : value(end, "fade"),
                  end == null ? 0.0 : value(end, "hold")
               )
            );
         }

         TAKES[Integer.parseInt(entry.getKey())] = new CeremonyDirector.Take(
            value(data, "duration"), shots.toArray(CeremonyDirector.Shot[]::new), List.copyOf(cues)
         );
      }
   }

   record Cue(double at, String sound, float gain) {
   }

   public record Frame(String shot, Vec3 eye, Vec3 at, double fov, double veil, boolean showPlayer) {
   }

   private record Pan(double yaw, double pitch) {
   }

   private record Portrait(Vec3 from, Vec3 to, Vec3 lookTo, double travel, double pan) {
   }

   private record Route(double turn, double scale, double lift) {
   }

   private record Shot(
      String id,
      double start,
      StoryCameraTrack eye,
      StoryCameraTrack at,
      StoryCameraTrack fov,
      CeremonyDirector.Portrait portrait,
      double beforeEnd,
      double fade,
      double hold
   ) {
   }

   private record Take(double duration, CeremonyDirector.Shot[] shots, List<CeremonyDirector.Cue> cues) {
   }

   public record View(Vec3 eye, Vec3 at, double fov, boolean thirdPerson) {
   }
}
