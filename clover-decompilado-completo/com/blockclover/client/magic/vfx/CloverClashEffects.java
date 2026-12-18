package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.SpellContactPayload;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverClashEffects {
   private static final String FIRE = "magna_exploding_fireball";
   private static final String WATER = "noelle_sea_dragons_waterball";
   private static final String SLAM = "magna_grand_slam";
   private static final String ORB = "luck_thunderclap_crumbling_orb";
   private static final String WALL = "heath_ice_wall";
   private static final String FUNERAL = "heath_ice_funeral";
   private static final String NEST = "noelle_sea_dragons_nest";
   private static final String FREEZE = "heath_ground_freeze";
   private static final String CAGE = "heath_cage_of_infinite_hail";
   private static final String ASTA = "asta_demon_slayer_leap_slam";
   private static final String HARPE = "mars_harpe";
   private static final String SHOWER = "yuno_wind_blades_shower";
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private static final int LIMIT = 24;
   private static final int KEYS = 96;
   static final double BREACH_HIGH = 3.1;
   static final double THAW = 7.0;
   private static final String VAPOUR = "frameOverAge:[[0,1],[0.3,4],[1,7]],direction:[0,1,0],gravity:-0.003,drag:0.07,";
   private static final double[] RIGHT = new double[]{1.0, 0.0, 0.0};
   private static final double[] UP = new double[]{0.0, 1.0, 0.0};
   private static final double[] FORWARD = new double[]{0.0, 0.0, -1.0};
   private static final Map<String, List<CloverClashEffects.Chip>> CHIPS = Map.of(
      "fire",
      List.of(
         new CloverClashEffects.Chip("magna_exploding_fireball", "sparks", 8, 0.5),
         new CloverClashEffects.Chip("magna_exploding_fireball", "blast_flecks", 10, 0.32)
      ),
      "water",
      List.of(
         new CloverClashEffects.Chip("noelle_sea_dragons_waterball", "burst_beads", 8, 0.36),
         new CloverClashEffects.Chip("noelle_sea_dragons_waterball", "burst_needles", 7, 0.5)
      ),
      "lightning",
      List.of(
         new CloverClashEffects.Chip("luck_thunderclap_crumbling_orb", "hit_zaps_1", 6, 0.42),
         new CloverClashEffects.Chip("luck_thunderclap_crumbling_orb", "hit_flecks_1", 8, 0.36)
      ),
      "ice",
      List.of(
         new CloverClashEffects.Chip("heath_ice_wall", "hit_chips_0", 8, 0.32), new CloverClashEffects.Chip("heath_ice_wall", "wall_break_grains", 8, 0.26)
      ),
      "anti",
      List.of(new CloverClashEffects.Chip("asta_demon_slayer_leap_slam", "ink_shed", 12, 0.34))
   );
   private static final Map<String, CloverClashEffects.Kit> KITS = Map.of(
      "magna_exploding_fireball",
      new CloverClashEffects.Kit("embers|sparks|blast_flecks|rising_embers", "plume", "comet|ball"),
      "noelle_sea_dragons_waterball",
      new CloverClashEffects.Kit("crown|lumps|spout|burst_.*|spindrift|fine|flecks|rain", null, "core|rim|film"),
      "magna_grand_slam",
      new CloverClashEffects.Kit("slam|slam_sparks|slam_flecks|back_embers|back_motes|spit_arcs|spit_motes", null, "drive"),
      "luck_thunderclap_crumbling_orb",
      new CloverClashEffects.Kit("discharge_1|hit_zaps_1|hit_flecks_1", null, "(orb|lash|trail)_%d"),
      "heath_ice_funeral",
      new CloverClashEffects.Kit("strike_splinters|strike_motes|falling_snow", null, "return_shard_%d"),
      "heath_cage_of_infinite_hail",
      new CloverClashEffects.Kit("", null, "hail_%d"),
      "mars_harpe",
      new CloverClashEffects.Kit("", null, "blade_%d"),
      "yuno_wind_blades_shower",
      new CloverClashEffects.Kit("", null, "knife_%d"),
      "hage_three_leaf_mana_bolt",
      new CloverClashEffects.Kit("", null, "ball|braid"),
      "magna_exploding_buckshot",
      new CloverClashEffects.Kit("", null, "shot_%d")
   );
   private static final LinkedHashMap<SpellContactPayload, CloverClashEffects.Fx> LIVE = new LinkedHashMap<>();
   private static final LinkedHashMap<ClashContacts.Key, Long> STOPPED = new LinkedHashMap<>();
   private static final LinkedHashMap<ClashContacts.Key, Long> UNITED = new LinkedHashMap<>();
   private static final LinkedHashMap<ClashContacts.Key, double[]> MELTED = new LinkedHashMap<>();
   private static final LinkedHashMap<ClashContacts.Key, float[]> WAVES = new LinkedHashMap<>();
   private static final ArrayDeque<SpellContactPayload> BREACHES = new ArrayDeque<>();
   private static final ArrayDeque<CloverActiveCasts.Cast> REMOVED = new ArrayDeque<>();
   private static final Map<String, CloverMagnaEffectLayers> SUBSETS = new HashMap<>();

   private CloverClashEffects() {
   }

   static boolean active() {
      return !LIVE.isEmpty();
   }

   public static double stoppedAt(int entity, String move, long start, int index) {
      Long tick = STOPPED.isEmpty() ? null : STOPPED.get(new ClashContacts.Key(entity, move, start, index));
      return tick == null ? Double.NaN : tick.longValue();
   }

   static double unitedAt(int entity, long start) {
      Long tick = UNITED.isEmpty() ? null : UNITED.get(new ClashContacts.Key(entity, "magna_exploding_fireball", start, 0));
      return tick == null ? Double.NaN : tick.longValue();
   }

   static double cannonScale() {
      ClashTraits t = ClashTraits.get();
      return t.tuning().unionRadius() / t.pieces().get("magna_exploding_fireball").burst();
   }

   static void sag(int owner, long start, double now, double[] panes) {
      Arrays.fill(panes, 0.0);
      if (!MELTED.isEmpty()) {
         for (int pane = 0; pane < panes.length; pane++) {
            double[] h = MELTED.get(new ClashContacts.Key(owner, "heath_ice_wall", start, pane));
            if (h != null && !(now < h[0])) {
               panes[pane] = (h[2] <= 0.0 ? 0.97 : 0.55) * (1.0 - h[1] + (h[1] - h[2]) * Math.min(1.0, (now - h[0]) / 9.0));
            }
         }
      }
   }

   public static int patchLit(int entity, Vec3 at, long tick) {
      return CloverMagnaEffects.lit(entity, at, tick);
   }

   @Nullable
   static float[] waveCut(int entity, long start) {
      return WAVES.isEmpty() ? null : WAVES.get(new ClashContacts.Key(entity, "heath_ground_freeze", start, 0));
   }

   @Nullable
   static float[] breach(int owner, Vec3 centre, double radius, double now) {
      for (SpellContactPayload b : BREACHES) {
         double age = now - b.tick();
         double ticks = ClashTraits.get().tuning().breachTicks();
         double top = 4.1;
         if (b.b().entity() == owner && !(age < 0.0) && !(age >= ticks)) {
            double line = ticks - age < 7.0 ? top * (ticks - age) / 7.0 : top;
            return new float[]{
               (float)centre.x,
               (float)centre.y,
               (float)centre.z,
               (float)Math.atan2(b.pos().x - centre.x, b.pos().z - centre.z),
               (float)(ClashTraits.get().tuning().breachWidth() / 2.0),
               (float)Math.min(1.0, 0.2 + 0.2 * age),
               (float)line,
               (float)radius
            };
         }
      }

      return null;
   }

   static void removed(CloverActiveCasts.Cast cast) {
      if (REMOVED.size() >= 8) {
         REMOVED.removeFirst();
      }

      REMOVED.addLast(cast);
   }

   public static void clear() {
      LIVE.clear();
      STOPPED.clear();
      UNITED.clear();
      MELTED.clear();
      WAVES.clear();
      BREACHES.clear();
      REMOVED.clear();
      SUBSETS.clear();
   }

   public static void accept(SpellContactPayload c) {
      ClientLevel level = Minecraft.getInstance().level;
      Vec3 pt = c.pos();
      if (level != null && Double.isFinite(pt.x + pt.y + pt.z) && Math.abs(level.getGameTime() - c.tick()) <= 200L && !LIVE.containsKey(c)) {
         ClashContacts.Key a = c.a();
         ClashContacts.Key b = c.b();
         switch (c.kind()) {
            case TIE:
               stop(a, c.tick());
               stop(b, c.tick());
               break;
            case WIN:
            case UNION:
               stop(b, c.tick());
               break;
            case CUT:
            case DEFLECT:
               stop(a, c.tick());
               break;
            case WAVE_TIE:
            case ZONE_HOLD:
               put(
                  WAVES,
                  new ClashContacts.Key(a.entity(), "heath_ground_freeze", a.start(), 0),
                  new float[]{(float)pt.x, (float)pt.z, c.value(), c.kind() == SpellContactPayload.Kind.WAVE_TIE ? 1.0F : 0.0F}
               );
               break;
            case BREACH:
               if (BREACHES.size() >= 8) {
                  BREACHES.removeFirst();
               }

               BREACHES.addLast(c);
         }

         if (c.kind() == SpellContactPayload.Kind.UNION) {
            put(UNITED, new ClashContacts.Key(a.entity(), "magna_exploding_fireball", a.start(), 0), c.tick());
         }

         boolean fireOnWall = b.move().equals("heath_ice_wall") && element(a).equals("fire");
         if (fireOnWall) {
            double[] last = MELTED.get(b);
            put(MELTED, b, new double[]{c.tick(), last == null ? 1.0 : last[2], c.kind() == SpellContactPayload.Kind.BARRIER_BREAK ? 0.0 : c.value()});
         }

         CloverClashEffects.Fx fx = new CloverClashEffects.Fx(c);

         try {
            if (c.kind().ordinal() >= SpellContactPayload.Kind.WAVE_TIE.ordinal()) {
               area(fx, level.getEntity(a.entity()) instanceof LivingEntity e ? e.position() : pt);
            } else {
               pieces(fx, fireOnWall, level.getEntity(b.entity()) instanceof LivingEntity e ? e : null);
            }
         } catch (RuntimeException var10) {
            BlockClover.LOGGER.warn("Clash contact {}: {}", c.kind(), var10.toString());
         }

         for (CloverClashEffects.Part p : fx.parts) {
            p.seed = c.tick() * 31L + fx.parts.indexOf(p) + Double.doubleToLongBits(pt.x);
            fx.life = Math.max(fx.life, p.delay + p.life);
         }

         if (c.kind() == SpellContactPayload.Kind.UNION) {
            fx.life = Math.max(fx.life, 200.0);
         }

         if (LIVE.size() >= 24) {
            LIVE.pollFirstEntry();
         }

         LIVE.put(c, fx);
      }
   }

   private static <V> void put(LinkedHashMap<ClashContacts.Key, V> map, ClashContacts.Key key, V value) {
      if (map.size() >= 96) {
         map.pollFirstEntry();
      }

      map.put(key, value);
   }

   private static void stop(ClashContacts.Key key, long tick) {
      if (key.entity() >= 0) {
         put(STOPPED, key, tick);
      }
   }

   private static String element(ClashContacts.Key k) {
      ClashTraits t = ClashTraits.get();
      ClashTraits.Piece piece = t.pieces().get(k.move());
      if (piece != null) {
         return piece.element();
      } else {
         ClashTraits.Barrier barrier = t.barriers().get(k.move());
         return barrier != null ? barrier.element() : (k.entity() >= 0 && !k.move().startsWith("asta_") ? "" : "anti");
      }
   }

   private static void pieces(CloverClashEffects.Fx fx, boolean fireOnWall, @Nullable LivingEntity second) {
      SpellContactPayload c = fx.c;
      SpellContactPayload.Kind kind = c.kind();
      ClashContacts.Key a = c.a();
      ClashContacts.Key b = c.b();
      Vec3 pt = c.pos();
      boolean cut = kind == SpellContactPayload.Kind.CUT;
      boolean tie = kind == SpellContactPayload.Kind.TIE;
      boolean union = kind == SpellContactPayload.Kind.UNION;
      boolean barrier = kind == SpellContactPayload.Kind.BARRIER_HIT || kind == SpellContactPayload.Kind.BARRIER_BREAK;
      String ea = element(a);
      String eb = cut ? "anti" : element(b);
      ClashTraits.Piece piece = ClashTraits.get().pieces().get(a.move());
      double spent = piece == null ? 20.0 : piece.mana() * 1.5;
      double size = Math.clamp(spent / 15.0, 0.45, 1.8);

      for (String e : ea.equals(eb) ? List.of(ea) : List.of(ea, eb)) {
         for (CloverClashEffects.Chip chip : CHIPS.getOrDefault(e, List.of())) {
            fx.parts.add(burst(chip.art, chip.layer, (int)Math.round(chip.count * size), chip.speed * (0.6 + 0.4 * size), pt, 0.0, ""));
         }
      }

      double flash = (tie ? 0.6 : (union ? 0.55 : (kind == SpellContactPayload.Kind.BARRIER_BREAK ? 0.4 : 0.26))) * Math.clamp(spent / 20.0, 0.0, 1.0);
      if (!fx.parts.isEmpty() && flash >= 0.06) {
         fx.parts.get(0).flash = flash;
      }

      boolean steams = (ea.equals("fire") && eb.equals("water") || ea.equals("water") && eb.equals("fire")) && !b.move().equals("heath_ice_wall");
      if (steams) {
         fx.parts.add(tie ? steam(pt.add(0.0, -0.9, 0.0), 2.0, 0.0, 0.035) : steam(pt, 0.7 + 0.3 * size, 0.0, 0.05));
      }

      if (tie) {
         breakAt(fx, a, pt, 0.85);
      }

      if (tie || kind == SpellContactPayload.Kind.WIN) {
         breakAt(fx, b, pt, tie ? 0.85 : 0.7);
      }

      if (cut) {
         fx.parts.add(burst("asta_demon_slayer_leap_slam", "ink_shed", 16, 0.2, pt, 1.0, "gravity:-0.004,drag:0.1,lifetime:17,lifetimeJitter:5"));
         fx.parts.add(burst("asta_demon_slayer_leap_slam", "rim_rise", 9, 0.34, pt, 1.0, "gravity:0.012,lifetime:12"));
         split(fx, a, pt);
      }

      if (b.move().equals("noelle_sea_dragons_nest") && barrier && second != null) {
         Vec3 out = pt.subtract(CloverNoelleStatus.of(second).nestCentre()).multiply(1.0, 0.0, 1.0);
         String dir = out.lengthSqr() < 1.0E-6
            ? "direction:[0,1,0],"
            : String.format(Locale.ROOT, "direction:[%.3f,0,%.3f],", out.normalize().x, out.normalize().z);
         fx.parts.add(burst("noelle_sea_dragons_nest", "spray_whisker", 9, 0.34, pt, 0.0, dir + "spread:60,lifetime:11"));
         fx.parts.add(burst("noelle_sea_dragons_nest", "wall_drops", 14, 0.26, pt, 0.0, dir + "spread:75,gravity:0.04,lifetime:13"));
         fx.parts.add(burst("noelle_sea_dragons_nest", "foam_curl", 5, 0.12, pt, 0.0, dir + "spread:45,lifetime:14"));
         if (kind == SpellContactPayload.Kind.BARRIER_BREAK) {
            fx.parts.add(burst("noelle_sea_dragons_nest", "rim_flicks", 8, 0.4, pt, 0.0, "spread:80,gravity:0.04,lifetime:16"));
         }
      }

      if (fireOnWall) {
         Vec3 face = second == null ? new Vec3(1.0, 0.0, 0.0) : pt.subtract(second.position()).multiply(1.0, 0.0, 1.0).normalize();
         Vec3 along = new Vec3(-face.z, 0.0, face.x);
         fx.parts
            .add(
               stream(
                  "noelle_sea_dragons_waterball",
                  "burst_drops",
                  1.3,
                  18.0,
                  pt,
                  0.0,
                  "shape:{type:'sphere',radius:0.35},spread:60,gravity:0.05,lifetime:13",
                  0.03
               )
            );
         fx.parts.add(steam(pt.add(along.scale(-0.28)), 0.5, 1.0, 0.06));
         fx.parts.add(steam(pt.add(along.scale(0.24)), 0.5, 6.0, 0.06));
      } else if (b.move().equals("heath_ice_wall") && ea.equals("water") && barrier) {
         CloverClashEffects.Part ice = held(a, c.tick());
         if (ice != null) {
            ice.tint = 3;
            ice.life = 5.0;
            ice.fadeTo = 0.45;
            fx.parts.add(ice);
         }

         String fall = "gravity:0.05,lifetime:14";
         fx.parts.add(burst("heath_ice_wall", "hit_chips_0", 16, 0.24, pt, 5.0, fall));
         fx.parts.add(burst("heath_ice_wall", "wall_break_grains", 12, 0.16, pt, 5.0, fall));
         fx.parts.add(burst("heath_ice_wall", "wall_break_powder", 6, 0.08, pt, 5.0, "gravity:0.01,lifetime:18"));
      }

      if (union) {
         CloverClashEffects.Part zaps = stream(
            "luck_thunderclap_crumbling_orb", "hit_zaps_1", 2.5, 160.0, pt, 0.0, "shape:{type:'sphere',radius:0.5},gravity:0,lifetime:4,lifetimeJitter:1", 0.1
         );
         CloverClashEffects.Part arcs = part(
            "luck_thunderclap_crumbling_orb",
            sub("luck_thunderclap_crumbling_orb", "lash_1", "start:0,end:200,frames:" + cycle(200.0, 3.0), 0.0),
            pt,
            0.0,
            200.0
         );
         arcs.k = 1.7;
         zaps.onBall = arcs.onBall = true;
         fx.parts.add(zaps);
         fx.parts.add(arcs);
      }
   }

   private static void second(CloverClashEffects.Fx fx) {
      ClashContacts.Key a = fx.c.a();
      CloverActiveCasts.Cast host = CloverActiveCasts.get(a.entity(), a.start(), "magna_exploding_fireball");
      if (host != null && host.source() instanceof CloverMagnaProjectileSource ball && ball.landing() != null) {
         fx.landed = true;
         double at = ball.landedAt() + a.start() - fx.c.tick();
         Vec3 p = ball.landing().add(0.0, 1.2, 0.0);
         CloverClashEffects.Part blast = part(
            "luck_thunderclap_crumbling_orb",
            sub("luck_thunderclap_crumbling_orb", KITS.get("luck_thunderclap_crumbling_orb").burst, "", impact("luck_thunderclap_crumbling_orb")),
            p,
            at + 2.0,
            30.0
         );
         blast.k = cannonScale() * 1.5;
         CloverClashEffects.Part again = burst("luck_thunderclap_crumbling_orb", "hit_zaps_1", 18, 0.6, p, at + 2.0, "gravity:0.01,lifetime:12");
         again.flash = 0.55;

         for (CloverClashEffects.Part part : fx.parts) {
            if (part.onBall) {
               part.life = Math.min(part.life, at);
            }
         }

         for (CloverClashEffects.Part partx : List.of(blast, again)) {
            partx.seed = fx.c.tick() + fx.parts.size();
            fx.parts.add(partx);
         }

         fx.life = at + 34.0;
      }
   }

   private static void area(CloverClashEffects.Fx fx, Vec3 from) {
      SpellContactPayload c = fx.c;
      Vec3 pt = c.pos();
      CloverMagnaScorchPayload patch = CloverMagnaEffects.patch(c.b().entity(), c.b().start(), pt);
      boolean wave = c.kind().ordinal() <= SpellContactPayload.Kind.ZONE_HOLD.ordinal();
      Vec3 z = !wave && c.kind() != SpellContactPayload.Kind.SKIM && patch != null ? patch.position() : pt;
      double r = wave ? c.value() : (patch == null ? 1.25 : patch.radius());
      String hiss = "direction:[0,1,0],spread:60,gravity:0.02,lifetime:8";
      String wisps = "shape:{type:'sphere',radius:1.2},direction:[0,1,0],spread:15,gravity:0,lifetime:22";
      switch (c.kind()) {
         case DEFLECT:
            fx.parts.add(burst("magna_exploding_fireball", "sparks", 10, 0.23, pt, 0.0, "lifetime:5"));
            fx.parts.add(burst("asta_demon_slayer_leap_slam", "ink_shed", 5, 0.18, pt, 0.0, "lifetime:7"));
            break;
         case WAVE_TIE:
         case ZONE_HOLD:
         case WAVE_WIN:
            boolean out = c.kind() != SpellContactPayload.Kind.ZONE_HOLD;
            double back = Math.atan2(from.x - z.x, from.z - z.z);
            double[][] edge = new double[][]{{-1.15, 0.0}, {-0.6, 0.5}, {0.0, 0.62}, {0.6, 0.5}, {1.15, 0.0}};

            for (double[] e : edge) {
               Vec3 p = new Vec3(z.x + r * Math.sin(back + e[0]), z.y + 0.12, z.z + r * Math.cos(back + e[0]));
               double k = 2.0 * Math.abs(e[0]);
               fx.parts
                  .add(
                     stream(
                        "heath_ground_freeze",
                        "gather_haze",
                        1.6,
                        out ? 9.0 : 34.0,
                        p,
                        k,
                        "frameOverAge:[[0,1],[0.3,4],[1,7]],direction:[0,1,0],gravity:-0.003,drag:0.07,shape:{type:'sphere',radius:0.4},spread:40,lifetime:13",
                        0.07
                     )
                  );
               fx.parts.add(burst("magna_exploding_fireball", "sparks", 4, 0.2, p, k, "direction:[0,1,0],spread:65,gravity:0.02,lifetime:8"));
               fx.parts.add(burst("noelle_sea_dragons_waterball", "burst_drops", 4, 0.14, p, k + 1.0, "direction:[0,1,0],spread:70,gravity:0.05,lifetime:9"));
               if (e[1] > 0.0) {
                  fx.parts.add(steam(p, e[1], k, 0.045));
               }

               if (e[1] > 0.0 && !out) {
                  fx.parts.add(steam(p, e[1] * 0.8, k + 13.0, 0.045));
               }
            }

            if (out) {
               fx.parts.add(steam(z.add(0.0, 0.1, 0.0), 1.5, 3.0, 0.04));
               fx.parts.add(stream("magna_exploding_fireball", "wisps", 1.2, 12.0, z.add(0.0, 0.4, 0.0), 3.0, wisps.replace("1.2}", "1.1}"), 0.045));
               CloverMagnaEffects.putOut(patch, c.tick());
            }
            break;
         case BREACH:
            ClientLevel level = Minecraft.getInstance().level;
            Vec3 centre = level != null && level.getEntity(c.b().entity()) instanceof LivingEntity owner ? CloverNoelleStatus.of(owner).nestCentre() : pt;
            Vec3 out = pt.subtract(centre).multiply(1.0, 0.0, 1.0);
            Vec3 dirx = out.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : out.normalize();
            Vec3 tan = new Vec3(-dirx.z, 0.0, dirx.x);
            Vec3 foot = new Vec3(pt.x, centre.y, pt.z);
            String wayx = String.format(Locale.ROOT, "direction:[%.3f,0.25,%.3f],", dirx.x, dirx.z);
            double ticks = ClashTraits.get().tuning().breachTicks();
            double[][] arch = new double[][]{{0.5, -1.3}, {0.5, 1.3}, {1.8, -1.0}, {1.8, 1.0}, {3.1, 0.0}};

            for (double[] h : arch) {
               Vec3 px = foot.add(tan.scale(h[1])).add(0.0, h[0], 0.0);
               fx.parts.add(burst("heath_ice_wall", "hit_chips_0", 5, 0.3, px, 0.0, wayx + "spread:55,gravity:0.04,lifetime:13"));
               fx.parts.add(burst("heath_ice_wall", "wall_break_grains", 4, 0.2, px, 0.0, wayx + "spread:70,gravity:0.035,lifetime:15"));
               fx.parts.add(burst("heath_ice_wall", "wall_break_powder", 1, 0.07, px, 1.0, wayx + "spread:40,gravity:0.004,lifetime:18"));
            }

            fx.parts
               .add(
                  stream(
                     "heath_ground_freeze",
                     "set_glint",
                     0.7,
                     ticks - 2.0 - 7.0,
                     foot.add(0.0, 1.7, 0.0),
                     2.0,
                     "shape:{type:'sphere',radius:1.6},gravity:0.002,lifetime:10",
                     0.015
                  )
               );

            for (double side : new double[]{-1.2, 1.2}) {
               fx.parts
                  .add(
                     stream(
                        "noelle_sea_dragons_nest",
                        "wall_drops",
                        2.2,
                        7.0,
                        foot.add(tan.scale(side)).add(0.0, 1.6, 0.0),
                        ticks - 7.0,
                        "shape:{type:'sphere',radius:0.9},direction:[0,-1,0],spread:25,gravity:0.05,lifetime:12",
                        0.05
                     )
                  );
            }

            fx.parts.get(0).flash = 0.14;
            break;
         case MELT:
            CloverActiveCasts.Cast cage = CloverActiveCasts.get(c.b().entity(), c.b().start(), "heath_cage_of_infinite_hail");
            ClashTraits.Piece burster = ClashTraits.get().pieces().get(c.a().move());
            if (cage == null || !(cage.source() instanceof CloverHeathSource heath) || burster == null) {
               return;
            }

            for (int i = 0; i < heath.hailCount(); i++) {
               Vec3 s = heath.hail(i, c.tick());
               if (s != null
                  && !(Math.abs(s.y - pt.y) > 3.0)
                  && !(Math.hypot(s.x - pt.x, s.z - pt.z) > burster.burst())
                  && Double.isNaN(stoppedAt(c.b().entity(), "heath_cage_of_infinite_hail", c.b().start(), i))) {
                  stop(new ClashContacts.Key(c.b().entity(), "heath_cage_of_infinite_hail", c.b().start(), i), c.tick());
                  Vec3 px = new Vec3(s.x, Math.max(s.y + 1.0, pt.y), s.z);
                  double kx = Math.min(2.0, Math.hypot(s.x - pt.x, s.z - pt.z) / 5.0);
                  fx.parts.add(steam(px.add(0.0, -0.8, 0.0), 1.05, kx, 0.05));
                  fx.parts
                     .add(burst("magna_exploding_fireball", "blast_flecks", 8, 0.18, px, kx, "shape:{type:'sphere',radius:0.5},gravity:-0.004,lifetime:9"));
                  fx.parts
                     .add(
                        burst(
                           "heath_cage_of_infinite_hail",
                           "air_haze",
                           12,
                           0.12,
                           px,
                           kx,
                           "frameOverAge:[[0,1],[0.3,4],[1,7]],direction:[0,1,0],gravity:-0.003,drag:0.07,shape:{type:'sphere',radius:0.7},spread:180,lifetime:16"
                        )
                     );
                  fx.parts
                     .add(
                        burst(
                           "heath_cage_of_infinite_hail",
                           "burst_powder",
                           3,
                           0.05,
                           px,
                           kx,
                           "shape:{type:'sphere',radius:0.6},gravity:-0.003,lifetime:14,frameOverAge:[[0,0],[1,7]]"
                        )
                     );
                  fx.parts
                     .add(burst("noelle_sea_dragons_waterball", "burst_drops", 6, 0.08, px, kx + 1.0, "direction:[0,-1,0],spread:50,gravity:0.05,lifetime:16"));
               }
            }
            break;
         case DOUSE:
            fx.parts
               .add(
                  burst(
                     "noelle_sea_dragons_waterball", "burst_drops", 14, 0.3, z.add(0.0, 0.3, 0.0), 0.0, "direction:[0,1,0],spread:75,gravity:0.045,lifetime:13"
                  )
               );
            fx.parts.get(0).flash = 0.1;
            fx.parts.add(steam(z.add(0.0, 0.1, 0.0), 1.9, 0.0, 0.036));

            for (int kx = 0; kx < 5; kx++) {
               double angle = 0.8 + kx * 1.257;
               Vec3 px = z.add(r * 0.72 * Math.sin(angle), 0.12, r * 0.72 * Math.cos(angle));
               fx.parts.add(steam(px, 0.6, 1 + kx, 0.05));
               fx.parts
                  .add(
                     stream(
                        "heath_ground_freeze",
                        "gather_haze",
                        1.4,
                        9.0,
                        px,
                        kx,
                        "frameOverAge:[[0,1],[0.3,4],[1,7]],direction:[0,1,0],gravity:-0.003,drag:0.07,shape:{type:'sphere',radius:0.45},spread:40,lifetime:13",
                        0.08
                     )
                  );
               fx.parts.add(burst("magna_exploding_fireball", "sparks", 3, 0.2, px, kx, hiss));
            }

            fx.parts.add(stream("magna_exploding_fireball", "wisps", 1.1, 14.0, z.add(0.0, 0.4, 0.0), 2.0, wisps, 0.045));
            CloverMagnaEffects.putOut(patch, c.tick());
            break;
         case SKIM:
            Vec3 way = pt.subtract(from).multiply(1.0, 0.0, 1.0);
            Vec3 dir = way.lengthSqr() < 1.0E-6 ? Vec3.ZERO : way.normalize().scale(r / 2.0);
            if (c.value() > 0.0F) {
               for (int j = -2; j <= 2; j++) {
                  Vec3 px = pt.add(dir.scale(j)).add(0.0, 0.3, 0.0);
                  fx.parts.add(steam(px, 0.6 + 0.12 * ((j + 2) % 3), (j + 2) * 0.6, 0.04));
                  fx.parts.add(burst("magna_exploding_fireball", "sparks", 3, 0.2, px, (j + 2) * 0.6, hiss));
               }
            } else {
               fx.parts.add(steam(pt.add(0.0, 0.3, 0.0), c.value() == 0.0F ? 2.0 : 1.6, 0.0, 0.035));
               fx.parts.add(burst("magna_exploding_fireball", "sparks", 8, 0.2, pt.add(0.0, 0.5, 0.0), 0.0, hiss));
            }

            fx.parts.get(1).flash = 0.1;
            if (c.value() >= 0.0F) {
               fx.parts.add(stream("magna_exploding_fireball", "wisps", 1.1, 14.0, z.add(0.0, 0.4, 0.0), 2.0, wisps, 0.045));
               CloverMagnaEffects.putOut(patch, c.tick());
            }
            break;
         case ZONE_CUT:
            fx.parts.add(burst("asta_demon_slayer_leap_slam", "ink_shed", 12, 0.34, pt, 0.0, ""));
            fx.parts.add(burst("asta_demon_slayer_leap_slam", "ink_shed", 8, 0.16, pt, 1.0, "gravity:-0.004,drag:0.1,lifetime:15,lifetimeJitter:4"));
            fx.parts.get(0).flash = 0.2;
            break;
         case RETURN_HIT:
            fx.parts.add(burst("asta_demon_slayer_leap_slam", "ink_shed", 9, 0.22, pt, 0.0, "lifetime:6"));
      }
   }

   private static CloverClashEffects.Part part(String art, CloverMagnaEffectLayers layers, Vec3 at, double delay, double life) {
      CloverClashEffects.Part p = new CloverClashEffects.Part();
      p.art = art;
      p.layers = layers;
      p.at = at;
      p.delay = delay;
      p.life = life;
      return p;
   }

   private static CloverClashEffects.Part burst(String art, String layer, int count, double speed, Vec3 at, double delay, String more) {
      return part(
         art,
         sub(
            art,
            layer,
            String.format(
               Locale.ROOT,
               "burst:[{at:0,count:%d}],rate:0,start:0,end:1,shape:{type:'sphere',radius:0.12},direction:[0,1,0],spread:180,speed:%.3f,speedJitter:0.5,gravity:0.03,drag:0.08,lifetime:10,lifetimeJitter:3,velocity:[0,0,0],radial:false,inherit:0,local:false,max:256%s",
               Math.max(1, count),
               speed,
               more.isEmpty() ? "" : "," + more
            ),
            0.0
         ),
         at,
         delay,
         32.0
      );
   }

   private static CloverClashEffects.Part stream(String art, String layer, double rate, double ticks, Vec3 at, double delay, String more, double speed) {
      return part(
         art,
         sub(
            art,
            layer,
            String.format(
               Locale.ROOT,
               "burst:[],rate:%.2f,start:0,end:%.2f,shape:{type:'sphere',radius:0.12},direction:[0,1,0],spread:180,speed:%.3f,speedJitter:0.5,gravity:0.03,drag:0.08,lifetime:10,lifetimeJitter:3,velocity:[0,0,0],radial:false,inherit:0,local:false,max:256%s",
               rate,
               Math.max(1.0, ticks),
               speed,
               more.isEmpty() ? "" : "," + more
            ),
            0.0
         ),
         at,
         delay,
         Math.max(1.0, ticks) + 30.0
      );
   }

   private static CloverClashEffects.Part steam(Vec3 at, double scale, double delay, double rise) {
      CloverClashEffects.Part p = part(
         "heath_ice_wall",
         sub(
            "heath_ice_wall",
            "steam_0",
            String.format(Locale.ROOT, "start:0,end:28,scale:%.3f,clipStart:0,frames:%s,dissolve:[[8,0],[28,0.92]]", scale, cycle(27.599999999999998, 2.3)),
            0.0
         ),
         at,
         delay,
         28.0
      );
      p.rise = rise;
      return p;
   }

   private static String cycle(double until, double step) {
      StringBuilder frames = new StringBuilder("[");

      for (int k = 0; k * step < until; k++) {
         frames.append(k == 0 ? "" : ",").append(String.format(Locale.ROOT, "[%.1f,%d]", k * step, step == 3.0 ? 7 + k % 3 : k));
      }

      return frames.append("]").toString();
   }

   private static double impact(String art) {
      CloverMoveDef def = CloverMoveVfxRenderer.def(art);
      return def == null ? 0.0 : def.beat("impact");
   }

   private static void breakAt(CloverClashEffects.Fx fx, ClashContacts.Key piece, Vec3 pt, double k) {
      CloverClashEffects.Kit kit = KITS.get(piece.move());
      if (kit != null && !kit.burst.isEmpty()) {
         CloverClashEffects.Part blast = part(piece.move(), sub(piece.move(), kit.burst, "", impact(piece.move())), pt, 0.0, 40.0);
         blast.k = k;
         fx.parts.add(blast);
         if (kit.body != null) {
            CloverClashEffects.Part body = part(piece.move(), sub(piece.move(), kit.body, "", impact(piece.move())), pt.add(0.0, -0.405, 0.0), 0.0, 7.0);
            body.k = 0.45;
            body.fadeFrom = 0.15;
            body.fadeTo = 1.0;
            body.fadePow = 1.5;
            fx.parts.add(body);
         }
      }
   }

   @Nullable
   private static CloverClashEffects.Part held(ClashContacts.Key piece, long tick) {
      CloverClashEffects.Kit kit = KITS.get(piece.move());
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(piece.entity(), piece.start(), piece.move());

      for (CloverActiveCasts.Cast c : REMOVED) {
         if (cast == null && c.entityId() == piece.entity() && c.startTick() == piece.start() && c.move().id().equals(piece.move())) {
            cast = c;
         }
      }

      if (kit != null && !kit.flight.isEmpty() && cast != null) {
         CloverClashEffects.Part p = new CloverClashEffects.Part();
         p.art = piece.move();
         p.snap = cast;
         p.snapTick = tick - piece.start() - 0.02;
         String flight = piece.move();

         int n = switch (flight) {
            case "luck_thunderclap_crumbling_orb", "magna_exploding_buckshot" -> piece.index() + 1;
            case "mars_harpe" -> CloverMarsSource.bladeLayer(piece.index());
            default -> piece.index();
         };
         flight = String.format(kit.flight, n);
         p.snapIds = id -> id.matches(flight);
         return p;
      } else {
         return null;
      }
   }

   private static void split(CloverClashEffects.Fx fx, ClashContacts.Key piece, Vec3 pt) {
      for (int side : new int[]{-1, 1}) {
         CloverClashEffects.Part half = held(piece, fx.c.tick());
         if (half == null) {
            return;
         }

         double yaw = Math.toRadians(half.snap.yaw());
         if (half.snap.source() instanceof CloverHeathSource heath) {
            yaw = Math.toRadians(heath.space().yawDeg());
         }

         half.normal = new Vec3(-0.42 * Math.cos(yaw), 0.906, -0.42 * Math.sin(yaw));
         half.side = side;
         half.at = pt;
         half.life = 9.0;
         half.darkFrom = 1;
         half.fadeFrom = 0.1;
         half.fadeTo = 1.0;
         fx.parts.add(half);
      }
   }

   private static CloverMagnaEffectLayers sub(String art, String ids, String patch, double shift) {
      if (SUBSETS.size() >= 256) {
         SUBSETS.clear();
      }

      return SUBSETS.computeIfAbsent(art + "|" + ids + "|" + patch + "|" + shift, key -> {
         CloverMoveDef atlas = CloverMoveVfxRenderer.def(art);
         if (atlas == null) {
            throw new IllegalStateException("no move " + art);
         } else {
            JsonObject over = JsonParser.parseString("{anchor:'chest',offset:[0,0,0]" + (patch.isEmpty() ? "" : "," + patch) + "}").getAsJsonObject();
            CloverMagnaEffectLayers made = CloverMagnaEffectLayers.make(atlas, id -> id.matches(ids), (layer, id) -> {
               if (shift != 0.0) {
                  CloverMagnaEffectLayers.retime(layer, t -> t - shift);
               }

               layer.remove("anchors");

               for (Entry<String, JsonElement> e : over.entrySet()) {
                  layer.add(e.getKey(), e.getValue().deepCopy());
               }
            });
            if (made.slots().length == 0) {
               throw new IllegalStateException(art + " has no layer " + ids);
            } else {
               return made;
            }
         }
      });
   }

   static void draw(long now, double partial, CloverMagnaEffects.Draw batch) {
      LIVE.values().removeIf(fx -> {
         double age = now - fx.c.tick() + partial;
         if (!(age > fx.life) && !(age < -200.0)) {
            if (fx.c.kind() == SpellContactPayload.Kind.UNION && !fx.landed) {
               second(fx);
            }

            for (CloverClashEffects.Part p : fx.parts) {
               double t = age - p.delay;
               if (!(t < 0.0) && !(t >= p.life)) {
                  p.age = t;
                  CloverActiveCasts.Cast cast = place(fx.c, p, t);
                  if (cast != null) {
                     batch.draw(cast, t);
                  }
               }
            }

            return false;
         } else {
            return true;
         }
      });
   }

   @Nullable
   private static CloverActiveCasts.Cast place(SpellContactPayload c, CloverClashEffects.Part p, double t) {
      if (p.snap != null) {
         Vec3 shift = p.normal == null ? Vec3.ZERO : p.normal.scale(p.side * p.gap());
         CloverActiveCasts.Cast s = p.snap;
         if (s.source() instanceof CloverHeathSource heath) {
            CloverMoveSpace space = heath.space();
            return new CloverActiveCasts.Cast(
               -1, s.move(), p, s.startTick(), space.originX() + shift.x, space.groundY() + shift.y, space.originZ() + shift.z, (float)space.yawDeg()
            );
         } else {
            return new CloverActiveCasts.Cast(-1, s.move(), p, s.startTick(), s.x() + shift.x, s.groundY() + shift.y, s.z() + shift.z, s.yaw());
         }
      } else {
         CloverVfxMove art = CloverMoveVfxRenderer.move(p.art);
         if (art == null) {
            return null;
         } else if (p.onBall) {
            CloverActiveCasts.Cast host = CloverActiveCasts.get(c.a().entity(), c.a().start(), "magna_exploding_fireball");
            if (host != null && host.source() instanceof CloverMagnaProjectileSource ball && ball.ball() != null) {
               p.origin = ball.ball();
               return new CloverActiveCasts.Cast(-1, art, p, c.tick(), host.x(), host.groundY(), host.z(), host.yaw());
            } else {
               return null;
            }
         } else {
            return new CloverActiveCasts.Cast(-1, art, p, c.tick(), p.at.x, p.at.y + p.rise * t, p.at.z, 180.0F);
         }
      }
   }

   private record Chip(String art, String layer, int count, double speed) {
   }

   private static final class Fx {
      final SpellContactPayload c;
      final List<CloverClashEffects.Part> parts = new ArrayList<>();
      double life;
      boolean landed;

      Fx(SpellContactPayload c) {
         this.c = c;
      }
   }

   private record Kit(String burst, @Nullable String body, String flight) {
   }

   private static final class Only implements CloverVfxSource.Sink {
      private final CloverVfxSource.Sink to;
      private final CloverVfxMove move;
      private final Predicate<String> ids;
      private int next;
      private double mix;

      Only(CloverVfxSource.Sink to, CloverVfxMove move, Predicate<String> ids) {
         this.to = to;
         this.move = move;
         this.ids = ids;
      }

      @Override
      public void frameBlend(int next, double amount) {
         this.next = next;
         this.mix = amount;
      }

      @Override
      public void particle(
         int layer,
         double x,
         double y,
         double z,
         int sizePx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         int seed,
         int rot,
         double[] span
      ) {
      }

      @Override
      public void sprite(
         int layer,
         double x,
         double y,
         double z,
         int widthPx,
         int heightPx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         boolean hasSpan,
         double spanX,
         double spanY,
         double spanZ,
         double revealed
      ) {
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
      }

      @Override
      public void model(
         int layer,
         double x,
         double y,
         double z,
         double rotX,
         double rotY,
         double rotZ,
         boolean hasFacing,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double clipTime,
         int frame,
         String palA,
         String palB,
         double mixed,
         int shift,
         double dissolve
      ) {
         double blend = this.mix;
         this.mix = 0.0;
         if (this.ids.test(this.move.layers().get(layer).id())) {
            if (blend > 0.0) {
               this.to.frameBlend(this.next, blend);
            }

            this.to.model(layer, x, y, z, rotX, rotY, rotZ, hasFacing, yaw, pitch, roll, scale, clip, clipTime, frame, palA, palB, mixed, shift, dissolve);
         }
      }
   }

   private static final class Part implements CloverVfxSource, CloverVfxLook, CloverMoveCore.Env {
      String art;
      @Nullable
      CloverMagnaEffectLayers layers;
      Vec3 at = Vec3.ZERO;
      double delay;
      double life = 34.0;
      double rise;
      double k = 1.0;
      double flash;
      double fadeTo;
      double fadeFrom;
      double fadePow = 1.0;
      double age;
      int tint;
      int darkFrom = -1;
      long seed;
      @Nullable
      CloverActiveCasts.Cast snap;
      double snapTick;
      Predicate<String> snapIds = id -> false;
      @Nullable
      Vec3 normal;
      int side;
      boolean onBall;
      double[] origin = new double[3];

      @Override
      public void evaluate(double t, CloverVfxSource.Sink sink) {
         if (this.flash > 0.0 && t < 3.0) {
            sink.screen(0, 0.0, 0.0, 0.0, "wash", this.flash * (1.0 - t / 3.0), 20.0, 70.0, 0.0);
         }

         if (this.snap != null) {
            this.snap.source().evaluate(this.snapTick, new CloverClashEffects.Only(sink, this.snap.move(), this.snapIds));
         } else if (this.layers != null) {
            this.layers.draw(t, this, sink);
         }
      }

      @Override
      public CloverMoveCore.Frame frame(String name, double tick) {
         return new CloverMoveCore.Frame(this.origin, CloverClashEffects.RIGHT, CloverClashEffects.UP, CloverClashEffects.FORWARD);
      }

      @Override
      public long castSeed() {
         return this.seed & 4294967295L;
      }

      @Override
      public double[][] bookRim(double tick) {
         return new double[0][];
      }

      @Override
      public double modelScale(CloverMoveDef.Layer layer, double tick) {
         return this.k;
      }

      @Override
      public int tint() {
         return this.darkFrom >= 0 ? (this.age >= this.darkFrom ? 2 : 0) : this.tint;
      }

      @Override
      public double fade() {
         return this.fadeFrom + (this.fadeTo - this.fadeFrom) * Math.pow(Math.clamp(this.age / this.life, 0.0, 1.0), this.fadePow);
      }

      @Override
      public boolean inAir() {
         return true;
      }

      double gap() {
         return 0.04 + 0.8 * this.age / this.life;
      }

      @Nullable
      @Override
      public float[] cut() {
         if (this.normal == null) {
            return null;
         } else {
            double d = -this.side * this.normal.dot(this.at) - this.gap();
            return new float[]{
               (float)(this.normal.x * this.side), (float)(this.normal.y * this.side), (float)(this.normal.z * this.side), (float)d, 0.0F, 0.0F, 0.0F, -1.0F
            };
         }
      }
   }
}
