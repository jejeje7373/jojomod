package com.blockclover.combat.ai;

import com.blockclover.combat.CombatTable;
import com.blockclover.combat.TellShape;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.npc.CreatureData;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public record FighterDefs(Map<String, FighterDef> kits, List<String> errors, List<String> warnings, Map<String, List<FighterDef.Option>> magic) {
   public static final String RESOURCE = "/blockclover/fighters.json";
   public static final String RELIC_RESOURCE = "/blockclover/relic/fighters_hideouts.json";
   private static final Set<String> USES = Set.of("ATTACK", "OPENER", "FOLLOW_UP", "COUNTER", "ESCAPE", "PUNISH", "SUPPORT");

   public static FighterDefs get() {
      return FighterDefs.Holder.ALL;
   }

   @Nullable
   public FighterDef kit(String id) {
      FighterDef own = this.kits.get(id);
      if (own != null) {
         return own;
      } else {
         CombatTable.Kit row = CombatTable.get().kit(id);
         return row != null && row.json().has("fighter") ? this.kits.get(row.json().get("fighter").getAsString()) : null;
      }
   }

   public List<FighterDef.Option> magic(String kitId) {
      return this.magic.getOrDefault(kitId, List.of());
   }

   public static Map<String, String> variants() {
      Map<String, String> out = new LinkedHashMap<>();
      CombatTable.get().kits().forEach((id, row) -> {
         if (row.json().has("fighter")) {
            out.put(id, row.json().get("fighter").getAsString());
         }
      });
      return out;
   }

   private static FighterDefs load() {
      try {
         FighterDefs var2;
         try (InputStream in = FighterDefs.class.getResourceAsStream("/blockclover/fighters.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/fighters.json");
            }

            FighterDefs defs = read(
               CombatTable.mergeKits(
                     JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject(),
                     "/blockclover/relic/fighters_hideouts.json"
                  )
                  .toString()
            );
            defs.errors.forEach(e -> LogUtils.getLogger().error("{}: {}", "/blockclover/fighters.json", e));
            var2 = defs;
         }

         return var2;
      } catch (IOException var5) {
         throw new IllegalStateException("Cannot read /blockclover/fighters.json", var5);
      }
   }

   public static FighterDefs read(String json) {
      Map<String, FighterDef> kits = new LinkedHashMap<>();
      Map<String, List<FighterDef.Option>> magic = new LinkedHashMap<>();
      List<String> errors = new ArrayList<>();
      List<String> warnings = new ArrayList<>();

      try {
         for (Entry<String, JsonElement> e : JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("kits").entrySet()) {
            try {
               FighterDef def = FighterDef.parse(e.getKey(), e.getValue().getAsJsonObject(), errors);
               check(def, errors, warnings);
               kits.put(e.getKey(), def);
               if (e.getValue().getAsJsonObject().has("magicPool") && e.getValue().getAsJsonObject().get("magicPool").getAsBoolean()) {
                  magic.put(e.getKey(), MagicPool.options(def, errors));
               }
            } catch (RuntimeException var8) {
               errors.add(e.getKey() + ": cannot be read: " + var8.getMessage());
            }
         }
      } catch (RuntimeException var9) {
         errors.add("fighters.json: " + var9.getMessage());
      }

      variants().forEach((variant, fighter) -> {
         if (!kits.containsKey(fighter)) {
            errors.add(variant + ": combat_table.json says it fights as '" + fighter + "', which fighters.json does not have");
         } else if (kits.containsKey(variant)) {
            errors.add(variant + ": has its own fighters.json entry and also fights as '" + fighter + "' (combat_table.json); keep one");
         }
      });
      return new FighterDefs(Collections.unmodifiableMap(kits), List.copyOf(errors), List.copyOf(warnings), Map.copyOf(magic));
   }

   private static void check(FighterDef def, List<String> errors, List<String> warnings) {
      CombatTable.Kit kit = CombatTable.get().kit(def.id());
      if (kit == null) {
         String variant = variants().entrySet().stream().filter(e -> e.getValue().equals(def.id())).map(Entry::getKey).findFirst().orElse(null);
         kit = variant == null ? null : CombatTable.get().kit(variant);
      }

      if (kit == null) {
         errors.add(def.id() + ": no row in combat_table.json (nor a variant fighting as it)");
      } else if (kit.num("poise", 0.0) < 0.0) {
         errors.add(def.id() + ": a poise under 0 in combat_table.json");
      }

      bands(def.id(), def.bands(), def.home().leash(), errors, warnings);
      focus(def.id(), def.focus(), errors);

      for (FighterDef.Role r : def.roles().values()) {
         String at = def.id() + " role " + r.name();
         if (!r.bands().isEmpty()) {
            bands(at, r.bands(), def.home().leash(), errors, warnings);
         }

         if (r.focus() != null) {
            focus(at, r.focus(), errors);
         }

         for (String key : r.weights().keySet()) {
            if (def.option(key) == null && !USES.contains(key)) {
               errors.add(at + ": a weight names no option or use '" + key + "'");
            }
         }
      }

      Set<String> ids = new HashSet<>();
      Set<String> chained = new HashSet<>();
      Set<String> begun = new HashSet<>();

      for (FighterDef.Option o : def.options()) {
         if (!ids.add(o.id())) {
            errors.add(def.id() + ": two options called " + o.id());
         }

         for (List<FighterDef.Chain> chain : List.of(o.onHit(), o.onMiss(), o.then())) {
            chain.forEach(c -> chained.add(c.option()));
            chain.stream()
               .filter(c -> c.chance() <= 0.0 || c.chance() > 1.0)
               .forEach(c -> errors.add(def.id() + "." + o.id() + ": the chance of '" + c.option() + "' must be over 0 and at most 1"));
         }

         if (o.kind().equals("ward") && !o.text("burst", "").isEmpty()) {
            chained.add(o.text("burst", ""));
         }
      }

      chained.add(def.breakout());

      for (FighterDef.Phase p : def.phases()) {
         chained.add(p.intro());
         begun.addAll(p.enable());
         unknown(def, p.enable(), ids, "phase " + p.name(), errors);
         unknown(def, p.disable(), ids, "phase " + p.name(), errors);
         unknown(def, p.weights().keySet(), ids, "phase " + p.name(), errors);
      }

      Set<String> links = new HashSet<>(chained);
      links.remove("");
      unknown(def, links, ids, "a chain, breakout or intro", errors);

      for (FighterDef.Answer a : def.answers()) {
         for (String keyx : a.times().keySet()) {
            if (!ids.contains(keyx) && !USES.contains(keyx)) {
               errors.add(def.id() + ": an answer to " + a.habit() + " names no option or use '" + keyx + "'");
            }
         }
      }

      CreatureData clips = def.clips() == null ? null : CreatureData.get(def.clips());
      if (def.clips() != null && clips == null) {
         errors.add(def.id() + ": no creature '" + def.clips() + "'");
      }

      for (FighterDef.Option o : def.options()) {
         String atx = def.id() + "." + o.id();
         if (!Motors.known(o.kind())) {
            errors.add(atx + ": unknown kind '" + o.kind() + "'");
         }

         if (!o.clip().isEmpty() && (clips == null || !clips.length().containsKey(o.clip()))) {
            errors.add(atx + ": no clip '" + o.clip() + "'");
         }

         boolean draft = kit != null && kit.flag("lab");
         if (o.kind().equals("cast") && !draft && !CombatTable.get().moves().containsKey(o.move())) {
            errors.add(atx + ": move '" + o.move() + "' has no row in combat_table.json");
         }

         boolean rush = o.kind().equals("charge") || o.kind().equals("pounce");
         if (rush && (o.shape() == null || o.shape().kind() != TellShape.Kind.LINE || o.shape().length() <= 0.0)) {
            errors.add(atx + ": a " + o.kind() + " needs a line shape");
         }

         if (rush && o.num("speed", 0.4) <= 0.0) {
            errors.add(atx + ": no speed");
         }

         windups(atx, o, errors, warnings);
         if (o.held()) {
            if (o.num("arc", 50.0) <= 0.0 || o.num("arc", 50.0) > 180.0) {
               errors.add(atx + ": a shield's arc is degrees either side of its front, over 0 and at most 180");
            }

            if (o.token() != FighterDef.Token.NONE) {
               errors.add(atx + ": a held shield is a stance, not an attack: no token");
            }
         }

         if (o.kind().equals("ward")) {
            if (!List.of("self", "ally", "any").contains(o.text("at", "self"))) {
               errors.add(atx + ": a ward is put on self, ally or any, not '" + o.text("at", "") + "'");
            }

            if (o.num("absorb", 999.0) <= 0.0 || o.num("ticks", 100.0) <= 0.0) {
               errors.add(atx + ": a ward needs absorb and ticks over 0");
            }
         }

         if (cast0(o)
            && !draft
            && CombatTable.get().moves().containsKey(o.move())
            && CloverGrimoires.move(o.move()) == null
            && !CombatTable.get().thrown().containsKey(o.move())) {
            warnings.add(atx + ": move '" + o.move() + "' is neither a grimoire page nor thrown (combat_table.json moves." + o.move() + ".thrown)");
         }

         boolean linked = chained.contains(o.id());
         if (!(o.min() >= o.max())
            && (!(o.weight() <= 0.0) || linked)
            && (o.use() != FighterDef.Use.FOLLOW_UP || linked)
            && (o.enabled() || begun.contains(o.id()))) {
            if (o.min() > def.home().leash()) {
               warnings.add(atx + ": starts beyond the leash");
            }
         } else {
            errors.add(atx + ": never usable");
         }

         if (o.token() != FighterDef.Token.NONE && o.recovery() <= 0 && !o.kind().equals("cast")) {
            errors.add(atx + ": an attack without recovery");
         }

         boolean cast = o.kind().equals("cast");
         if (o.kind().equals("combo") && (CloverComboDef.get(o.combo()) == null || o.shape() == null)) {
            errors.add(atx + ": needs a combo and a shape");
         }

         if (kit != null && o.token() != FighterDef.Token.NONE && !cast && o.recovery() < kit.num("recovery", 0.0)) {
            errors.add(atx + ": recovers in less than the kit's " + kit.num("recovery", 0.0));
         }

         if (o.token() != FighterDef.Token.NONE && o.windup() < 8 && !cast && !o.kind().equals("close")) {
            warnings.add(atx + ": a windup of " + o.windup() + " ticks is hard to see");
         }

         if ((o.shape() != null && o.shape().show() || o.num("tell", 0.0) > 0.0) && o.token() != FighterDef.Token.TELL) {
            warnings.add(atx + ": shows a tell without a tell token");
         }
      }
   }

   private static boolean cast0(FighterDef.Option o) {
      return o.kind().equals("cast");
   }

   private static void windups(String at, FighterDef.Option o, List<String> errors, List<String> warnings) {
      List<Integer> w = o.windups();
      if (!w.isEmpty()) {
         if (w.stream().anyMatch(t -> t <= 0)) {
            errors.add(at + ": every windups entry must be over 0 ticks");
         }

         if (o.token() != FighterDef.Token.NONE && !cast0(o) && w.stream().anyMatch(t -> t < 8)) {
            warnings.add(at + ": a windup of " + w.stream().mapToInt(Integer::intValue).min().orElse(0) + " ticks is hard to see");
         }

         double hold = o.num("holdAt", -1.0);
         if (hold >= 0.0 && hold > w.stream().mapToInt(Integer::intValue).min().orElse(0)) {
            errors.add(at + ": holdAt " + (int)hold + " comes after the shortest windup");
         }
      }
   }

   private static void focus(String at, FighterDef.Focus f, List<String> errors) {
      if (!List.of("nearest", "ward", "rear").contains(f.on())) {
         errors.add(at + ": focus on nearest, ward or rear, not '" + f.on() + "'");
      }

      if (f.share() <= 0.0 || f.share() > 1.0) {
         errors.add(at + ": a focus share is over 0 and at most 1");
      }
   }

   private static void bands(String id, List<FighterDef.Band> bands, double leash, List<String> errors, List<String> warnings) {
      if (bands.isEmpty()) {
         errors.add(id + ": no bands");
      } else {
         List<FighterDef.Band> sorted = new ArrayList<>(bands);
         sorted.sort(Comparator.comparingDouble(FighterDef.Band::min));
         double to = 0.0;

         for (FighterDef.Band b : sorted) {
            if (b.min() >= b.max() || b.max() <= to) {
               errors.add(id + ": band " + b.name() + " is never reached");
            } else if (b.min() > to + 1.0E-6) {
               errors.add(id + ": no band from " + to + " to " + b.min());
            } else if (b.min() < to - 1.0E-6) {
               warnings.add(id + ": band " + b.name() + " overlaps the one before");
            }

            to = Math.max(to, b.max());
         }

         if (to < leash) {
            warnings.add(id + ": no band beyond " + to);
         }
      }
   }

   private static void unknown(FighterDef def, Iterable<String> named, Set<String> ids, String where, List<String> errors) {
      for (String id : named) {
         if (!ids.contains(id)) {
            errors.add(def.id() + ": " + where + " names no option '" + id + "'");
         }
      }
   }

   private static final class Holder {
      static final FighterDefs ALL = FighterDefs.load();
   }
}
