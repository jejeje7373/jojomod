package com.blockclover.combat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public record CombatTable(
   CombatTable.HitStunRow hitStun,
   CombatTable.ParryRow parry,
   CombatTable.GuardRow guard,
   CombatTable.BreakoutRow breakout,
   CombatTable.BindRow bind,
   double sparFloor,
   double unarmedBonus,
   Map<String, List<CombatTable.ShapeRow>> moves,
   Map<String, Double> manaCosts,
   Map<String, Integer> cooldowns,
   Map<String, CombatTable.Kit> kits,
   PoiseRules.Config poise,
   Map<String, List<CombatTable.SwingRow>> swingRows,
   Map<String, CombatTable.Thrown> thrown,
   Set<String> groundTells,
   double dodgeMana,
   Set<String> closeAim
) {
   public static final String RESOURCE = "/blockclover/combat_table.json";
   public static final String RELIC_RESOURCE = "/blockclover/relic/combat_table_hideouts.json";
   @Nullable
   static volatile CombatTable loaded;

   public static CombatTable get() {
      CombatTable t = loaded;
      if (t == null) {
         try (InputStream in = CombatTable.class.getResourceAsStream("/blockclover/combat_table.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/combat_table.json");
            }

            loaded = t = parse(
               mergeKits(
                  JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject(), "/blockclover/relic/combat_table_hideouts.json"
               )
            );
         } catch (IOException var6) {
            throw new IllegalStateException("Cannot read /blockclover/combat_table.json", var6);
         }
      }

      return t;
   }

   public static JsonObject mergeKits(JsonObject root, String resource) {
      try {
         JsonObject moves;
         try (InputStream in = CombatTable.class.getResourceAsStream(resource)) {
            if (in == null) {
               return root;
            }

            JsonObject side = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject kits = root.getAsJsonObject("kits");
            if (kits != null && side.has("kits")) {
               side.getAsJsonObject("kits").entrySet().forEach(e -> {
                  if (!kits.has((String)e.getKey())) {
                     kits.add((String)e.getKey(), (JsonElement)e.getValue());
                  }
               });
            }

            if (root.has("moves") && side.has("moves")) {
               moves = root.getAsJsonObject("moves");
               side.getAsJsonObject("moves").entrySet().forEach(e -> {
                  if (!moves.has((String)e.getKey())) {
                     moves.add((String)e.getKey(), (JsonElement)e.getValue());
                  }
               });
            }

            moves = root;
         }

         return moves;
      } catch (IOException var8) {
         throw new IllegalStateException("Cannot read " + resource, var8);
      }
   }

   public double mana(String move) {
      return this.manaCosts.getOrDefault(move, 0.0);
   }

   public int cooldown(String move) {
      return this.cooldowns.getOrDefault(move, 0);
   }

   @Nullable
   public CombatTable.Kit kit(String id) {
      return this.kits.get(id);
   }

   public CombatTable.SwingRow swing(String combo, int step) {
      List<CombatTable.SwingRow> rows = this.swingRows.get(combo);
      return rows != null && step >= 0 && step < rows.size() ? rows.get(step) : new CombatTable.SwingRow(-1.0, false);
   }

   static CombatTable parse(JsonObject j) {
      JsonObject s = j.getAsJsonObject("hitStun");
      JsonObject p = j.getAsJsonObject("parry");
      JsonObject g = j.getAsJsonObject("guard");
      JsonObject b = j.getAsJsonObject("breakout");
      JsonObject d = j.getAsJsonObject("bind");
      Map<String, List<CombatTable.ShapeRow>> moves = new LinkedHashMap<>();
      Map<String, Double> mana = new LinkedHashMap<>();
      Map<String, Integer> cooldowns = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("moves").entrySet()) {
         List<CombatTable.ShapeRow> rows = new ArrayList<>();

         for (JsonElement row : e.getValue().getAsJsonObject().getAsJsonArray("shapes")) {
            rows.add(shape(row.getAsJsonObject(), rows.size()));
         }

         moves.put(e.getKey(), List.copyOf(rows));
         mana.put(e.getKey(), num(e.getValue().getAsJsonObject(), "mana", 0.0));
         cooldowns.put(e.getKey(), (int)num(e.getValue().getAsJsonObject(), "cooldown", 0.0));
      }

      Map<String, CombatTable.Thrown> thrown = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("moves").entrySet()) {
         JsonObject m = e.getValue().getAsJsonObject();
         if (m.has("thrown")) {
            JsonObject t = m.getAsJsonObject("thrown");
            thrown.put(e.getKey(), new CombatTable.Thrown((int)num(t, "launch", 10.0), num(t, "speed", 0.8), num(t, "range", 12.0), (int)num(t, "end", 30.0)));
         }
      }

      Map<String, List<CombatTable.SwingRow>> swingRows = new LinkedHashMap<>();
      if (j.has("swings")) {
         for (Entry<String, JsonElement> ex : j.getAsJsonObject("swings").entrySet()) {
            List<CombatTable.SwingRow> rows = new ArrayList<>();

            for (JsonElement step : ex.getValue().getAsJsonObject().getAsJsonArray("steps")) {
               JsonObject o = step.getAsJsonObject();
               rows.add(new CombatTable.SwingRow(num(o, "poise", -1.0), o.has("breaksGuard") && o.get("breaksGuard").getAsBoolean()));
            }

            swingRows.put(ex.getKey(), List.copyOf(rows));
         }
      }

      Map<String, CombatTable.Kit> kits = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("kits").entrySet()) {
         JsonObject k = ex.getValue().getAsJsonObject();
         TreeMap<Integer, CombatTable.Level> levels = new TreeMap<>();

         for (Entry<String, JsonElement> l : k.getAsJsonObject("levels").entrySet()) {
            JsonObject row = l.getValue().getAsJsonObject();
            levels.put(Integer.valueOf(l.getKey()), new CombatTable.Level(num(row, "health", 1.0), num(row, "damage", 1.0), (int)num(row, "reaction", 10.0)));
         }

         kits.put(
            ex.getKey(),
            new CombatTable.Kit(
               ex.getKey(), str(k, "kind", "standard"), str(k, "side", ""), k.has("spar") && k.get("spar").getAsBoolean(), num(k, "moveScale", 1.0), levels, k
            )
         );
      }

      return new CombatTable(
         new CombatTable.HitStunRow(i(s, "default"), i(s, "playerCap"), i(s, "playerGap"), i(s, "mobCap"), i(s, "mobGap")),
         new CombatTable.ParryRow(i(p, "stun"), i(p, "opening"), num(p, "arc", 75.0)),
         new CombatTable.GuardRow(num(g, "damage", 0.25), num(g, "arc", 75.0)),
         new CombatTable.BreakoutRow(i(b, "blows"), i(b, "window"), i(b, "armour")),
         new CombatTable.BindRow(i(d, "maxTicks"), i(d, "pressCut"), i(d, "pressGap"), i(d, "immune")),
         num(j.getAsJsonObject("spar"), "floor", 0.1),
         num(j.getAsJsonObject("unarmed"), "bonus", 0.0),
         Collections.unmodifiableMap(moves),
         Map.copyOf(mana),
         Map.copyOf(cooldowns),
         Collections.unmodifiableMap(kits),
         j.has("poise") ? PoiseRules.Config.parse(j.getAsJsonObject("poise")) : PoiseRules.Config.DEFAULT,
         Map.copyOf(swingRows),
         Collections.unmodifiableMap(thrown),
         groundTells(moves),
         j.has("dodge") ? num(j.getAsJsonObject("dodge"), "mana", 0.0) : 0.0,
         closeAim(j)
      );
   }

   private static Set<String> closeAim(JsonObject j) {
      Set<String> out = new HashSet<>();
      if (j.has("closeAim")) {
         j.getAsJsonArray("closeAim").forEach(id -> out.add(id.getAsString()));
      }

      return Set.copyOf(out);
   }

   public int groundRelease(String move, int launch, int impact, int end) {
      double last = impact;
      Map<String, Double> beats = Map.of("travel", (double)launch, "impact", (double)impact);

      for (CombatTable.ShapeRow row : this.moves.getOrDefault(move, List.of())) {
         double to = CombatRules.time(row.params().has("lingering") ? row.from() : row.to(), beats);
         last = Math.max(Double.isNaN(to) ? last : Math.max(last, to), row.params().has("hold") ? row.params().get("hold").getAsDouble() : 0.0);
      }

      return Math.min(end, Math.max(launch + 3, (int)Math.ceil(last) + 2));
   }

   private static Set<String> groundTells(Map<String, List<CombatTable.ShapeRow>> moves) {
      Set<String> tells = new HashSet<>();
      moves.forEach((move, rows) -> {
         if (rows.stream().anyMatch(row -> row.params().has("tell"))) {
            tells.add(move);
         }
      });
      return Set.copyOf(tells);
   }

   private static CombatTable.ShapeRow shape(JsonObject o, int index) {
      String kind = str(o, "kind", "path");
      double radius = num(o, "radius", 0.3);
      return new CombatTable.ShapeRow(
         kind,
         kind.equals("path") ? "path:" + str(o, "fn", "") : str(o, "at", "target"),
         o.has("params") ? o.getAsJsonObject("params") : new JsonObject(),
         str(o, "from", "travel"),
         str(o, "to", "impact"),
         radius,
         num(o, "slope", 0.0),
         num(o, "flare", 0.0),
         num(o, "base", 0.0),
         num(o, "height", 2.0),
         (int)num(o, "rise", 0.0),
         (int)num(o, "every", 0.0),
         (float)num(o, "damage", 0.0),
         (int)num(o, "stun", 0.0),
         num(o, "knockback", 0.0),
         (int)num(o, "lift", 0.0),
         (int)num(o, "bind", 0.0),
         str(o, "hit", "shape" + index),
         o.has("stops") && o.get("stops").getAsBoolean(),
         num(o, "poise", -1.0),
         o.has("breaksGuard") && o.get("breaksGuard").getAsBoolean()
      );
   }

   private static int i(JsonObject o, String key) {
      return o.get(key).getAsInt();
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   private static String str(JsonObject o, String key, String fallback) {
      return o.has(key) ? o.get(key).getAsString() : fallback;
   }

   public record BindRow(int maxTicks, int pressCut, int pressGap, int immune) {
   }

   public record BreakoutRow(int blows, int window, int armour) {
   }

   public record GuardRow(double damage, double arc) {
   }

   public record HitStunRow(int base, int playerCap, int playerGap, int mobCap, int mobGap) {
   }

   public record Kit(String id, String kind, String side, boolean spar, double moveScale, TreeMap<Integer, CombatTable.Level> levels, JsonObject json) {
      public CombatTable.Level at(int level) {
         Entry<Integer, CombatTable.Level> lo = this.levels.floorEntry(level);
         Entry<Integer, CombatTable.Level> hi = this.levels.ceilingEntry(level);
         if (lo != null && hi != null) {
            double k = lo.getKey().equals(hi.getKey()) ? 0.0 : (double)(level - lo.getKey()) / (hi.getKey() - lo.getKey());
            return lo.getValue().mix(hi.getValue(), k);
         } else {
            Entry<Integer, CombatTable.Level> end = lo != null ? lo : hi;
            double scale = Math.max(0.3, 1.0 + 0.06 * (level - end.getKey()));
            return new CombatTable.Level(end.getValue().health() * scale, end.getValue().damage() * scale, end.getValue().reaction());
         }
      }

      public double num(String key, double fallback) {
         return this.json.has(key) ? this.json.get(key).getAsDouble() : fallback;
      }

      public boolean flag(String key) {
         return this.json.has(key) && this.json.get(key).getAsBoolean();
      }
   }

   public record Level(double health, double damage, int reaction) {
      CombatTable.Level mix(CombatTable.Level o, double k) {
         return new CombatTable.Level(
            this.health + (o.health - this.health) * k,
            this.damage + (o.damage - this.damage) * k,
            (int)Math.round(this.reaction + (o.reaction - this.reaction) * k)
         );
      }
   }

   public record ParryRow(int stun, int opening, double arc) {
   }

   public record ShapeRow(
      String kind,
      String at,
      JsonObject params,
      String from,
      String to,
      double radius,
      double slope,
      double flare,
      double base,
      double height,
      int rise,
      int every,
      float damage,
      int stun,
      double knockback,
      int lift,
      int bind,
      String hit,
      boolean stops,
      double poise,
      boolean breaksGuard
   ) {
   }

   public record SwingRow(double poise, boolean breaksGuard) {
   }

   public record Thrown(int launch, double speed, double range, int end) {
   }
}
