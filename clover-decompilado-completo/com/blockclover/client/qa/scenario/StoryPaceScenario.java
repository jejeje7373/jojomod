package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.loot.LootLedger;
import com.blockclover.loot.RewardLoot;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StoryPace;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

public final class StoryPaceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String LAUNDRY = "prelude/apr_ridge_scouts";
   private static final String CHORES = "prelude/may_waybill";
   private static final String M3 = "prelude.m3.done";
   private static final String WASHOUT = "journey.washout_cart.done";
   private static final List<QuestState.Notice> GOT = new CopyOnWriteArrayList<>();
   private static boolean listening;
   private PlayerStats saved;
   private LootLedger savedLoot;
   private long expected;

   @Override
   public String description() {
      return "Story Pace: XP at, behind and ahead of par, taper before a closed hold, optional half share, loot on a side quest's first clear";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static QuestState story(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      if (state == null) {
         throw new IllegalStateException("the story is off in this world");
      } else {
         return state;
      }
   }

   private static long total(ServerPlayer p) {
      PlayerStats st = CloverStats.stats(p);
      return LevelRules.xpTotal(CloverStats.table(), st.level()) + st.xp();
   }

   private static void at(ServerPlayer p, int level, double frac) {
      CloverStats.set(p, CloverStats.stats(p).withProgress(level, Math.round(LevelRules.xpToNext(CloverStats.table(), level) * frac)));
   }

   private static long earn(ServerPlayer p, long amount) {
      long before = total(p);
      CloverStats.earnXp(p, amount);
      return total(p) - before;
   }

   private static boolean got(String kind, String quest) {
      return GOT.stream().anyMatch(n -> n.kind().equals(kind) && (quest.equals(n.quest()) || quest.equals(n.source())));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage", GAME, 1.0F, (mc, log) -> {
         if (!listening) {
            listening = true;
            QuestClientModel.listen(new QuestClientModel.Listener() {
               {
                  Objects.requireNonNull(StoryPaceScenario.this);
               }

               @Override
               public void notice(QuestState.Notice n) {
                  StoryPaceScenario.GOT.add(n);
               }
            });
         }

         GOT.clear();
         server(mc, p -> {
            this.saved = CloverStats.stats(p);
            this.savedLoot = RewardLoot.ledger(p);
            QuestQa.reset(p);
            QuestQa.start(p, "prelude/apr_ridge_scouts");
            p.setData(CloverAttachments.LOOT_LEDGER, LootLedger.NONE);
            CloverStats.setGate(p, 10, false);
            return null;
         });
      });
      s.action(
         "kill_xp_paced",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               story(p).flags.put("prelude.m3.done", true);
               at(p, 4, 0.5);
               long gain = earn(p, 20L);
               HageQa.result(log, "at_par_full", gain == 20L, "paid " + gain + " of 20");
               at(p, 2, 0.0);
               gain = earn(p, 20L);
               HageQa.result(log, "behind_par_catch_up", gain > 20L && gain <= 40L, "paid " + gain + " of 20");
               at(p, 6, 0.0);
               gain = earn(p, 100L);
               HageQa.result(log, "ahead_of_par_nothing", gain == 0L, "paid " + gain + " of 100");
               story(p).flags.remove("prelude.m3.done");
               story(p).flags.put("journey.washout_cart.done", true);
               at(p, 10, 0.3);

               for (int i = 0; i < 100; i++) {
                  earn(p, 360L);
               }

               PlayerStats st = CloverStats.stats(p);
               double level = StoryPace.levelOf(CloverStats.table(), st.level(), st.xp());
               HageQa.result(
                  log,
                  "taper_stops_before_closed_hold",
                  st.level() == 10 && st.xp() < LevelRules.xpToNext(CloverStats.table(), 10) && level > 10.9,
                  st + " level " + level
               );
               story(p).flags.remove("journey.washout_cart.done");
               story(p).flags.put("prelude.m3.done", true);
               at(p, 4, 0.5);
               this.expected = Math.round(
                  Math.round(QuestLoader.data().quest("prelude/apr_ridge_scouts").reward.enemies * LevelRules.enemyXp(CloverStats.table(), 4))
                     * StoryPace.game().settings().optionalShare()
               );
               return null;
            }
         )
      );
      s.waitFor(
         "journal_shows_share_no_placeholder",
         GAME,
         0.0F,
         8.0F,
         mc -> QuestClientModel.view()
            .journal()
            .stream()
            .anyMatch(
               e -> e.quest().equals("prelude/apr_ridge_scouts")
                  && e.rewards().xp() == this.expected
                  && e.rewards().lootTier().isEmpty()
                  && e.rewards().lootSlot().isEmpty()
            )
      );
      s.action(
         "complete_side",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               long before = total(p);
               QuestQa.complete(p, "prelude/apr_ridge_scouts");
               long gain = total(p) - before;
               HageQa.result(log, "optional_half_share", gain == this.expected, "paid " + gain + ", half share " + this.expected);
               LootLedger l = RewardLoot.ledger(p);
               HageQa.result(
                  log,
                  "first_clear_recorded",
                  l.cleared().contains("prelude/apr_ridge_scouts")
                     && l.earned().stream().filter(e -> e.source().equals("prelude/apr_ridge_scouts") && !e.repeat()).count() == 1L,
                  l.toString()
               );
               LootLedger loaded = (LootLedger)LootLedger.CODEC
                  .codec()
                  .parse(JsonOps.INSTANCE, (JsonElement)LootLedger.CODEC.codec().encodeStart(JsonOps.INSTANCE, l).getOrThrow())
                  .getOrThrow();
               HageQa.result(log, "ledger_saved", loaded.equals(l), loaded.toString());
               return null;
            }
         )
      );
      s.waitFor("xp_toast", GAME, 0.0F, 5.0F, mc -> got("xp", "prelude/apr_ridge_scouts"));
      s.capture("reward_toasts", GAME, 5.0F);
      s.action(
         "no_placeholder_toast",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log, "no_placeholder_loot_toast", !got("loot", "prelude/apr_ridge_scouts"), GOT.stream().map(QuestState.Notice::trace).toList().toString()
         )
      );
      s.action("held_back", GAME, 2.0F, (mc, log) -> server(mc, p -> {
         at(p, 6, 0.0);
         long before = total(p);
         QuestQa.complete(p, "prelude/may_waybill");
         long gain = total(p) - before;
         HageQa.result(log, "ahead_reward_held_back", gain == 0L, "paid " + gain);
         HageQa.result(log, "held_back_loot_recorded", RewardLoot.ledger(p).cleared().contains("prelude/may_waybill"), RewardLoot.ledger(p).toString());
         return null;
      }));
      s.waitFor("paced_not_zero_xp", GAME, 0.0F, 5.0F, mc -> got("paced", "prelude/may_waybill"));
      s.action(
         "no_zero_xp",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log,
            "never_plus_zero_xp",
            !got("xp", "prelude/may_waybill") && GOT.stream().noneMatch(n -> n.kind().equals("xp") && n.amount() <= 0L),
            GOT.stream().map(QuestState.Notice::trace).toList().toString()
         )
      );
      s.capture("held_back_toast", GAME, 2.0F);
      s.action("restore", GAME, 0.5F, (mc, log) -> server(mc, p -> {
         QuestQa.reset(p);
         CloverStats.set(p, this.saved);
         p.setData(CloverAttachments.LOOT_LEDGER, this.savedLoot);
         return null;
      }));
      s.done(GAME, 1.0F);
   }
}
