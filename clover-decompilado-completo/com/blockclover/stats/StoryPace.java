package com.blockclover.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class StoryPace {
   public static final String PATH = "/blockclover/level_pace.json";
   private static final StoryPace.Pace GAME;

   private StoryPace() {
   }

   public static StoryPace.Pace game() {
      return GAME;
   }

   public static StoryPace.Pace parse(JsonObject json, List<Integer> holds) {
      JsonObject s = json.getAsJsonObject("settings");
      JsonObject c = s.getAsJsonObject("catchUp");
      StoryPace.Settings settings = new StoryPace.Settings(
         s.get("free").getAsDouble(),
         s.get("span").getAsDouble(),
         s.get("parts").getAsInt(),
         s.get("holdMargin").getAsDouble(),
         new StoryPace.CatchUp(c.get("perLevel").getAsDouble(), c.get("maxMult").getAsDouble()),
         s.get("optionalShare").getAsDouble(),
         s.getAsJsonArray("optionalKinds").asList().stream().<String>map(JsonElement::getAsString).toList(),
         s.get("repeatChance").getAsDouble()
      );
      List<StoryPace.Step> steps = json.getAsJsonArray("steps")
         .asList()
         .stream()
         .<JsonObject>map(JsonElement::getAsJsonObject)
         .map(o -> new StoryPace.Step(text(o, "quest"), text(o, "flag"), o.get("par").getAsDouble()))
         .toList();
      return new StoryPace.Pace(settings, json.get("start").getAsDouble(), steps, List.copyOf(holds));
   }

   @Nullable
   private static String text(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
   }

   public static double levelOf(StatsTable data, int level, long xp) {
      long need = LevelRules.xpToNext(data, level);
      return level + (need != 0L ? (double)Math.min(xp, need) / need : 0.0);
   }

   public static double floorPar(double level) {
      return Math.floor(level * 100.0 + 1.0E-9) / 100.0;
   }

   public static StoryPace.Position paceAt(List<StoryPace.Step> steps, double start, Predicate<StoryPace.Step> done) {
      int i = -1;

      for (int k = 0; k < steps.size(); k++) {
         if (done.test(steps.get(k))) {
            i = k;
         }
      }

      double parLast = i >= 0 ? steps.get(i).par() : start;
      return new StoryPace.Position(parLast, i + 1 < steps.size() ? steps.get(i + 1).par() : parLast);
   }

   @Nullable
   public static Integer hold(StatsTable data, List<Integer> caps, int level, Collection<Integer> open) {
      return Stream.concat(data.xp().stageGateLevels().stream(), caps.stream()).sorted().filter(h -> !open.contains(h) && h >= level).findFirst().orElse(null);
   }

   public static long pace(
      StoryPace.Settings s, StatsTable data, int level, long xp, long amount, StoryPace.Position at, @Nullable Integer hold, StoryPace.Adder add
   ) {
      if (amount <= 0L) {
         return 0L;
      } else {
         double ceiling = Math.min(at.parNext() + s.free() + s.span(), hold != null ? hold + 1 - s.holdMargin() : Double.POSITIVE_INFINITY);
         double part = (double)amount / s.parts();
         int qLevel = level;
         long qXp = xp;
         double paid = 0.0;

         for (int i = 0; i < s.parts(); i++) {
            double L = levelOf(data, qLevel, qXp);
            double pay = L < at.parLast()
               ? part * Math.min(s.catchUp().maxMult(), 1.0 + (at.parLast() - L) * s.catchUp().perLevel())
               : part * Math.max(0.0, Math.min(1.0, (ceiling - L) / s.span()));
            paid += pay;
            LevelRules.XpState q = add.add(qLevel, qXp, Math.round(pay));
            qLevel = q.level();
            qXp = q.xp();
         }

         return Math.round(paid);
      }
   }

   public static long share(StoryPace.Settings s, @Nullable String kind, long amount) {
      return kind != null && s.optionalKinds().contains(kind) ? Math.round(amount * s.optionalShare()) : amount;
   }

   static {
      try {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(StoryPace.class.getResourceAsStream("/blockclover/level_pace.json"), "/blockclover/level_pace.json"),
               StandardCharsets.UTF_8
            )) {
            JsonObject json = JsonParser.parseReader(in).getAsJsonObject();
            GAME = parse(json, LevelHolds.holds().stream().filter(h -> h.kind() == LevelHolds.Kind.STORY_CAP).map(LevelHolds.Hold::level).toList());
         }
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   @FunctionalInterface
   public interface Adder {
      LevelRules.XpState add(int var1, long var2, long var4);
   }

   public record CatchUp(double perLevel, double maxMult) {
   }

   public record Pace(StoryPace.Settings settings, double start, List<StoryPace.Step> steps, List<Integer> holds) {
   }

   public record Position(double parLast, double parNext) {
   }

   public record Settings(
      double free, double span, int parts, double holdMargin, StoryPace.CatchUp catchUp, double optionalShare, List<String> optionalKinds, double repeatChance
   ) {
   }

   public record Step(@Nullable String quest, @Nullable String flag, double par) {
   }
}
