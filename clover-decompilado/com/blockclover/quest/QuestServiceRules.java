package com.blockclover.quest;

import com.blockclover.quest.site.EncounterRules;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatsTable;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class QuestServiceRules {
   static final String SEPTEMBER_TRIAL = "prelude/sep_final_trial";
   static final String SEND_OFF = "prelude/sep_sendoff";
   static final int DAY_TICKS = 24000;
   static final double LEAVE_MARGIN = 2.0;
   static final String TOWER_OWED = "prelude.tower.owed";

   private QuestServiceRules() {
   }

   static boolean targetedEvent(QuestRules.Ctx ctx, QuestState state, String type, String id, String quest, String step) {
      QuestData.Step current = QuestRules.currentStep(ctx.data(), state, quest);
      return current != null
            && step.equals(current.id)
            && state.place.equals(current.place)
            && type.equals(current.type)
            && ("drill".equals(type) || "recover".equals(type))
         ? QuestRules.act(ctx, state, new QuestRules.Event(type, id, false, quest, step))
         : false;
   }

   static boolean huntInHage(ResourceKey<Level> owner, ResourceKey<Level> fighter) {
      return owner == HageWorld.LEVEL && fighter == HageWorld.LEVEL;
   }

   static boolean encounterDefeat(
      QuestRules.Ctx ctx, QuestState state, String questId, String stepId, String enemy, String site, int slot, boolean creditedBlow
   ) {
      QuestData.Quest q = ctx.data().quest(questId);
      QuestData.Step step = QuestRules.currentStep(ctx.data(), state, questId);
      if (q == null
         || step == null
         || !step.id.equals(stepId)
         || !"kill".equals(step.type)
         || !enemy.equals(step.enemy)
         || !site.equals(step.place)
         || !creditedBlow) {
         return false;
      } else if (step.item != null) {
         return true;
      } else {
         if (q.roadFlag == null && step.remembersHuntSlots(ctx.data(), state.month)) {
            if (slot < 0 || slot >= step.of()) {
               return false;
            }

            QuestState.Progress progress = state.quests.get(questId);
            int fallen = EncounterRules.fallenSlots(step.of(), progress.count, progress.roadBits);
            int bit = 1 << slot;
            if ((fallen & bit) != 0) {
               return false;
            }

            progress.roadBits = fallen | bit;
         }

         QuestRules.credit(ctx, state, q);
         QuestRules.refresh(ctx, state);
         return true;
      }
   }

   public static long worldDay(long dayTime) {
      return Math.floorDiv(dayTime + 6000L, 24000);
   }

   public static int hour(long dayTime) {
      return Math.floorMod(dayTime + 6000L, 24000) / 1000;
   }

   static void syncCalendar(QuestRules.Ctx ctx, QuestState state, StoryClock clock) {
      syncCalendar(ctx, state, clock, false);
   }

   static void syncCalendar(QuestRules.Ctx ctx, QuestState state, StoryClock clock, boolean refreshInputs) {
      int personalDay = clock.day();
      state.sleptAhead = clock.hasPrepaidNight();
      int hour = hour(clock.timeOfDay());
      if (!state.started) {
         state.day = personalDay;
         state.hour = hour;
      } else {
         if (refreshInputs || hour != state.hour || personalDay > state.day) {
            QuestRules.clock(ctx, state, hour, Math.max(0, personalDay - state.day));
         }
      }
   }

   static boolean useBunk(QuestRules.Ctx ctx, QuestState state, StoryClock clock, boolean notices) {
      int solar = clock.timeOfDay();
      syncCalendar(ctx, state, clock);
      if (!state.sleptAhead && QuestRules.restHours(ctx.data(), state.hour)) {
         boolean onRoad = RoadDays.travelling(state);
         if (onRoad) {
            RoadDays.tick(state, clock.ticks());
         }

         clock.wakeAt(ctx.data().rules.sleep.wakeHour);
         if (onRoad) {
            state.roadPersonalTicks = clock.ticks();
         }

         state.hour = hour(clock.timeOfDay());
         if (clock.day() > state.day) {
            QuestRules.newDay(ctx, state);
         }

         state.session = null;
         QuestRules.slept(ctx, state);
         if (notices) {
            state.notices.add(new QuestState.Notice("rested", null, null, null, null, null, 0L, 0));
         }

         return true;
      } else {
         if (notices && !QuestRules.guidedHage(ctx.data(), state)) {
            state.notices
               .add(
                  new QuestState.Notice(
                     "blocked",
                     ctx.data().ui.get(state.sleptAhead ? "rested" : "wait_rest"),
                     null,
                     null,
                     null,
                     null,
                     0L,
                     minutesUntil(solar, QuestRules.restFrom(ctx.data()))
                  )
               );
         }

         return false;
      }
   }

   public static int minutesUntil(long dayTime, int hour) {
      return Math.max(1, (int)Math.ceil(Math.floorMod(hour * 1000L - 6000L - dayTime, 24000L) / 1200.0));
   }

   public static int restMinutesUntil(long dayTime, int opensAt, boolean tomorrow) {
      if (hour(dayTime) == opensAt) {
         return tomorrow ? 20 : 1;
      } else {
         return minutesUntil(dayTime, opensAt);
      }
   }

   static long totalXp(StatsTable table, int level, long xp) {
      return LevelRules.xpTotal(table, level) + xp;
   }

   static void loadStats(QuestRules.Ctx ctx, QuestState state, PlayerStats stats) {
      long gained = totalXp(ctx.stats(), stats.level(), stats.xp()) - totalXp(ctx.stats(), state.level, state.xp);
      if (gained > 0L && state.started) {
         state.xpEarned += gained;
      }

      state.level = stats.level();
      state.xp = stats.xp();
      state.gatesCleared = new ArrayList<>(stats.gatesCleared());
      state.held = LevelHolds.closedAt(ctx.stats(), state.level, stats.gatesCleared()) && state.xp >= LevelRules.xpToNext(ctx.stats(), state.level);
   }

   static boolean newPlayer(PlayerStats stats) {
      return stats.level() == 1 && stats.xp() == 0L && stats.grimoire().equals("none");
   }

   static QuestState fresh(QuestData data, UUID player) {
      return QuestRules.newState(data, player.hashCode());
   }

   static void begin(QuestRules.Ctx ctx, QuestState state) {
      if (!state.started) {
         state.started = true;
         state.untracked = false;
         state.monthStartDay = state.day;
         state.monthStart = new QuestState.Snapshot(state.xpEarned, state.level, state.day, state.minutes);
         skipTower(ctx.data(), state);
         QuestRules.refresh(ctx, state);
      }
   }

   @Nullable
   public static QuestData.Quest opening(QuestData data, QuestState state) {
      boolean holder = state.flags.getOrDefault("grimoire.received", false);
      return data.quests
         .stream()
         .filter(q -> q.kind.equals("main") && (!holder || !ceremony(q)) && q.prereqs().stream().allMatch(p -> holder && ceremony(data.quest(p))))
         .findFirst()
         .orElse(null);
   }

   private static boolean ceremony(@Nullable QuestData.Quest q) {
      return q != null && q.steps.stream().anyMatch(st -> st.type.equals("ceremony_received"));
   }

   static boolean towerOwed(QuestState state) {
      return state.flags.getOrDefault("prelude.tower.owed", false) && !state.flags.getOrDefault("grimoire.received", false);
   }

   private static void skipTower(QuestData data, QuestState state) {
      if (state.started && state.flags.getOrDefault("grimoire.received", false)) {
         data.quests.stream().filter(q -> ceremony(q) && !state.quests.containsKey(q.id)).forEach(q -> fillDone(data, state, q.id));
      }
   }

   static void repair(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data();
      state.session = null;
      QuestData.Quest trial = data.quest("prelude/sep_final_trial");
      QuestState.Progress departure = state.quests.get("prelude/sep_sendoff");
      boolean departed = state.chapterDone
         || QuestRules.isDone(state, "prelude/sep_sendoff")
         || departure != null && "done".equals(departure.status)
         || data.quests.stream().anyMatch(qx -> qx.roadFlag != null && (state.quests.containsKey(qx.id) || QuestRules.isDone(state, qx.id)));
      if (trial != null && !departed && departure != null && departure.active() && !QuestRules.isDone(state, trial.id)) {
         departure.status = "paused";
         departure.resumeAfter = trial.id;
         if ("prelude/sep_sendoff".equals(state.tracked)) {
            state.tracked = trial.id;
         }
      }

      boolean skipInferredTrial = departure != null && "paused".equals(departure.status)
         || departed && !state.quests.containsKey("prelude/sep_final_trial") && !QuestRules.isDone(state, "prelude/sep_final_trial");
      int proven = 0;
      Set<String> done = new LinkedHashSet<>();

      for (QuestData.Quest q : data.quests) {
         QuestState.Progress qs = state.quests.get(q.id);
         if (qs != null || QuestRules.isDone(state, q.id)) {
            if (q.month != null && !q.repeats() && "main".equals(q.kind)) {
               proven = Math.max(proven, data.month(q.month));
            }

            prereqs(data, state, q, done, skipInferredTrial);
            if (!q.repeats() && QuestRules.isDone(state, q.id) && qs != null && "lapsed".equals(qs.status)) {
               qs.status = "done";
            }

            if (!q.repeats() && (qs == null || !qs.status.equals("lapsed")) && (QuestRules.isDone(state, q.id) || qs != null && qs.status.equals("done"))) {
               done.add(q.id);
            }
         }
      }

      boolean owed = towerOwed(state);

      for (String id : done) {
         if (ceremony(data.quest(id))) {
            if (owed && !QuestRules.isDone(state, id)) {
               continue;
            }

            state.flags.put("grimoire.received", true);
         }

         fillDone(data, state, id);
      }

      skipTower(data, state);

      for (QuestData.Quest qx : data.quests) {
         QuestState.Progress qs = state.quests.get(qx.id);
         if (qs != null && qs.step >= qx.steps.size() && QuestRules.isActive(state, qx.id)) {
            QuestRules.complete(ctx, state, qx);
         }
      }

      state.month = Math.clamp((long)Math.max(state.month, proven), 0, data.months.size() - 1);
      if (state.monthStart == null) {
         state.monthStart = new QuestState.Snapshot(state.xpEarned, state.level, state.day, state.minutes);
      }

      if (state.tracked != null && state.tracked.startsWith("discover:")) {
         QuestData.Quest destination = data.quest(state.tracked.substring(9));
         if (destination != null && (!"hidden".equals(destination.kind) || QuestRules.isActive(state, destination.id))) {
            state.tracked = destination.id;
            state.waitDetour = false;
         }
      }

      if (state.untracked) {
         QuestRules.untrack(state);
      } else if (state.tracked != null && data.quest(state.tracked) == null) {
         state.waitDetour = QuestRules.detourAvailable(ctx, state);
         if (!state.waitDetour) {
            state.tracked = null;
         }
      }

      if (state.montage != null && data.month(state.montage.month()) < 0) {
         state.montage = null;
      }
   }

   private static void prereqs(QuestData data, QuestState state, QuestData.Quest q, Set<String> out, boolean skipInferredTrial) {
      for (String p : q.prereqs()) {
         if ((!skipInferredTrial || !"prelude/sep_final_trial".equals(p))
            && (state.contentIntroduced == null || !state.contentIntroduced.contains(p) || QuestRules.isDone(state, p))) {
            QuestData.Quest before = data.quest(p);
            if (before != null && out.add(p)) {
               prereqs(data, state, before, out, skipInferredTrial);
            }
         }
      }
   }

   static void fillDone(QuestData data, QuestState state, String quest) {
      QuestData.Quest q = data.quest(quest);
      QuestState.Progress qs = state.quests.computeIfAbsent(quest, k -> new QuestState.Progress());
      qs.status = "done";
      qs.completions = Math.max(1, qs.completions);
      qs.step = q.steps.size();
      qs.count = 0;
      state.flags.put(QuestRules.doneFlag(quest), true);
      if (q.roadFlag != null) {
         state.flags.put(q.roadFlag, true);
      }

      if (q.reward.items != null) {
         q.reward.items.stream().filter(i -> !state.items.contains(i)).forEach(state.items::add);
      }
   }

   static List<String> cutscenes(QuestData data, QuestState state, List<QuestState.Notice> notices) {
      List<QuestData.Cutscene> reached = new ArrayList<>();

      for (QuestState.Notice n : notices) {
         if (n.kind().equals("montage") && data.month(n.month()) >= 0) {
            reached.add(data.months.get(data.month(n.month())).cutscene);
         } else if (n.kind().equals("step_done") && data.quest(n.quest()) != null) {
            data.quest(n.quest()).steps.stream().filter(s -> s.id.equals(n.step())).forEach(s -> reached.add(s.cutscene));
         }
      }

      if (state.started) {
         for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
            QuestData.Step st = QuestRules.currentStep(data, state, q.id);
            if (st != null && st.cutscene != null && "start".equals(st.cutscene.at)) {
               reached.add(st.cutscene);
            }
         }
      }

      List<String> out = new ArrayList<>();

      for (QuestData.Cutscene c : reached) {
         if (c != null && !state.cutscenes.contains(c.id)) {
            state.cutscenes.add(c.id);
            out.add(c.id);
         }
      }

      return out;
   }

   @Nullable
   static String placeAt(QuestData data, Function<String, QuestLoader.Site> sites, double x, double y, double z, @Nullable String current) {
      String best = null;
      double bestRadius = Double.MAX_VALUE;
      double bestAway = 0.0;

      for (QuestData.Place p : data.places) {
         QuestLoader.Site site = sites.apply(p.id);
         double radius = site == null ? 8.0 : site.radius();
         double reach = p.id.equals(current) ? radius + 2.0 : radius;
         double dx = x - (site == null ? p.x : site.x());
         double dz = z - (site == null ? p.z : site.z());
         boolean level = site == null || Math.abs(y - site.y()) <= Math.max(4.0, site.radius());
         double away = dx * dx + dz * dz;
         if (level && away <= reach * reach && (radius < bestRadius || radius == bestRadius && away < bestAway)) {
            best = p.id;
            bestRadius = radius;
            bestAway = away;
         }
      }

      return best;
   }
}
