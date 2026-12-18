package com.blockclover.relic.reward;

import com.blockclover.relic.RelicItemIds;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

public final class ScrollRewardPools {
   private ScrollRewardPools() {
   }

   public static ScrollRewardRules.Table inGame(ScrollRewardRules.Table t, Predicate<String> spellInGame) {
      Predicate<String> inGame = spellInGame.and(id -> !RelicItemIds.PLACEHOLDER_SCROLLS.contains(id));
      ScrollRewardRules.Crate c = t.crate();
      ScrollRewardRules.Event e = t.event();
      Map<String, List<String>> hideout = new LinkedHashMap<>();
      t.hideout().forEach((id, pool) -> hideout.put(id, keep((List<String>)pool, inGame)));
      return new ScrollRewardRules.Table(
         new ScrollRewardRules.Crate(c.base(), c.major(), c.step(), c.guaranteeAfter(), keep(c.pool(), inGame)),
         new ScrollRewardRules.Event(e.ownShare(), keep(e.pool(), inGame), keep(e.own(), inGame)),
         keep(t.firstClear(), inGame),
         hideout,
         t.secret()
      );
   }

   public static ScrollRewardRules.CrateOutcome rollCrate(
      ScrollRewardRules.Table filtered, int misses, boolean major, Map<String, Integer> owned, RandomGenerator rng
   ) {
      return filtered.crate().pool().isEmpty()
         ? new ScrollRewardRules.CrateOutcome(null, Math.max(0, misses))
         : ScrollRewardRules.rollCrate(filtered, misses, major, owned, rng);
   }

   @Nullable
   public static String rollEvent(ScrollRewardRules.Table filtered, String eventKind, Map<String, Integer> owned, RandomGenerator rng) {
      String own = filtered.event().own().get(eventKind);
      return filtered.event().pool().isEmpty() ? own : ScrollRewardRules.rollEvent(filtered, eventKind, owned, rng);
   }

   public static List<String> sourceMismatches(ScrollRewardRules.Table t, Map<String, List<String>> sources) {
      List<String> out = new ArrayList<>();
      sources.forEach(
         (id, tags) -> {
            for (String tag : tags) {
               boolean var10000;
               label82: {
                  label81: {
                     int colon = tag.indexOf(58);
                     String kind = colon < 0 ? tag : tag.substring(0, colon);
                     String what = colon < 0 ? "" : tag.substring(colon + 1);
                     if (!RelicItemIds.PLACEHOLDER_SCROLLS.contains(id)) {
                        switch (kind) {
                           case "crate":
                              if ("mission".equals(what) && t.crate().pool().contains(id)) {
                                 break label81;
                              }
                              break;
                           case "event":
                              if (t.event().pool().contains(id) || id.equals(t.event().own().get(what)) || id.equals(t.firstClear().get(what))) {
                                 break label81;
                              }
                              break;
                           case "hideout":
                              if (t.hideout().getOrDefault(what, List.of()).contains(id)) {
                                 break label81;
                              }
                              break;
                           case "secret":
                              if (t.crate().pool().contains(id)) {
                                 break label81;
                              }
                              break;
                           default:
                              break label81;
                        }
                     }

                     var10000 = false;
                     break label82;
                  }

                  var10000 = true;
               }

               boolean listed = var10000;
               if (!listed) {
                  out.add(id + " lists source " + tag + " but rewards.json does not award it there");
               }
            }

            if (t.crate().pool().contains(id) && !tags.contains("crate:mission")) {
               out.add(id + " is in the crate pool but lacks source crate:mission");
            }

            if (t.event().pool().contains(id) && tags.stream().noneMatch(s -> s.startsWith("event:"))) {
               out.add(id + " is in the event pool but lists no event: source");
            }

            t.event()
               .own()
               .forEach(
                  (kindx, own) -> {
                     if (own.equals(id)) {
                        boolean ok = tags.contains("event:" + kindx)
                           || t.firstClear().entrySet().stream().anyMatch(fc -> fc.getValue().equals(id) && tags.contains("event:" + fc.getKey()));
                        if (!ok) {
                           out.add(id + " is " + kindx + "'s own scroll but lacks source event:" + kindx);
                        }
                     }
                  }
               );
            t.hideout().forEach((hideout, pool) -> {
               if (pool.contains(id) && !tags.contains("hideout:" + hideout)) {
                  out.add(id + " drops in " + hideout + " but lacks source hideout:" + hideout);
               }
            });
         }
      );
      return out;
   }

   private static List<String> keep(List<String> pool, Predicate<String> inGame) {
      return pool.stream().filter(inGame).toList();
   }

   private static Map<String, String> keep(Map<String, String> byKey, Predicate<String> inGame) {
      Map<String, String> out = new LinkedHashMap<>();
      byKey.forEach((k, id) -> {
         if (inGame.test(id)) {
            out.put(k, id);
         }
      });
      return out;
   }
}
