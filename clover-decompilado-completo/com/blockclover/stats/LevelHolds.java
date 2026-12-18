package com.blockclover.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class LevelHolds {
   public static final String PATH = "/blockclover/level_gates.json";
   private static final List<LevelHolds.Hold> HOLDS;

   private LevelHolds() {
   }

   static List<LevelHolds.Hold> parse(JsonObject json) {
      return json.getAsJsonArray("holds")
         .asList()
         .stream()
         .<JsonObject>map(JsonElement::getAsJsonObject)
         .map(
            h -> new LevelHolds.Hold(
               h.get("level").getAsInt(),
               LevelHolds.Kind.valueOf(h.get("kind").getAsString().toUpperCase(Locale.ROOT)),
               h.get("step").getAsString(),
               h.get("quest").isJsonNull() ? null : h.get("quest").getAsString(),
               h.get("why").getAsString()
            )
         )
         .sorted(Comparator.comparingInt(LevelHolds.Hold::level))
         .toList();
   }

   public static List<LevelHolds.Hold> holds() {
      return HOLDS;
   }

   public static List<Integer> levels(StatsTable data) {
      return Stream.concat(data.xp().stageGateLevels().stream(), HOLDS.stream().map(LevelHolds.Hold::level)).distinct().sorted().toList();
   }

   static boolean isCap(List<LevelHolds.Hold> holds, int level) {
      return holds.stream().anyMatch(h -> h.kind() == LevelHolds.Kind.STORY_CAP && h.level() == level);
   }

   public static boolean closedAt(StatsTable data, int level, Collection<Integer> cleared) {
      return closedAt(data, HOLDS, level, cleared);
   }

   static boolean closedAt(StatsTable data, List<LevelHolds.Hold> holds, int level, Collection<Integer> cleared) {
      return (LevelRules.isStageGate(data, level) || isCap(holds, level)) && !cleared.contains(level);
   }

   public static LevelRules.XpState addXp(StatsTable data, int level, long xp, long amount, Collection<Integer> cleared) {
      return addXp(data, HOLDS, level, xp, amount, cleared);
   }

   static LevelRules.XpState addXp(StatsTable data, List<LevelHolds.Hold> holds, int level, long xp, long amount, Collection<Integer> cleared) {
      LevelRules.XpState next = LevelRules.addXp(data, level, xp, amount, cleared);

      for (LevelHolds.Hold h : holds) {
         if (h.kind() == LevelHolds.Kind.STORY_CAP && !cleared.contains(h.level()) && level <= h.level() && next.level() > h.level()) {
            return new LevelRules.XpState(h.level(), LevelRules.xpToNext(data, h.level()), true);
         }
      }

      return next;
   }

   public static List<Integer> owed(Collection<Integer> cleared, Predicate<String> questDone) {
      return owed(HOLDS, cleared, questDone);
   }

   static List<Integer> owed(List<LevelHolds.Hold> holds, Collection<Integer> cleared, Predicate<String> questDone) {
      return holds.stream().filter(h -> h.quest() != null && !cleared.contains(h.level()) && questDone.test(h.quest())).map(LevelHolds.Hold::level).toList();
   }

   static {
      try {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(LevelHolds.class.getResourceAsStream("/blockclover/level_gates.json"), "/blockclover/level_gates.json"),
               StandardCharsets.UTF_8
            )) {
            HOLDS = parse(JsonParser.parseReader(in).getAsJsonObject());
         }
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public record Hold(int level, LevelHolds.Kind kind, String step, @Nullable String quest, String why) {
   }

   public static enum Kind {
      STAGE_GATE,
      STORY_CAP;
   }
}
