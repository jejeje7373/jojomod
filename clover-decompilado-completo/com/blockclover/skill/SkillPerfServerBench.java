package com.blockclover.skill;

import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SkillPerfServerBench {
   private static final int PLAYER_COUNT = 20;
   private static final int WARMUP_TICKS = 200;
   private static final int SAMPLE_TICKS = 400;
   private static final int LONG_TICKS = 2000;
   private static final int LOOKUPS_PER_PLAYER_TICK = 5;
   private static final List<String> BOOKS = List.of("magna", "noelle", "yuno", "asta", "mimosa", "sekke", "heath", "lotus", "mars", "luck", "revchi");

   private SkillPerfServerBench() {
   }

   public static Map<String, Object> run(MinecraftServer server) {
      Map<String, Object> report = new LinkedHashMap<>();
      ServerLevel level = server.overworld();
      List<SkillPerfServerBench.BenchPlayer> players = new ArrayList<>(20);
      List<String> moves = new ArrayList<>(20);
      Boolean priorOverride = CloverSkills.runtimeOverride();

      try {
         for (int i = 0; i < 20; i++) {
            String book = BOOKS.get(i % BOOKS.size());
            SkillPerfServerBench.BenchPlayer p = new SkillPerfServerBench.BenchPlayer(level, new GameProfile(UUID.randomUUID(), "SkillPerf" + i));
            p.setPos(i * 2.0, -60.0, i % 4 * 2.0);
            stageFighter(p, book);
            players.add(p);
            CloverGrimoires.Book def = CloverGrimoires.book(book);
            String moveId = def != null && !def.moves().isEmpty()
               ? def.moves().getFirst().id()
               : (def != null && def.mode() != null ? def.mode() : book + "_primary");
            moves.add(moveId);
         }

         CloverSkills.setRuntimeOverride(Boolean.TRUE);

         for (int i = 0; i < 20; i++) {
            String book = BOOKS.get(i % BOOKS.size());
            SkillTreeDef.Tree tree = SkillTrees.get(book);
            if (tree != null && !tree.builds().isEmpty()) {
               CloverSkills.adminApplyPreset((ServerPlayer)players.get(i), book, tree.builds().getFirst().name());
            }
         }

         long baseTick = level.getGameTime() + 100L;
         CloverSkills.setRuntimeOverride(Boolean.FALSE);
         runFightWindow(players, moves, baseTick, 100);
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         runFightWindow(players, moves, baseTick + 100L, 100);
         CloverSkills.setRuntimeOverride(Boolean.FALSE);
         long[] offNanos = runFightWindow(players, moves, baseTick + 200L, 400);
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         long[] onNanos = runFightWindow(players, moves, baseTick + 200L + 400L, 400);
         Map<String, Object> longFight = runLongFight(players, moves, baseTick + 200L + 800L);
         Map<String, Object> offStats = summarize(offNanos);
         Map<String, Object> onStats = summarize(onNanos);
         double deltaAvgMs = round4((Double)onStats.get("avgMs") - (Double)offStats.get("avgMs"));
         double deltaP99Ms = round4((Double)onStats.get("p99Ms") - (Double)offStats.get("p99Ms"));
         report.put("status", "passed");
         report.put("players", 20);
         report.put("lookups_per_player_tick", 5);
         report.put("sample_ticks", 400);
         report.put("trees_off", offStats);
         report.put("trees_on", onStats);
         report.put("delta_avg_ms", deltaAvgMs);
         report.put("delta_p99_ms", deltaP99Ms);
         report.put("long_fight", longFight);
      } catch (Throwable var22) {
         report.put("status", "failed");
         report.put("error", var22.getClass().getSimpleName() + ": " + var22.getMessage());
      } finally {
         CloverSkills.setRuntimeOverride(priorOverride);

         for (SkillPerfServerBench.BenchPlayer p : players) {
            CloverSkills.cleanupAuditPlayer(p);
            Combat.forgetKits(p);
         }

         report.put("post_cleanup_maps", CloverSkills.diagnosticSizes());
      }

      return report;
   }

   private static long[] runFightWindow(List<SkillPerfServerBench.BenchPlayer> players, List<String> moves, long startTick, int ticks) {
      long[] nanos = new long[ticks];
      int n = players.size();
      int[] activeCasts = new int[n];

      for (int step = 0; step < ticks; step++) {
         long tick = startTick + step;
         long t0 = System.nanoTime();

         for (int i = 0; i < n; i++) {
            SkillPerfServerBench.BenchPlayer p = players.get(i);
            SkillPerfServerBench.BenchPlayer opp = players.get((i + 1) % n);
            String moveId = moves.get(i);
            SkillBuild build = SkillBuild.EMPTY;

            for (int q = 0; q < 5; q++) {
               build = CloverSkills.of(p);
            }

            int phase = step + i * 3 & 15;
            if (phase == 0) {
               int cid = CloverSkills.castId(tick + i * 100000L);
               activeCasts[i] = cid;
               CloverSkills.snapshotCast(p, cid, moveId);
               CloverSkills.fireCast(new SkillEvent.Cast(p, build, moveId, cid, p.position(), opp.position(), 12.0, tick));
            } else if (phase == 6) {
               SkillBuild castBuild = CloverSkills.ofCast(p, activeCasts[i]);
               CloverSkills.fireHit(new SkillEvent.Hit(p, castBuild, opp, moveId, activeCasts[i], 8.0, opp.position(), false, tick));
               CloverSkills.fireHitTaken(new SkillEvent.HitTaken(opp, CloverSkills.of(opp), p, moveId, 8.0, false, true, true, opp.position(), tick));
               CloverSkills.cue(p, "perf_hit_" + i % 4, opp, new SkillCue(24, opp.position(), 0.0F, false, Map.of("dmg", "8.0")));
            } else if (phase == 10) {
               CloverSkills.fireDodge(new SkillEvent.Dodge(p, build, opp, true, p.position(), p.position().add(1.0, 0.0, 0.0), tick));
               if (!CloverSkills.onCooldown(p, "perf_cd_" + i)) {
                  CloverSkills.startCooldown(p, "perf_cd_" + i, 60);
               } else {
                  CloverSkills.reduceCooldown(p, "perf_cd_" + i, 5);
               }

               CloverSkills.cuesVisibleTo(p, opp);
            } else if (phase == 14) {
               CloverSkills.endCue(p, "perf_hit_" + i % 4, opp);
               CloverSkills.endCast(p, activeCasts[i]);
            }

            if ((step + i & 3) == 0) {
               CloverSkills.canRespec(p);
            }
         }

         if (tick % 20L == 0L) {
            CloverSkills.pruneCuesNow(tick);
         }

         nanos[step] = System.nanoTime() - t0;
      }

      for (int i = 0; i < n; i++) {
         if (activeCasts[i] != 0) {
            CloverSkills.endCast((ServerPlayer)players.get(i), activeCasts[i]);
         }
      }

      return nanos;
   }

   private static Map<String, Object> runLongFight(List<SkillPerfServerBench.BenchPlayer> players, List<String> moves, long startTick) {
      Map<String, Object> out = new LinkedHashMap<>();
      List<Map<String, Object>> checkpoints = new ArrayList<>();
      long[] allNanos = new long[2000];
      int chunk = 500;
      checkpoints.add(memoryCheckpoint(0));

      for (int offset = 0; offset < 2000; offset += chunk) {
         int len = Math.min(chunk, 2000 - offset);
         long[] slice = runFightWindow(players, moves, startTick + offset, len);
         System.arraycopy(slice, 0, allNanos, offset, len);
         checkpoints.add(memoryCheckpoint(offset + len));
      }

      CloverSkills.pruneCuesNow(startTick + 2000L + 200L);
      out.put("ticks", 2000);
      out.put("tick_latency", summarize(allNanos));
      out.put("checkpoints", checkpoints);
      out.put("maps_after_prune", CloverSkills.diagnosticSizes());
      return out;
   }

   private static Map<String, Object> memoryCheckpoint(int tick) {
      System.gc();
      Runtime rt = Runtime.getRuntime();
      double usedMb = (rt.totalMemory() - rt.freeMemory()) / 1048576.0;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("tick", tick);
      row.put("usedHeapMb", round2(usedMb));
      row.put("maps", CloverSkills.diagnosticSizes());
      return row;
   }

   private static Map<String, Object> summarize(long[] nanos) {
      long[] sorted = Arrays.copyOf(nanos, nanos.length);
      Arrays.sort(sorted);
      long sum = 0L;
      int over1ms = 0;
      int over5ms = 0;

      for (long v : sorted) {
         sum += v;
         if (v > 1000000L) {
            over1ms++;
         }

         if (v > 5000000L) {
            over5ms++;
         }
      }

      int n = sorted.length;
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("ticks", n);
      m.put("avgMs", round4(sum / 1000000.0 / n));
      m.put("medianMs", round4(percentile(sorted, 0.5) / 1000000.0));
      m.put("p95Ms", round4(percentile(sorted, 0.95) / 1000000.0));
      m.put("p99Ms", round4(percentile(sorted, 0.99) / 1000000.0));
      m.put("maxMs", round4(sorted[n - 1] / 1000000.0));
      m.put("ticksOver1ms", over1ms);
      m.put("ticksOver5ms", over5ms);
      return m;
   }

   private static long percentile(long[] sorted, double p) {
      int idx = Math.min(sorted.length - 1, Math.max(0, (int)Math.ceil(p * sorted.length) - 1));
      return sorted[idx];
   }

   private static double round4(double v) {
      return Double.parseDouble(String.format(Locale.ROOT, "%.4f", v));
   }

   private static double round2(double v) {
      return Double.parseDouble(String.format(Locale.ROOT, "%.2f", v));
   }

   private static void stageFighter(ServerPlayer player, String book) {
      QuestState story = new QuestState();
      story.schema = 12;
      story.level = 10;

      for (String quest : SkillTreeRules.MILESTONE_QUESTS.values()) {
         story.flags.put(QuestRules.doneFlag(quest), true);
      }

      for (GrimoirePathRules.Step step : GrimoirePathRules.steps(book)) {
         if (step.quest() != null && !step.quest().isEmpty()) {
            story.flags.put(QuestRules.doneFlag(step.quest()), true);
         }
      }

      player.setData(CloverQuests.QUEST_SAVE, new QuestSave(story.toJson()));
      QuestService.state(player);
      CloverStats.setLevel(player, 10);
      CloverGrimoires.Book def = CloverGrimoires.book(book);
      if (def != null) {
         CloverPlayerGrimoire.acquire(player, def);
      }

      CloverPages.refresh(player);
   }

   private static final class BenchPlayer extends FakePlayer {
      BenchPlayer(ServerLevel level, GameProfile profile) {
         super(level, profile);
      }

      public boolean canHarmPlayer(Player other) {
         PlayerTeam team = this.getTeam();
         PlayerTeam otherTeam = other.getTeam();
         return team == null ? true : !team.isAlliedTo(otherTeam) || team.isAllowFriendlyFire();
      }
   }
}
