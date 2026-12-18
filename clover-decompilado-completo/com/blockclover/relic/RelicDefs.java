package com.blockclover.relic;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public record RelicDefs(Map<String, TomeDef> tomes, Map<String, ScrollDef> scrolls, RelicRulesData rules) {
   private static final Pattern SNAKE = Pattern.compile("[a-z0-9]+(_[a-z0-9]+)*");

   public static RelicDefs load(Map<String, String> tomeFiles, Map<String, String> scrollFiles, @Nullable String rulesJson) {
      return load(tomeFiles, scrollFiles, rulesJson, RelicData::moveBeats);
   }

   public static RelicDefs load(
      Map<String, String> tomeFiles, Map<String, String> scrollFiles, @Nullable String rulesJson, Function<String, RelicCodecs.CastBeats> moveBeats
   ) {
      RelicDefs.LoadResult res = loadLenient(tomeFiles, scrollFiles, rulesJson, moveBeats);
      if (!res.errors().isEmpty()) {
         throw new IllegalArgumentException(String.join("; ", res.errors()));
      } else {
         return res.defs();
      }
   }

   public static RelicDefs.LoadResult loadLenient(
      Map<String, String> tomeFiles, Map<String, String> scrollFiles, @Nullable String rulesJson, Function<String, RelicCodecs.CastBeats> moveBeats
   ) {
      if (rulesJson == null) {
         throw new IllegalArgumentException("relic/rules.json is missing");
      } else {
         RelicRulesData rules = parse(RelicRulesData.CODEC, rulesJson, "rules");
         List<String> badRules = problems(rules);
         if (!badRules.isEmpty()) {
            throw new IllegalArgumentException("relic/rules: " + String.join("; ", badRules));
         } else {
            LinkedHashMap<String, TomeDef> tomes = new LinkedHashMap<>();
            LinkedHashMap<String, ScrollDef> scrolls = new LinkedHashMap<>();
            HashMap<String, String> moves = new HashMap<>();
            ArrayList<String> errors = new ArrayList<>();
            tomeFiles.forEach((file, json) -> {
               try {
                  TomeDef parsed = parse(TomeDef.CODEC, json, file);
                  RelicCodecs.CastBeats fromMove = moveBeats.apply(parsed.move());
                  TomeDef effective = fromMove != null ? parsed.withCast(fromMove) : parsed;
                  List<String> p = problems(effective, fromMove != null);
                  if (checkOne(file, effective.id(), effective.move(), p, moves, errors)) {
                     tomes.put(file, effective);
                  }
               } catch (RuntimeException var10) {
                  errors.add(var10.getMessage() != null ? var10.getMessage() : "relic/" + file + ": " + var10);
               }
            });
            scrollFiles.forEach((file, json) -> {
               try {
                  ScrollDef parsed = parse(ScrollDef.CODEC, json, file);
                  RelicCodecs.CastBeats fromMove = moveBeats.apply(parsed.move());
                  ScrollDef effective = fromMove != null ? parsed.withCast(fromMove) : parsed;
                  List<String> p = problems(effective, fromMove != null);
                  if (checkOne(file, effective.id(), effective.move(), p, moves, errors)) {
                     scrolls.put(file, effective);
                  }
               } catch (RuntimeException var10) {
                  errors.add(var10.getMessage() != null ? var10.getMessage() : "relic/" + file + ": " + var10);
               }
            });
            return new RelicDefs.LoadResult(new RelicDefs(Map.copyOf(tomes), Map.copyOf(scrolls), rules), List.copyOf(errors));
         }
      }
   }

   public static <T> T parse(Codec<T> codec, String json, String file) {
      return (T)codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(e -> new IllegalArgumentException("relic/" + file + ": " + e));
   }

   private static boolean checkOne(String file, String id, String move, List<String> problems, Map<String, String> moves, List<String> errors) {
      if (!id.equals(file)) {
         problems.add("id " + id + " does not match the file name " + file);
      }

      String other = moves.get(move);
      if (other != null) {
         problems.add("move " + move + " is already used by " + other);
      }

      if (!problems.isEmpty()) {
         errors.add("relic/" + file + ": " + String.join("; ", problems));
         return false;
      } else {
         moves.put(move, id);
         return true;
      }
   }

   static List<String> problems(TomeDef d, boolean fromMove) {
      List<String> p = common(d.id(), "tome_", d.move(), d.cast(), fromMove);
      if (d.tier() < 1 || d.tier() > d.maxTier()) {
         p.add("tier " + d.tier() + " outside 1.." + d.maxTier());
      }

      if (d.cooldownTicks() < 0) {
         p.add("negative cooldownTicks");
      }

      return p;
   }

   static List<String> problems(ScrollDef d, boolean fromMove) {
      List<String> p = common(d.id(), "scroll_", d.move(), d.cast(), fromMove);
      if (d.tier() < 1 || d.tier() > 1) {
         p.add("tier " + d.tier() + " outside 1..1");
      }

      return p;
   }

   static List<String> problems(RelicRulesData r) {
      ArrayList<String> p = new ArrayList<>();
      if (r.pickOfferCount() < 1 || r.pickOfferCount() > 3) {
         p.add("pickOfferCount " + r.pickOfferCount() + " outside 1..3");
      }

      if (r.scrollStack() < 1 || r.scrollStack() > 99) {
         p.add("scrollStack " + r.scrollStack() + " outside 1..99");
      }

      if (r.scrollSlotCooldownTicks() < 0) {
         p.add("negative scrollSlotCooldownTicks");
      }

      if (r.relogGraceSeconds() < 0) {
         p.add("negative relogGraceSeconds");
      }

      for (RelicRun.Kind kind : RelicRun.Kind.values()) {
         RelicRulesData.Lockouts l = r.lockouts(kind);
         if (l.winLockoutMinutes() < 0 || l.deathLockoutMinutes() < 0) {
            p.add("negative lockout minutes for " + kind);
         }
      }

      return p;
   }

   private static List<String> common(String id, String prefix, String move, RelicCodecs.CastBeats cast, boolean fromMove) {
      ArrayList<String> p = new ArrayList<>();
      if (!snake(id) || !id.startsWith(prefix)) {
         p.add("id " + id + " is not " + prefix + "<snake_case>");
      }

      if (!snake(move)) {
         p.add("move " + move + " is not snake_case");
      }

      if (cast.equals(RelicCodecs.CastBeats.MISSING)) {
         p.add("missing cast beats (no move " + move + " and no cast field in json)");
      } else if (!cast.ordered()) {
         p.add((fromMove ? "move " + move + " " : "") + "beats out of order (0 <= commit <= release < end): " + cast);
      }

      return p;
   }

   public static boolean snake(String id) {
      return id != null && id.length() <= 64 && SNAKE.matcher(id).matches();
   }

   @Nullable
   public Boolean npcFlag(String moveId) {
      for (TomeDef t : this.tomes.values()) {
         if (t.move().equals(moveId)) {
            return t.npc();
         }
      }

      for (ScrollDef s : this.scrolls.values()) {
         if (s.move().equals(moveId)) {
            return s.npc();
         }
      }

      return null;
   }

   @Nullable
   public RelicDefs.ByMove byMove(String moveId) {
      for (TomeDef t : this.tomes.values()) {
         if (t.move().equals(moveId)) {
            return new RelicDefs.ByMove(t.id(), Slot.TOME, t.interruptible());
         }
      }

      for (ScrollDef s : this.scrolls.values()) {
         if (s.move().equals(moveId)) {
            return new RelicDefs.ByMove(s.id(), Slot.SCROLL, TomeDef.Interruptible.BEFORE_RELEASE);
         }
      }

      return null;
   }

   public List<String> beatProblems(Function<String, RelicCodecs.CastBeats> moveBeats) {
      ArrayList<String> out = new ArrayList<>();
      this.tomes.values().forEach(t -> beats(t.id(), t.move(), t.cast(), moveBeats, out));
      this.scrolls.values().forEach(s -> beats(s.id(), s.move(), s.cast(), moveBeats, out));
      return out;
   }

   private static void beats(String id, String move, RelicCodecs.CastBeats cast, Function<String, RelicCodecs.CastBeats> moveBeats, List<String> out) {
      RelicCodecs.CastBeats real = moveBeats.apply(move);
      if (real != null && !real.equals(cast)) {
         out.add("relic/" + id + ": cast " + cast + " differs from move " + move + " " + real);
      }
   }

   public List<String> pool(String dungeonId) {
      ArrayList<String> out = new ArrayList<>();
      List<String> tags = List.of("dungeon:" + dungeonId, "hideout:" + dungeonId);
      this.tomes.values().stream().filter(t -> t.source().stream().anyMatch(tags::contains)).map(TomeDef::id).sorted().forEach(out::add);
      this.scrolls
         .values()
         .stream()
         .filter(s -> s.source().stream().anyMatch(tags::contains))
         .map(ScrollDef::id)
         .filter(id -> !RelicItemIds.PLACEHOLDER_SCROLLS.contains(id))
         .sorted()
         .forEach(out::add);
      return out;
   }

   public record ByMove(String id, Slot slot, TomeDef.Interruptible interruptible) {
   }

   public record LoadResult(RelicDefs defs, List<String> errors) {
   }
}
