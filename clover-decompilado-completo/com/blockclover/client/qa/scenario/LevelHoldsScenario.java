package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

public final class LevelHoldsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SENDOFF = "prelude/sep_sendoff";
   private PlayerStats saved;
   private boolean sendoffDone;

   @Override
   public String description() {
      return "Level holds: held at 10 until the Send-Off, freed after it, held at the 13 story cap";
   }

   @Override
   public long timeoutSeconds() {
      return 90L;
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

   private static long need(int level) {
      return LevelRules.xpToNext(CloverStats.table(), level);
   }

   private static boolean clientHeldAt(Minecraft mc, int level) {
      PlayerStats c = CloverStats.stats(mc.player);
      return c.level() == level && c.xp() == need(level) && LevelHolds.closedAt(CloverStats.table(), level, c.gatesCleared());
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage", GAME, 1.0F, (mc, log) -> server(mc, p -> {
         this.saved = CloverStats.stats(p);
         this.sendoffDone = QuestRules.isDone(story(p), "prelude/sep_sendoff");
         story(p).flags.remove(QuestRules.doneFlag("prelude/sep_sendoff"));
         CloverStats.setGate(p, 10, false);
         CloverStats.setGate(p, 13, false);
         CloverStats.setLevel(p, 9);
         return null;
      }));
      s.waitFor("staged_synced", GAME, 0.0F, 5.0F, mc -> CloverStats.stats(mc.player).level() == 9);
      s.action("xp_before_sendoff", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         CloverStats.addXp(p, LevelRules.xpTotal(CloverStats.table(), 15));
         CloverStats.openHolds(p, q -> QuestRules.isDone(story(p), q));
         PlayerStats st = CloverStats.stats(p);
         HageQa.result(log, "held_at_10_before_sendoff", st.level() == 10 && st.xp() == need(10) && !st.gateCleared(10), st.toString());
         return null;
      }));
      s.waitFor("client_held_at_10", GAME, 0.0F, 5.0F, mc -> clientHeldAt(mc, 10));
      s.capture("held_at_10", GAME, 0.5F);
      s.action("finish_sendoff", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         story(p).flags.put(QuestRules.doneFlag("prelude/sep_sendoff"), true);
         CloverStats.openHolds(p, q -> QuestRules.isDone(story(p), q));
         PlayerStats st = CloverStats.stats(p);
         HageQa.result(log, "freed_after_sendoff", st.level() == 11 && st.gateCleared(10) && !st.gateCleared(13), st.toString());
         return null;
      }));
      s.waitFor("client_freed", GAME, 0.0F, 5.0F, mc -> CloverStats.stats(mc.player).level() == 11 && CloverStats.stats(mc.player).gateCleared(10));
      s.action(
         "xp_to_cap",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               CloverStats.addXp(p, LevelRules.xpTotal(CloverStats.table(), 18));
               PlayerStats st = CloverStats.stats(p);
               HageQa.result(log, "held_at_13_cap", st.level() == 13 && st.xp() == need(13), st.toString());
               CloverStats.addXp(p, 1000L);
               HageQa.result(log, "overflow_lost_at_cap", CloverStats.stats(p).equals(st), CloverStats.stats(p).toString());
               PlayerStats loaded = (PlayerStats)PlayerStats.CODEC
                  .codec()
                  .parse(JsonOps.INSTANCE, (JsonElement)PlayerStats.CODEC.codec().encodeStart(JsonOps.INSTANCE, st).getOrThrow())
                  .getOrThrow();
               HageQa.result(log, "opened_gate_saved", loaded.gatesCleared().equals(List.of(10)) && loaded.level() == 13, loaded.toString());
               return null;
            }
         )
      );
      s.waitFor("client_held_at_13", GAME, 0.0F, 5.0F, mc -> clientHeldAt(mc, 13));
      s.capture("held_at_13", GAME, 0.5F);
      s.action("restore", GAME, 0.5F, (mc, log) -> server(mc, p -> {
         if (this.sendoffDone) {
            story(p).flags.put(QuestRules.doneFlag("prelude/sep_sendoff"), true);
         } else {
            story(p).flags.remove(QuestRules.doneFlag("prelude/sep_sendoff"));
         }

         CloverStats.set(p, this.saved);
         return null;
      }));
      s.done(GAME, 1.0F);
   }
}
