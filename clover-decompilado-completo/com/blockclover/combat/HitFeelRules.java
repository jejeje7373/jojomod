package com.blockclover.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class HitFeelRules {
   public static final String PATH = "/assets/blockclover/combat/hit_feel.json";
   public static final List<String> TIERS = List.of("light", "heavy", "finisher", "kill");
   public static final int AREA = 1;
   public static final int BOSS = 2;
   public static final int MULTI = 4;
   public static final int GUARDED = 8;
   public static final double TEXEL = 0.0625;
   static final double TAU = Math.PI * 2;
   static final double GOLDEN = 2.399963229728653;
   public static final String ELEMENTS_PATH = "/assets/blockclover/combat/hit_feel_elements.json";
   @Nullable
   private static HitFeelRules.Data data;
   @Nullable
   private static Map<String, String> moveElements;

   private HitFeelRules() {
   }

   public static synchronized HitFeelRules.Data data() {
      if (data == null) {
         data = load(HitFeelRules.class.getResourceAsStream("/assets/blockclover/combat/hit_feel.json"));
      }

      return data;
   }

   public static synchronized Map<String, String> moveElements() {
      if (moveElements == null) {
         InputStream in = HitFeelRules.class.getResourceAsStream("/assets/blockclover/combat/hit_feel_elements.json");
         if (in == null) {
            throw new IllegalStateException("missing /assets/blockclover/combat/hit_feel_elements.json");
         }

         try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            Map<String, String> out = new HashMap<>();

            for (Entry<String, JsonElement> e : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("moves").entrySet()) {
               out.put(e.getKey(), e.getValue().getAsString());
            }

            moveElements = Map.copyOf(out);
         } catch (IOException var7) {
            throw new UncheckedIOException(var7);
         }
      }

      return moveElements;
   }

   @Nullable
   public static String elementOf(Map<String, String> catalog, String move, @Nullable String grimoire) {
      String e = catalog.get(move);
      return e != null ? e : grimoire;
   }

   private static double clamp01(double v) {
      return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
   }

   public static double hash01(int a, int b) {
      int h = (a ^ -1640531527) * -2048144789 ^ (b + 2135587861) * -1028477387;
      h ^= h >>> 15;
      h *= 739982445;
      h ^= h >>> 12;
      return (h & 4294967295L) / 4.2949673E9F;
   }

   private static int round(double v) {
      return (int)Math.floor(v + 0.5);
   }

   public static String resolveTier(HitFeelRules.Data d, @Nullable HitFeelRules.Row row, int contact, boolean last, int flags, boolean killed, boolean hand) {
      if (killed) {
         return "kill";
      } else {
         Map<String, String> c = row == null ? null : row.contacts();
         if (c != null && last && c.get("last") != null) {
            return c.get("last");
         } else if (c != null && c.get(String.valueOf(contact)) != null) {
            return c.get(String.valueOf(contact));
         } else if ((flags & 4) != 0) {
            return d.defaults().multiTick();
         } else if (row != null && row.tier() != null) {
            return row.tier();
         } else {
            return hand ? (last ? d.defaults().handLast() : d.defaults().hand()) : d.defaults().move();
         }
      }
   }

   public static HitFeelRules.Look lookOf(HitFeelRules.Data d, @Nullable HitFeelRules.Row row, @Nullable String element) {
      String name = row != null && row.element() != null ? row.element() : element;
      String family = name == null ? "none" : d.families().getOrDefault(name, "none");
      HitFeelRules.Element base = d.elements().get(family);
      HitFeelRules.Look own = row != null && row.look() != null ? row.look() : HitFeelRules.Look.EMPTY;
      return new HitFeelRules.Look(
         family,
         or(own.core(), base.core()),
         or(own.rim(), base.rim()),
         or(own.shade(), base.shade()),
         or(own.shape(), base.shape()),
         or(own.tail(), base.tail())
      );
   }

   private static String or(@Nullable String a, String b) {
      return a != null && !a.isEmpty() ? a : b;
   }

   public static HitFeelRules.Role roleOf(HitFeelRules.Data d, String role) {
      return d.roles().get(role);
   }

   public static String pairKey(Object attacker, Object victim) {
      return attacker + ">" + victim;
   }

   public static HitFeelRules.Viewer newViewer() {
      return new HitFeelRules.Viewer();
   }

   public static double traumaAt(HitFeelRules.Data d, HitFeelRules.Viewer viewer, double tMs) {
      return Math.max(0.0, viewer.trauma - d.camera().decayPerSec() * (tMs - viewer.ms) / 1000.0);
   }

   public static double distanceGain(HitFeelRules.Data d, double dist) {
      HitFeelRules.Limits l = d.limits();
      double u = clamp01((l.farBlocks() - dist) / (l.farBlocks() - l.nearBlocks()));
      return u * u;
   }

   @Nullable
   public static HitFeelRules.Plan planHit(
      HitFeelRules.Data d,
      HitFeelRules.Viewer viewer,
      double tMs,
      Object attacker,
      Object victim,
      String move,
      int contact,
      String tier,
      int flags,
      String role,
      double dist
   ) {
      HitFeelRules.Repeat r = d.repeat();
      HitFeelRules.Limits lim = d.limits();
      HitFeelRules.Tier row = d.tiers().get(tier);
      HitFeelRules.Role scales = roleOf(d, role);
      String key = pairKey(attacker, victim);
      HitFeelRules.Pair pair = viewer.pairs.computeIfAbsent(key, k -> new HitFeelRules.Pair());
      int rank = TIERS.indexOf(tier);
      double since = tMs - pair.lastMs;
      boolean chained = since < r.windowMs();
      boolean higher = !chained || rank > pair.lastRank;
      if (since < r.perTargetMinMs() && !higher) {
         return null;
      } else {
         String cast = attacker + "|" + move + "|" + contact;
         viewer.casts = new ArrayList<>(viewer.casts.stream().filter(c -> tMs - c.ms() < lim.castMs()).toList());
         boolean extra = !role.equals("target") && !tier.equals("kill") && viewer.casts.stream().anyMatch(c -> c.key().equals(cast));
         if (!extra) {
            viewer.casts.add(new HitFeelRules.Seen(cast, tMs));
         }

         boolean again = chained && !higher && move.equals(pair.lastMove) && ((flags & 4) != 0 || contact == pair.lastContact);
         boolean tick = extra || again;
         double scale = (extra ? lim.extraVictim() : (again ? r.after() : 1.0)) * ((flags & 8) != 0 ? r.guarded() : 1.0);
         pair.step = since < r.pitchWindowMs() ? Math.min(pair.step + 1, r.pitchSteps()) : 0;
         pair.lastRank = chained ? Math.max(rank, pair.lastRank) : rank;
         pair.lastMs = tMs;
         pair.lastMove = move;
         pair.lastContact = contact;
         double was = traumaAt(d, viewer, tMs);
         viewer.trauma = Math.max(was, Math.min(row.traumaMax(), was + row.trauma() * scale * scales.camera()));
         viewer.ms = tMs;
         boolean impact = !tick
            && scales.camera() > 0.0
            && !row.impact().isEmpty()
            && (tier.equals("kill") ? tMs - viewer.killImpactMs >= lim.killImpactMs() : tMs - viewer.impactMs >= lim.impactMs());
         if (impact) {
            viewer.impactMs = tMs;
            if (tier.equals("kill")) {
               viewer.killImpactMs = tMs;
            }
         }

         HitFeelRules.Sound s = d.sound();
         List<String> layers = new ArrayList<>();
         double heard = scales.sound() * (role.equals("bystander") ? distanceGain(d, dist) : 1.0);
         double vol = s.master() * heard * Math.sqrt(scale);
         double own = 0.0;
         double active = 0.0;

         for (String layer : tick ? List.of("tick") : row.sound()) {
            if (!role.equals("bystander") || !lim.bystanderDrop().contains(layer)) {
               if (layer.equals("sting")) {
                  if (tMs - viewer.stingMs < lim.stingMs()) {
                     continue;
                  }

                  viewer.stingMs = tMs;
               } else {
                  own += s.gain().get(layer) * vol;
               }

               layers.add(layer);
            }
         }

         viewer.voices = new ArrayList<>(viewer.voices.stream().filter(vx -> tMs - vx.ms() < lim.voiceMs()).toList());

         for (HitFeelRules.Voice v : viewer.voices) {
            active += v.gain() * (1.0 - (tMs - v.ms()) / lim.voiceMs());
         }

         double room = lim.voiceGain() * heard - active;
         double duck = own <= 0.0 ? 0.0 : (own <= room + 1.0E-9 ? 1.0 : Math.max(0.0, room) / own);
         if (duck < lim.voiceFloor()) {
            duck = 0.0;
         } else {
            viewer.voices.add(new HitFeelRules.Voice(tMs, own * duck));
         }

         return new HitFeelRules.Plan(tier, scale, pair.step, 1.0 + pair.step * r.pitchStep(), tick, impact, List.copyOf(layers), vol, duck);
      }
   }

   public static double[] shakeAt(HitFeelRules.Data d, double trauma, double tMs, double slider) {
      double a = trauma * trauma * d.camera().maxShake() * slider;
      double s = tMs / 1000.0;
      return new double[]{
         a * (0.6 * Math.sin(106.81415022205297 * s + 1.3) + 0.4 * Math.sin(182.212373908208 * s + 4.1)),
         a * (0.6 * Math.sin(119.38052083641213 * s + 2.9) + 0.4 * Math.sin(194.77874452256717 * s + 0.7))
      };
   }

   public static double kickAt(HitFeelRules.Data d, double kick, double ageMs) {
      if (!(ageMs < 0.0) && !(ageMs >= d.camera().kickMs())) {
         double u = 1.0 - ageMs / d.camera().kickMs();
         return kick * u * u * u;
      } else {
         return 0.0;
      }
   }

   public static double fovAt(HitFeelRules.Data d, double fov, double fovMs, double ageMs) {
      double rise = d.camera().fovInMs();
      if (ageMs < 0.0 || ageMs >= rise + fovMs || fovMs <= 0.0) {
         return 0.0;
      } else if (ageMs < rise) {
         double u = ageMs / rise;
         return fov * u * (2.0 - u);
      } else {
         double u = 1.0 - (ageMs - rise) / fovMs;
         return fov * u * u;
      }
   }

   public static HitFeelRules.Cam cameraAt(
      HitFeelRules.Data d, List<HitFeelRules.CamHit> hits, double trauma, @Nullable Double releaseMs, double[] back, double tMs, String role, double slider
   ) {
      double cam = roleOf(d, role).camera() * slider;
      double[] push = new double[3];
      double narrow = 0.0;

      for (HitFeelRules.CamHit h : hits) {
         HitFeelRules.Tier row = d.tiers().get(h.tier());
         double age = tMs - h.t();
         double k = kickAt(d, row.kick() * h.scale(), age) * cam;

         for (int i = 0; i < 3; i++) {
            push[i] += h.dir()[i] * k;
         }

         narrow = Math.max(narrow, fovAt(d, row.fov() * h.scale(), row.fovMs(), age));
      }

      double sum = Math.sqrt(push[0] * push[0] + push[1] * push[1] + push[2] * push[2]);
      double most = d.limits().kickMax() * cam;
      if (sum > most) {
         for (int i = 0; i < 3; i++) {
            push[i] *= most / sum;
         }
      }

      double widen = 0.0;
      if (releaseMs != null && role.equals("caster")) {
         HitFeelRules.Release rel = d.release();
         double age = tMs - releaseMs;
         double k = kickAt(d, rel.recoil(), age) * cam;

         for (int i = 0; i < 3; i++) {
            push[i] += back[i] * k;
         }

         widen = fovAt(d, rel.fov(), rel.fovMs(), age);
      }

      double[] shake = shakeAt(d, trauma, tMs, cam > 0.0 ? slider : 0.0);
      return new HitFeelRules.Cam(shake[0], shake[1], push, (widen - narrow) * cam);
   }

   public static double burstReach(HitFeelRules.Data d, String role, double dist) {
      return role.equals("bystander") ? 1.0 : Math.min(d.burst().farMax(), Math.max(1.0, dist / d.burst().farFrom()));
   }

   public static double burstLife(HitFeelRules.Data d, double scale) {
      return d.burst().lifeMs() * (0.7 + 0.3 * scale);
   }

   public static List<int[]> burstVoxels(HitFeelRules.Data d, String shapeName, double scale, int seed, double ageMs, boolean kill) {
      HitFeelRules.Shape sh = d.shapes().get(shapeName);
      double life = burstLife(d, scale);
      List<int[]> out = new ArrayList<>();
      if (!(ageMs < 0.0) && !(ageMs >= life)) {
         boolean hold = ageMs < d.burst().holdMs();
         double u = hold ? 0.0 : (ageMs - d.burst().holdMs()) / (life - d.burst().holdMs());
         double e = u * (2.0 - u);
         int core = round(sh.core() * scale * (hold ? 1.0 : Math.max(0.0, 1.0 - 2.5 * u)));
         int knot = core + 1 >> 1;
         if (knot > 0) {
            for (int i = 0; i < 7; i++) {
               out.add(
                  new int[]{
                     i == 1 ? knot : (i == 2 ? -knot : 0), i == 3 ? knot : (i == 4 ? -knot : 0), i == 5 ? knot : (i == 6 ? -knot : 0), knot, kill ? 3 : 0
                  }
               );
            }
         }

         if (kill) {
            double w = ageMs / life;
            double r = d.burst().killRing() * scale * (0.25 + 0.75 * w * (2.0 - w));
            int n = (int)Math.ceil((Math.PI * 2) * r / 2.0);

            for (int j = 0; j < n; j++) {
               if (!(hash01(seed + 1553, j) < w * w)) {
                  out.add(new int[]{round(r * Math.cos((Math.PI * 2) * j / n)), round(r * Math.sin((Math.PI * 2) * j / n)), 0, 2, 0});
               }
            }
         }

         double turn = (Math.PI * 2) * hash01(seed, 7);

         for (int i = 0; i < sh.rays(); i++) {
            double z0 = (1.0 - 2.0 * (i + 0.5) / sh.rays()) * (1.0 - sh.flat());
            double rad = Math.sqrt(1.0 - z0 * z0);
            double a = 2.399963229728653 * i + turn;
            double dx = rad * Math.cos(a);
            double dy = rad * Math.sin(a);
            double dz = z0;
            int len = round((i % 2 == 0 ? sh.lng() : sh.shrt()) * scale * (0.85 + 0.3 * hash01(seed + i, 11)));
            double fly = sh.fly() * len * e;
            double fall = sh.gravity() * u * u;

            for (int jx = 0; jx < len; jx++) {
               double f = (double)jx / len;
               if (hold || !(f < 1.15 * u) && !(hash01(seed * 31 + i, jx) < u * u)) {
                  double jag = sh.jag() * (2.0 * hash01(seed + i, 100 + jx / 3) - 1.0);
                  double dd = sh.start() + jx + fly;
                  int size = Math.max(1, round(sh.thick() * (1.0 - sh.taper() * f) * (hold ? 1.0 : 1.0 - 0.6 * u)));
                  out.add(
                     new int[]{
                        round(dx * dd - Math.sin(a) * jag),
                        round(dy * dd + Math.cos(a) * jag - fall),
                        round(dz * dd),
                        size,
                        f < (hold ? 0.55 : 0.3) ? 0 : (!hold && !(f < 0.75) ? 2 : 1)
                     }
                  );
               }
            }
         }

         if (sh.ring() > 0.0) {
            double r = sh.ring() * scale * (hold ? 0.6 : 0.6 + 0.9 * e);
            int n = (int)Math.ceil((Math.PI * 2) * r);

            for (int k = 0; k < n; k++) {
               if (hold || !(hash01(seed + 977, k) < u)) {
                  out.add(new int[]{round(r * Math.cos((Math.PI * 2) * k / n)), round(r * Math.sin((Math.PI * 2) * k / n)), 0, hold ? 2 : 1, hold ? 0 : 1});
               }
            }
         }

         return out;
      } else {
         return out;
      }
   }

   public static double flashAt(HitFeelRules.Data d, HitFeelRules.Tier tier, double ageMs) {
      double ms = tier.flash() * d.flash().frameMs();
      if (!(ageMs < 0.0) && !(ageMs >= ms)) {
         double u = ageMs / ms;
         return d.flash().strength() * tier.flashK() * (1.0 - u * u);
      } else {
         return 0.0;
      }
   }

   public static double[] lightAt(HitFeelRules.Data d, double light, double ageMs) {
      double ms = d.light().ms();
      if (!(ageMs < 0.0) && !(ageMs >= ms) && !(light <= 0.0)) {
         double u = ageMs / ms;
         return new double[]{d.light().strength() * light * (1.0 - u) * (1.0 - u), d.light().radius() * Math.sqrt(light) * (0.6 + 0.4 * u)};
      } else {
         return new double[]{0.0, 0.0};
      }
   }

   @Nullable
   public static HitFeelRules.ImpactFrame impactAt(HitFeelRules.Data d, HitFeelRules.Tier tier, double ageMs, double slider) {
      List<String> frames = tier.impact();
      double ms = d.impact().frameMs();
      if (!(slider <= 0.0) && !(ageMs < 0.0) && !(ageMs >= frames.size() * ms)) {
         int frame = (int)Math.floor(ageMs / ms);
         return new HitFeelRules.ImpactFrame(frame, frames.get(frame), Math.min(1.0, slider));
      } else {
         return null;
      }
   }

   public static List<double[]> impactLines(HitFeelRules.Data d, int seed, int frame, double hx, double hy, double aspect, double count, double k) {
      HitFeelRules.Impact im = d.impact();
      int n = round(im.lines() * count);
      List<double[]> out = new ArrayList<>();
      double ea = im.safe() * aspect;
      double eb = im.safe();
      double m = Math.hypot(hx / im.safe(), hy / im.safe());
      double pull = m > 0.6 ? 0.6 / m : 1.0;
      double px = hx * pull * aspect;
      double py = hy * pull;

      for (int i = 0; i < n; i++) {
         int s = seed + 17 * frame;
         double a = (Math.PI * 2) * (i + 0.8 * (hash01(s, i) - 0.5)) / n;
         double dx = Math.cos(a);
         double dy = Math.sin(a);
         double edge = Math.min(
            dx > 1.0E-6 ? (aspect - px) / dx : (dx < -1.0E-6 ? (-aspect - px) / dx : 1.0E9),
            dy > 1.0E-6 ? (1.0 - py) / dy : (dy < -1.0E-6 ? (-1.0 - py) / dy : 1.0E9)
         );
         double ux = px / ea;
         double uy = py / eb;
         double vx = dx / ea;
         double vy = dy / eb;
         double qa = vx * vx + vy * vy;
         double qb = 2.0 * (ux * vx + uy * vy);
         double qc = ux * ux + uy * uy - 1.0;
         double safe = (-qb + Math.sqrt(qb * qb - 4.0 * qa * qc)) / (2.0 * qa);
         double len = (im.len()[0] + (im.len()[1] - im.len()[0]) * hash01(s + 3, i)) * k * (1.0 - (1.0 - im.floor()) * Math.max(0.0, -dy));
         double tip = Math.max(safe, edge * (1.0 - len));
         double base = edge * 1.1 + 0.05;
         if (!(tip >= edge - 0.01)) {
            double w = im.width()[0] + (im.width()[1] - im.width()[0]) * hash01(s + 5, i) * hash01(s + 7, i);

            for (int tone = 0; tone < 2; tone++) {
               double t = tone == 0 ? tip : tip + 0.3 * (base - tip);
               double h = tone == 0 ? w : 0.4 * w;
               out.add(
                  new double[]{
                     (px + dx * t) / aspect,
                     py + dy * t,
                     (px + dx * base - dy * h) / aspect,
                     py + dy * base + dx * h,
                     (px + dx * base + dy * h) / aspect,
                     py + dy * base - dx * h,
                     tone
                  }
               );
            }
         }
      }

      return out;
   }

   public static double[] markAt(HitFeelRules.Data d, String tier, double ageMs) {
      HitFeelRules.Mark m = d.mark();
      double ms = m.ms() + m.perRankMs() * TIERS.indexOf(tier);
      return !(ageMs < 0.0) && !(ageMs >= ms)
         ? new double[]{1.0 + 0.35 * (1.0 - clamp01(ageMs / m.popMs())), clamp01((ms - ageMs) / (0.4 * ms))}
         : new double[]{1.0, 0.0};
   }

   public static List<HitFeelRules.Layer> soundOf(HitFeelRules.Data d, HitFeelRules.Plan plan, String tail) {
      HitFeelRules.Sound s = d.sound();
      List<HitFeelRules.Layer> out = new ArrayList<>();

      for (String layer : plan.layers()) {
         double gain = s.gain().get(layer) * plan.vol() * (layer.equals("sting") ? 1.0 : plan.duck());
         String file = s.alias().getOrDefault(layer, layer);
         if (gain > 0.0) {
            out.add(new HitFeelRules.Layer(file.equals("tail") ? "tail_" + tail : file, gain, s.pitched().contains(layer) ? plan.pitch() : 1.0));
         }
      }

      return out;
   }

   public static HitFeelRules.Data load(InputStream in) {
      if (in == null) {
         throw new IllegalStateException("missing /assets/blockclover/combat/hit_feel.json");
      } else {
         try {
            HitFeelRules.Data var2;
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var2 = parse(JsonParser.parseReader(reader).getAsJsonObject());
            }

            return var2;
         } catch (IOException var6) {
            throw new UncheckedIOException(var6);
         }
      }
   }

   public static HitFeelRules.Data parse(JsonObject j) {
      Map<String, HitFeelRules.Tier> tiers = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("tiers").entrySet()) {
         JsonObject t = e.getValue().getAsJsonObject();
         tiers.put(
            e.getKey(),
            new HitFeelRules.Tier(
               num(t, "trauma", 0.0),
               num(t, "kick", 0.0),
               num(t, "fov", 0.0),
               num(t, "fovMs", 0.0),
               num(t, "burst", 1.0),
               (int)num(t, "flash", 0.0),
               num(t, "flashK", 1.0),
               str(t, "mark", ""),
               num(t, "light", 0.0),
               strings(t, "sound"),
               num(t, "traumaMax", 1.0),
               strings(t, "impact"),
               num(t, "lines", 1.0)
            )
         );
      }

      JsonObject l = j.getAsJsonObject("limits");
      HitFeelRules.Limits limits = new HitFeelRules.Limits(
         num(l, "kickMax", 0.0),
         num(l, "voiceGain", 0.0),
         num(l, "voiceMs", 0.0),
         num(l, "voiceFloor", 0.0),
         num(l, "stingMs", 0.0),
         num(l, "impactMs", 0.0),
         num(l, "killImpactMs", 0.0),
         num(l, "castMs", 0.0),
         num(l, "extraVictim", 0.0),
         strings(l, "bystanderDrop"),
         num(l, "nearBlocks", 0.0),
         num(l, "farBlocks", 1.0)
      );
      Map<String, HitFeelRules.Role> roles = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("roles").entrySet()) {
         JsonElement v = e.getValue();
         if (v.isJsonPrimitive()) {
            double k = v.getAsDouble();
            roles.put(e.getKey(), new HitFeelRules.Role(k, k, k, k, k));
         } else {
            JsonObject o = v.getAsJsonObject();
            roles.put(
               e.getKey(), new HitFeelRules.Role(num(o, "camera", 0.0), num(o, "light", 0.0), num(o, "sound", 0.0), num(o, "burst", 0.0), num(o, "mark", 0.0))
            );
         }
      }

      JsonObject r = j.getAsJsonObject("repeat");
      HitFeelRules.Repeat repeat = new HitFeelRules.Repeat(
         num(r, "windowMs", 0.0),
         num(r, "after", 1.0),
         num(r, "perTargetMinMs", 0.0),
         num(r, "guarded", 1.0),
         num(r, "pitchStep", 0.0),
         (int)num(r, "pitchSteps", 0.0),
         num(r, "pitchWindowMs", 0.0)
      );
      JsonObject rl = j.getAsJsonObject("release");
      HitFeelRules.Release release = new HitFeelRules.Release(num(rl, "fov", 0.0), num(rl, "fovMs", 0.0), num(rl, "recoil", 0.0), str(rl, "sound", "release"));
      JsonObject c = j.getAsJsonObject("camera");
      HitFeelRules.Camera camera = new HitFeelRules.Camera(num(c, "maxShake", 0.0), num(c, "decayPerSec", 0.0), num(c, "kickMs", 1.0), num(c, "fovInMs", 1.0));
      JsonObject b = j.getAsJsonObject("burst");
      HitFeelRules.Burst burst = new HitFeelRules.Burst(
         num(b, "holdMs", 0.0),
         num(b, "lifeMs", 0.0),
         num(b, "nearCull", 0.0),
         num(b, "farFrom", 1.0),
         num(b, "farMax", 1.0),
         num(b, "outline", 0.0),
         num(b, "ink", 0.0),
         num(b, "glow", 0.0),
         num(b, "killRing", 0.0)
      );
      JsonObject im = j.getAsJsonObject("impact");
      Map<String, HitFeelRules.ImpactStyle> styles = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : im.getAsJsonObject("styles").entrySet()) {
         JsonObject s = ex.getValue().getAsJsonObject();
         styles.put(ex.getKey(), new HitFeelRules.ImpactStyle(str(s, "outer", ""), str(s, "inner", ""), str(s, "tint", ""), num(s, "tintK", 0.0)));
      }

      HitFeelRules.Impact impact = new HitFeelRules.Impact(
         num(im, "frameMs", 33.333),
         num(im, "lines", 0.0),
         num(im, "safe", 0.0),
         pair(im, "len"),
         pair(im, "width"),
         num(im, "floor", 1.0),
         num(im, "tintFrom", 0.0),
         str(im, "kill", ""),
         str(im, "white", ""),
         styles
      );
      JsonObject f = j.getAsJsonObject("flash");
      HitFeelRules.Flash flash = new HitFeelRules.Flash(num(f, "frameMs", 33.333), num(f, "strength", 0.0), num(f, "vignette", 0.0));
      JsonObject li = j.getAsJsonObject("light");
      HitFeelRules.Light light = new HitFeelRules.Light(num(li, "ms", 1.0), num(li, "radius", 0.0), num(li, "strength", 0.0));
      JsonObject mk = j.getAsJsonObject("mark");
      HitFeelRules.Mark mark = new HitFeelRules.Mark(
         num(mk, "popMs", 1.0), num(mk, "ms", 0.0), num(mk, "perRankMs", 0.0), str(mk, "main", ""), str(mk, "edge", ""), str(mk, "kill", "")
      );
      Map<String, List<String>> marks = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("marks").entrySet()) {
         marks.put(ex.getKey(), strings(ex.getValue().getAsJsonArray()));
      }

      JsonObject so = j.getAsJsonObject("sound");
      Map<String, Double> gain = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : so.getAsJsonObject("gain").entrySet()) {
         gain.put(ex.getKey(), ex.getValue().getAsDouble());
      }

      Map<String, String> alias = new LinkedHashMap<>();
      if (so.has("alias")) {
         for (Entry<String, JsonElement> ex : so.getAsJsonObject("alias").entrySet()) {
            alias.put(ex.getKey(), ex.getValue().getAsString());
         }
      }

      HitFeelRules.Sound sound = new HitFeelRules.Sound(num(so, "master", 1.0), Map.copyOf(gain), Map.copyOf(alias), strings(so, "pitched"));
      Map<String, HitFeelRules.Shape> shapes = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("shapes").entrySet()) {
         JsonObject s = ex.getValue().getAsJsonObject();
         shapes.put(
            ex.getKey(),
            new HitFeelRules.Shape(
               (int)num(s, "rays", 0.0),
               num(s, "long", 0.0),
               num(s, "short", 0.0),
               num(s, "thick", 1.0),
               num(s, "start", 0.0),
               num(s, "flat", 0.0),
               num(s, "jag", 0.0),
               num(s, "ring", 0.0),
               num(s, "core", 0.0),
               num(s, "fly", 0.0),
               num(s, "gravity", 0.0),
               num(s, "taper", 1.0)
            )
         );
      }

      Map<String, HitFeelRules.Element> elements = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("elements").entrySet()) {
         JsonObject s = ex.getValue().getAsJsonObject();
         elements.put(
            ex.getKey(), new HitFeelRules.Element(str(s, "core", ""), str(s, "rim", ""), str(s, "shade", ""), str(s, "shape", "pop"), str(s, "tail", "none"))
         );
      }

      Map<String, String> families = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("families").entrySet()) {
         families.put(ex.getKey(), ex.getValue().getAsString());
      }

      JsonObject df = j.getAsJsonObject("defaults");
      HitFeelRules.Defaults defaults = new HitFeelRules.Defaults(
         str(df, "move", "heavy"),
         str(df, "hand", "light"),
         str(df, "handLast", "heavy"),
         str(df, "multiTick", "light"),
         !df.has("release") || df.get("release").getAsBoolean(),
         str(df, "releaseBeat", "release")
      );
      Map<String, HitFeelRules.Row> moves = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("moves").entrySet()) {
         moves.put(ex.getKey(), row(ex.getValue().getAsJsonObject()));
      }

      return new HitFeelRules.Data(
         Map.copyOf(tiers),
         limits,
         Map.copyOf(roles),
         repeat,
         release,
         camera,
         burst,
         impact,
         flash,
         light,
         mark,
         Map.copyOf(marks),
         sound,
         Map.copyOf(shapes),
         Map.copyOf(elements),
         Map.copyOf(families),
         defaults,
         Map.copyOf(moves)
      );
   }

   private static HitFeelRules.Row row(JsonObject o) {
      Map<String, String> contacts = null;
      if (o.has("contacts")) {
         Map<String, String> var5 = new LinkedHashMap();

         for (Entry<String, JsonElement> e : o.getAsJsonObject("contacts").entrySet()) {
            var5.put(e.getKey(), e.getValue().getAsString());
         }

         contacts = Map.copyOf(var5);
      }

      Map<String, Integer> delay = new LinkedHashMap<>();
      if (o.has("delay")) {
         for (Entry<String, JsonElement> e : o.getAsJsonObject("delay").entrySet()) {
            delay.put(e.getKey(), e.getValue().getAsInt());
         }
      }

      HitFeelRules.Look look = null;
      if (o.has("look")) {
         JsonObject l = o.getAsJsonObject("look");
         look = new HitFeelRules.Look(null, str(l, "core", null), str(l, "rim", null), str(l, "shade", null), str(l, "shape", null), str(l, "tail", null));
      }

      return new HitFeelRules.Row(
         str(o, "element", null),
         str(o, "tier", null),
         contacts,
         o.has("multi") && o.get("multi").getAsBoolean(),
         Map.copyOf(delay),
         look,
         num(o, "burst", 1.0),
         o.has("release") ? o.get("release").getAsBoolean() : null,
         str(o, "releaseBeat", null)
      );
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   private static String str(JsonObject o, String key, String fallback) {
      return o.has(key) ? o.get(key).getAsString() : fallback;
   }

   private static List<String> strings(JsonObject o, String key) {
      return o.has(key) ? strings(o.getAsJsonArray(key)) : List.of();
   }

   private static List<String> strings(JsonArray a) {
      List<String> out = new ArrayList<>();
      a.forEach(x -> out.add(x.getAsString()));
      return List.copyOf(out);
   }

   private static double[] pair(JsonObject o, String key) {
      JsonArray a = o.getAsJsonArray(key);
      return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble()};
   }

   public record Burst(double holdMs, double lifeMs, double nearCull, double farFrom, double farMax, double outline, double ink, double glow, double killRing) {
   }

   public record Cam(double right, double up, double[] push, double fov) {
   }

   public record CamHit(double t, String tier, double scale, double[] dir) {
   }

   public record Camera(double maxShake, double decayPerSec, double kickMs, double fovInMs) {
   }

   public record Data(
      Map<String, HitFeelRules.Tier> tiers,
      HitFeelRules.Limits limits,
      Map<String, HitFeelRules.Role> roles,
      HitFeelRules.Repeat repeat,
      HitFeelRules.Release release,
      HitFeelRules.Camera camera,
      HitFeelRules.Burst burst,
      HitFeelRules.Impact impact,
      HitFeelRules.Flash flash,
      HitFeelRules.Light light,
      HitFeelRules.Mark mark,
      Map<String, List<String>> marks,
      HitFeelRules.Sound sound,
      Map<String, HitFeelRules.Shape> shapes,
      Map<String, HitFeelRules.Element> elements,
      Map<String, String> families,
      HitFeelRules.Defaults defaults,
      Map<String, HitFeelRules.Row> moves
   ) {
      @Nullable
      public HitFeelRules.Row row(String move) {
         return this.moves.get(move);
      }
   }

   public record Defaults(String move, String hand, String handLast, String multiTick, boolean release, String releaseBeat) {
   }

   public record Element(String core, String rim, String shade, String shape, String tail) {
   }

   public record Flash(double frameMs, double strength, double vignette) {
   }

   public record Impact(
      double frameMs,
      double lines,
      double safe,
      double[] len,
      double[] width,
      double floor,
      double tintFrom,
      String kill,
      String white,
      Map<String, HitFeelRules.ImpactStyle> styles
   ) {
   }

   public record ImpactFrame(int frame, String style, double k) {
   }

   public record ImpactStyle(String outer, String inner, String tint, double tintK) {
   }

   public record Layer(String name, double gain, double pitch) {
   }

   public record Light(double ms, double radius, double strength) {
   }

   public record Limits(
      double kickMax,
      double voiceGain,
      double voiceMs,
      double voiceFloor,
      double stingMs,
      double impactMs,
      double killImpactMs,
      double castMs,
      double extraVictim,
      List<String> bystanderDrop,
      double nearBlocks,
      double farBlocks
   ) {
   }

   public record Look(
      @Nullable String family, @Nullable String core, @Nullable String rim, @Nullable String shade, @Nullable String shape, @Nullable String tail
   ) {
      static final HitFeelRules.Look EMPTY = new HitFeelRules.Look(null, null, null, null, null, null);
   }

   public record Mark(double popMs, double ms, double perRankMs, String main, String edge, String kill) {
   }

   public static final class Pair {
      double lastMs = -1.0E9;
      int lastRank = -1;
      String lastMove = "";
      int lastContact = -1;
      int step;
   }

   public record Plan(String tier, double scale, int step, double pitch, boolean tick, boolean impact, List<String> layers, double vol, double duck) {
   }

   public record Release(double fov, double fovMs, double recoil, String sound) {
   }

   public record Repeat(double windowMs, double after, double perTargetMinMs, double guarded, double pitchStep, int pitchSteps, double pitchWindowMs) {
   }

   public record Role(double camera, double light, double sound, double burst, double mark) {
   }

   public record Row(
      @Nullable String element,
      @Nullable String tier,
      @Nullable Map<String, String> contacts,
      boolean multi,
      Map<String, Integer> delay,
      @Nullable HitFeelRules.Look look,
      double burst,
      @Nullable Boolean release,
      @Nullable String releaseBeat
   ) {
   }

   private record Seen(String key, double ms) {
   }

   public record Shape(
      int rays,
      double lng,
      double shrt,
      double thick,
      double start,
      double flat,
      double jag,
      double ring,
      double core,
      double fly,
      double gravity,
      double taper
   ) {
   }

   public record Sound(double master, Map<String, Double> gain, Map<String, String> alias, List<String> pitched) {
   }

   public record Tier(
      double trauma,
      double kick,
      double fov,
      double fovMs,
      double burst,
      int flash,
      double flashK,
      String mark,
      double light,
      List<String> sound,
      double traumaMax,
      List<String> impact,
      double lines
   ) {
   }

   public static final class Viewer {
      public double trauma;
      public double ms;
      final Map<String, HitFeelRules.Pair> pairs = new HashMap<>();
      List<HitFeelRules.Seen> casts = new ArrayList<>();
      List<HitFeelRules.Voice> voices = new ArrayList<>();
      double impactMs = -1.0E9;
      double killImpactMs = -1.0E9;
      double stingMs = -1.0E9;

      public double activeGain(HitFeelRules.Data d, double tMs) {
         double s = 0.0;

         for (HitFeelRules.Voice v : this.voices) {
            s += v.gain() * (1.0 - (tMs - v.ms()) / d.limits().voiceMs());
         }

         return s;
      }
   }

   private record Voice(double ms, double gain) {
   }
}
