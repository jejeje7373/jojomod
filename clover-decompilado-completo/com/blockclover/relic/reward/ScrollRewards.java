package com.blockclover.relic.reward;

import com.blockclover.BlockClover;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.DynamicEncounterSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicItemIds;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicSpells;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.ScrollDef;
import com.blockclover.trade.TradeService;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ScrollRewards {
   static final int RETRY = 40;
   private static final long EVENT_SALT = 25930959098544110L;

   private ScrollRewards() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            firstClears(p);
            flush(p);
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.getEntity() instanceof ServerPlayer p
                  && (p.tickCount + p.getId()) % 40 == 0
                  && p.hasData(CloverAttachments.SCROLL_REWARDS)
                  && !state(p).pending().isEmpty()) {
                  flush(p);
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(e -> {
         if (RelicSwitch.on(e.getServer())) {
            checkSources();
         }
      });
   }

   @Nullable
   public static String crate(ServerPlayer p, String pool, String quest) {
      if (!RelicSwitch.on(p.level().getServer())) {
         return null;
      } else {
         LootRules.Quest q = LootRules.findQuest(LootRules.data(), quest);
         boolean major = "major".equals(pool) || q != null && q.main();
         return rollCrateFor(p, pool, major, quest);
      }
   }

   @Nullable
   public static ScrollRewards.SecretRoll secretChest(ServerPlayer p, String placeId) {
      if (RelicSwitch.on(p.level().getServer()) && !TradeService.isCommitting(p.getUUID())) {
         ScrollRewardRules.SecretChest cfg = ScrollRewardRules.secret(ScrollRewardRules.table(), placeId);
         if (cfg == null) {
            return null;
         } else {
            String source = "secret:" + placeId;
            List<RoadTrinkets.Owned> pieces = TrinketLoot.openSecret(p, cfg.pool(), source);
            if (pieces.isEmpty()) {
               return null;
            } else {
               String scroll = rollCrateFor(p, cfg.pool(), cfg.major(), source);
               return new ScrollRewards.SecretRoll(cfg.pool(), source, pieces, scroll, reveal(p, scroll));
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static String rollCrateFor(ServerPlayer p, String pool, boolean major, String source) {
      ScrollRewardState s = state(p);
      ScrollRewardRules.CrateOutcome out = ScrollRewardPools.rollCrate(
         inGame(), s.crateMisses(), major, s.owned(RelicService.get(p).counts()), new SplittableRandom(p.getRandom().nextLong())
      );
      ScrollRewardState next = s.withMisses(out.nextMisses());
      if (out.scroll() != null) {
         next = next.plusPending(out.scroll());
      }

      if (next.equals(s)) {
         return null;
      } else {
         set(p, next);
         BlockClover.LOGGER
            .info(
               "Scrolls: {} crate for {} ({}{}): {}, pity {} -> {}",
               new Object[]{
                  p.getPlainTextName(),
                  source,
                  pool,
                  major ? ", major" : "",
                  out.scroll() == null ? "no scroll" : out.scroll(),
                  s.crateMisses(),
                  out.nextMisses()
               }
            );
         flush(p);
         return out.scroll();
      }
   }

   @Nullable
   public static String event(ServerPlayer p, String eventKind, long mailboxSeed) {
      if (!RelicSwitch.on(p.level().getServer())) {
         return null;
      } else {
         ScrollRewardState s = state(p);
         String scroll = ScrollRewardPools.rollEvent(
            inGame(), eventKind, s.owned(RelicService.get(p).counts()), new SplittableRandom(mailboxSeed ^ 25930959098544110L)
         );
         if (scroll == null) {
            BlockClover.LOGGER.info("Scrolls: {} event crate for {}: no scroll spell in the game yet", p.getPlainTextName(), eventKind);
            return null;
         } else {
            set(p, s.plusPending(scroll));
            BlockClover.LOGGER.info("Scrolls: {} event crate for {}: {}", new Object[]{p.getPlainTextName(), eventKind, scroll});
            flush(p);
            return scroll;
         }
      }
   }

   public static void firstClears(ServerPlayer p) {
      if (RelicSwitch.on(p.level().getServer())) {
         Map<String, String> pays = inGame().firstClear();
         if (!pays.isEmpty()) {
            Set<String> flags = DynamicEncounterSave.get(p).flags();
            ScrollRewardState s = state(p);
            ScrollRewardState next = s;

            for (Entry<String, String> e : pays.entrySet()) {
               if (flags.contains(DynamicEncounterRules.doneFlag(e.getKey())) && !s.firstClears().contains(e.getKey())) {
                  next = next.cleared(e.getKey()).plusPending(e.getValue());
                  BlockClover.LOGGER.info("Scrolls: {} first clear of {}: {}", new Object[]{p.getPlainTextName(), e.getKey(), e.getValue()});
               }
            }

            if (next != s) {
               set(p, next);
               flush(p);
            }
         }
      }
   }

   public static List<LootRevealPayload.Scroll> reveal(ServerPlayer p, @Nullable String scroll) {
      return scroll == null ? List.of() : List.of(new LootRevealPayload.Scroll(scroll, state(p).pending().contains(scroll)));
   }

   private static void flush(ServerPlayer p) {
      ScrollRewardState s = state(p);
      if (!s.pending().isEmpty() && RelicSwitch.on(p.level().getServer()) && p.isAlive() && !TradeService.isCommitting(p.getUUID())) {
         RelicState stored = RelicService.get(p);
         Map<String, Integer> ready = s.pendingCounts();
         ready.entrySet().removeIf(e -> !isInGame(e.getKey()) || e.getValue() > Integer.MAX_VALUE - stored.count(e.getKey()));
         if (!ready.isEmpty() && RelicService.grant(p, ready)) {
            set(p, s.delivered(ready.keySet()));
         }
      }
   }

   public static ScrollRewardRules.Table inGame() {
      return ScrollRewardPools.inGame(ScrollRewardRules.table(), ScrollRewards::isInGame);
   }

   public static boolean isInGame(String scrollId) {
      if (RelicItemIds.PLACEHOLDER_SCROLLS.contains(scrollId)) {
         return false;
      } else {
         RelicDefs defs = RelicData.defs();
         ScrollDef def = defs == null ? null : defs.scrolls().get(scrollId);
         return def != null && CloverGrimoires.move(def.move()) != null && RelicSpells.get(def.move()) != null;
      }
   }

   public static List<String> hideoutPool(String hideoutId) {
      return inGame().hideout().getOrDefault(hideoutId, List.of());
   }

   public static List<String> rewardPool(RelicDefs defs, RelicRun run) {
      return run.kind() == RelicRun.Kind.HIDEOUT
         ? hideoutPool(run.dungeonId())
         : defs.pool(run.dungeonId()).stream().filter(id -> !defs.scrolls().containsKey(id) || isInGame(id)).toList();
   }

   public static List<String> inGameIds() {
      ScrollRewardRules.Table t = ScrollRewardRules.table();
      List<String> hideouts = t.hideout().values().stream().flatMap(Collection::stream).toList();
      return Stream.of(t.crate().pool(), t.event().pool(), List.copyOf(t.event().own().values()), List.copyOf(t.firstClear().values()), hideouts)
         .flatMap(Collection::stream)
         .distinct()
         .filter(ScrollRewards::isInGame)
         .toList();
   }

   public static int inGameCount() {
      return inGameIds().size();
   }

   static void checkSources() {
      RelicDefs defs = RelicData.defs();
      if (defs != null) {
         Map<String, List<String>> sources = new LinkedHashMap<>();
         defs.scrolls().forEach((id, def) -> sources.put(id, def.source()));

         for (String problem : ScrollRewardPools.sourceMismatches(ScrollRewardRules.table(), sources)) {
            BlockClover.LOGGER.warn("Scrolls: relic/rewards.json vs scroll source: {}", problem);
         }

         List<String> live = inGameIds();
         BlockClover.LOGGER.info("Scrolls: {} of the reward table's scrolls can drop now: {}", live.size(), live);
      }
   }

   public static ScrollRewardState state(ServerPlayer p) {
      return (ScrollRewardState)p.getData(CloverAttachments.SCROLL_REWARDS);
   }

   public static void set(ServerPlayer p, ScrollRewardState s) {
      p.setData(CloverAttachments.SCROLL_REWARDS, s);
   }

   public record SecretRoll(String pool, String source, List<RoadTrinkets.Owned> pieces, @Nullable String scroll, List<LootRevealPayload.Scroll> reveal) {
   }
}
