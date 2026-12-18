package com.blockclover.relic.reward;

import com.blockclover.relic.RelicItemIds;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

public final class ScrollRewardRules {
   public static final String RESOURCE = "/data/blockclover/relic/rewards.json";
   @Nullable
   private static ScrollRewardRules.Table table;

   private ScrollRewardRules() {
   }

   public static synchronized ScrollRewardRules.Table table() {
      if (table == null) {
         try (Reader in = new InputStreamReader(
               Objects.requireNonNull(ScrollRewardRules.class.getResourceAsStream("/data/blockclover/relic/rewards.json"), "relic/rewards.json"),
               StandardCharsets.UTF_8
            )) {
            table = parse(in);
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }

      return table;
   }

   public static ScrollRewardRules.Table parse(Reader in) {
      ScrollRewardRules.Table t = (ScrollRewardRules.Table)new Gson().fromJson(in, ScrollRewardRules.Table.class);
      List<String> problems = validate(t);
      if (!problems.isEmpty()) {
         throw new IllegalArgumentException("relic/rewards.json: " + String.join("; ", problems));
      } else {
         return t;
      }
   }

   public static List<String> validate(@Nullable ScrollRewardRules.Table t) {
      List<String> problems = new ArrayList<>();
      if (t != null
         && t.crate() != null
         && t.crate().pool() != null
         && t.event() != null
         && t.event().pool() != null
         && t.event().own() != null
         && t.firstClear() != null
         && t.hideout() != null) {
         ScrollRewardRules.Crate c = t.crate();
         if (!share(c.base()) || !share(c.major())) {
            problems.add("crate.base and crate.major must be in [0, 1]");
         }

         if (c.step() == null || !(c.step() >= 0.0)) {
            problems.add("crate.step must be at least 0");
         }

         if (c.guaranteeAfter() == null || c.guaranteeAfter() < 1) {
            problems.add("crate.guaranteeAfter must be at least 1");
         }

         if (!share(t.event().ownShare())) {
            problems.add("event.ownShare must be in [0, 1]");
         }

         if (t.crate().pool().isEmpty()) {
            problems.add("crate pool is empty");
         }

         if (t.event().pool().isEmpty()) {
            problems.add("event pool is empty");
         }

         Map<String, String> home = new HashMap<>();

         for (String id : t.crate().pool()) {
            claim(home, problems, id, "crate");
         }

         for (String id : t.event().pool()) {
            claim(home, problems, id, "event");
         }

         for (String id : t.event().own().values()) {
            claim(home, problems, id, "own");
         }

         for (String id : t.firstClear().values()) {
            if (id == null || !"own".equals(home.get(id))) {
               problems.add("first-clear scroll " + id + " is not an event's own scroll");
            }
         }

         for (Entry<String, List<String>> e : t.hideout().entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
               for (String idx : e.getValue()) {
                  claim(home, problems, idx, "hideout:" + e.getKey());
               }
            } else {
               problems.add("hideout " + e.getKey() + " has no scrolls");
            }
         }

         if (t.secret() != null) {
            for (Entry<String, ScrollRewardRules.SecretChest> ex : t.secret().entrySet()) {
               ScrollRewardRules.SecretChest sc = ex.getValue();
               if (ex.getKey() == null || ex.getKey().isBlank()) {
                  problems.add("secret chest has blank place id");
               } else if (sc == null || sc.pool() == null || sc.pool().isBlank() || sc.major() == null) {
                  problems.add("secret chest " + ex.getKey() + " needs pool and major");
               }
            }
         }

         return problems;
      } else {
         problems.add("missing section (crate.pool, event.pool, event.own, firstClear, hideout)");
         return problems;
      }
   }

   private static boolean share(@Nullable Double v) {
      return v != null && v >= 0.0 && v <= 1.0;
   }

   private static void claim(Map<String, String> home, List<String> problems, @Nullable String id, String pool) {
      if (id == null || id.isBlank()) {
         problems.add("missing scroll id in " + pool);
      } else if (RelicItemIds.PLACEHOLDER_SCROLLS.contains(id)) {
         problems.add("placeholder scroll " + id + " may not be in " + pool);
      } else {
         String was = home.putIfAbsent(id, pool);
         if (was != null && !was.equals(pool)) {
            problems.add(id + " is in both " + was + " and " + pool);
         } else if (was != null) {
            problems.add("duplicate " + id + " in " + pool);
         }
      }
   }

   public static double crateChance(ScrollRewardRules.Table t, int misses, boolean major) {
      int m = Math.max(0, misses);
      return m >= t.crate().guaranteeAfter() - 1 ? 1.0 : Math.min(1.0, major ? t.crate().major() : t.crate().base() + t.crate().step() * m);
   }

   public static ScrollRewardRules.CrateOutcome rollCrate(ScrollRewardRules.Table t, int misses, boolean major, Map<String, Integer> owned, RandomGenerator rng) {
      return rng.nextDouble() < crateChance(t, misses, major)
         ? new ScrollRewardRules.CrateOutcome(draw(t.crate().pool(), owned, rng), 0)
         : new ScrollRewardRules.CrateOutcome(null, Math.max(0, misses) + 1);
   }

   public static String rollEvent(ScrollRewardRules.Table t, String eventKind, Map<String, Integer> owned, RandomGenerator rng) {
      String own = t.event().own().get(eventKind);
      return own != null && rng.nextDouble() < t.event().ownShare() ? own : draw(t.event().pool(), owned, rng);
   }

   @Nullable
   public static String firstClear(ScrollRewardRules.Table t, String encounterId) {
      return t.firstClear().get(encounterId);
   }

   @Nullable
   public static String rollHideout(ScrollRewardRules.Table t, String hideoutId, Map<String, Integer> owned, RandomGenerator rng) {
      List<String> pool = t.hideout().get(hideoutId);
      return pool == null ? null : draw(pool, owned, rng);
   }

   @Nullable
   public static ScrollRewardRules.SecretChest secret(ScrollRewardRules.Table t, String placeId) {
      return t.secretChests().get(placeId);
   }

   static String draw(List<String> pool, Map<String, Integer> owned, RandomGenerator rng) {
      double total = 0.0;
      double[] weights = new double[pool.size()];

      for (int i = 0; i < weights.length; i++) {
         weights[i] = 1.0 / (1.0 + Math.max(0, owned.getOrDefault(pool.get(i), 0)));
         total += weights[i];
      }

      double r = rng.nextDouble() * total;

      for (int i = 0; i < weights.length; i++) {
         r -= weights[i];
         if (r < 0.0) {
            return pool.get(i);
         }
      }

      return pool.get(pool.size() - 1);
   }

   public record Crate(Double base, Double major, Double step, Integer guaranteeAfter, List<String> pool) {
   }

   public record CrateOutcome(@Nullable String scroll, int nextMisses) {
   }

   public record Event(Double ownShare, List<String> pool, Map<String, String> own) {
   }

   public record SecretChest(String pool, Boolean major) {
   }

   public record Table(
      ScrollRewardRules.Crate crate,
      ScrollRewardRules.Event event,
      Map<String, String> firstClear,
      Map<String, List<String>> hideout,
      @Nullable Map<String, ScrollRewardRules.SecretChest> secret
   ) {
      public Table(ScrollRewardRules.Crate crate, ScrollRewardRules.Event event, Map<String, String> firstClear, Map<String, List<String>> hideout) {
         this(crate, event, firstClear, hideout, Map.of());
      }

      public Map<String, ScrollRewardRules.SecretChest> secretChests() {
         return this.secret == null ? Map.of() : this.secret;
      }
   }
}
