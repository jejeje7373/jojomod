package com.blockclover.quest;

import com.blockclover.quest.site.EncounterRules;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.StatsTable;
import com.blockclover.stats.StoryPace;
import com.blockclover.stats.LevelRules.XpState;
import com.blockclover.stats.StoryPace.Pace;
import com.blockclover.stats.StoryPace.Position;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class QuestRules {
   public static final int SCHEMA = 12;
   static final String RACE_AGAIN = "prelude.race.again";
   static final Set<String> PLACE_BOUND = Set.of(
      "talk", "reach", "farm_visit", "recover", "cook", "kill", "drill", "ceremony_received", "companions_depart", "time_window"
   );
   static final Set<String> PASSIVE = Set.of("reach", "gather", "time_window", "level_at_least", "day_passed");
   static final Set<String> EVENT_STEPS = Set.of(
      "sleep", "farm_visit", "recover", "cook", "eat", "kill", "drill", "ceremony_received", "companions_depart", "open_journal", "spend_points"
   );
   static final List<String> KIND_ORDER = List.of("main", "side", "hidden", "event", "errand");
   public static final String GRIMOIRE_FLAG = "grimoire.received";
   public static final int EVENT_SOLO_DAYS = 3;

   private QuestRules() {
   }

   public static String doneFlag(String quest) {
      return quest.replaceFirst("/", ".") + ".done";
   }

   public static QuestState newState(QuestData data, int seed) {
      QuestState state = new QuestState();
      state.schema = 12;
      state.seed = seed;
      state.day = data.start.day;
      state.hour = data.start.hour;
      state.month = data.month(data.start.month);
      state.monthStartDay = data.start.day;
      state.place = data.start.place;
      state.level = data.start.level;
      state.visited.put(data.start.place, true);
      state.monthStart = snapshot(state);
      return state;
   }

   private static QuestState.Snapshot snapshot(QuestState state) {
      return new QuestState.Snapshot(state.xpEarned, state.level, state.day, state.minutes);
   }

   private static void note(QuestState state, String kind, @Nullable String key, @Nullable String quest) {
      state.notices.add(new QuestState.Notice(kind, key, quest, null, null, null, 0L, 0));
   }

   public static String periodOf(QuestData data, int hour) {
      for (QuestData.Period p : data.periods) {
         if (p.from < p.to ? hour >= p.from && hour < p.to : hour >= p.from || hour < p.to) {
            return p.id;
         }
      }

      return data.periods.get(0).id;
   }

   public static boolean inWindow(QuestData data, QuestState state, @Nullable List<String> windows) {
      return windows == null || windows.contains("any") || windows.contains(periodOf(data, state.hour));
   }

   @Nullable
   private static List<String> windows(@Nullable String window, @Nullable List<String> otherwise) {
      return window != null ? List.of(window) : otherwise;
   }

   static int since6(int hour) {
      return (hour + 18) % 24;
   }

   private static QuestData.Period period(QuestData data, String id) {
      return data.periods.stream().filter(p -> p.id.equals(id)).findFirst().orElseThrow();
   }

   @Nullable
   private static QuestData.Period opensWith(QuestData data, QuestData.Step st) {
      List<String> windows = windows(st.window, data.npc(st.npc).windows);
      return windows != null && !windows.contains("any")
         ? windows.stream().map(w -> period(data, w)).min(Comparator.comparingInt(p -> since6(p.from))).orElse(null)
         : null;
   }

   public static boolean talkOpen(QuestData data, QuestState state, QuestState.Progress qs, QuestData.Step st, int hour) {
      if (guidedHage(data, state) && state.trainingSide != null && state.quests.get(state.trainingSide) == qs) {
         return true;
      } else {
         QuestData.Period p = opensWith(data, st);
         return p == null || qs.opened || since6(hour) >= since6(p.from) || state.day > qs.stepDay;
      }
   }

   public static boolean restHours(QuestData data, int hour) {
      return since6(hour) >= since6(restFrom(data));
   }

   @Nullable
   static QuestRules.Wait waitOf(QuestData data, QuestState state, QuestState.Progress qs, QuestData.Step st) {
      String var4 = st.type;

      return switch (var4) {
         case "talk" -> talkOpen(data, state, qs, st, state.hour) ? null : wait(data, "wait_person", data.npc(st.npc).name, opensWith(data, st));
         case "time_window" -> inWindow(data, state, List.of(st.window)) ? null : wait(data, "wait_time", null, period(data, st.window));
         case "sleep" -> restHours(data, state.hour) ? null : restWait(data, "wait_rest");
         default -> null;
      };
   }

   private static QuestRules.Wait wait(QuestData data, String hint, @Nullable String who, QuestData.Period p) {
      return new QuestRules.Wait(data.ui.get(hint), who, p.when, p.from);
   }

   static int restFrom(QuestData data) {
      return period(data, data.rules.sleep.from).from;
   }

   private static QuestRules.Wait restWait(QuestData data, String hint) {
      return new QuestRules.Wait(data.ui.get(hint), null, null, restFrom(data));
   }

   public static QuestData.Month currentMonth(QuestData data, QuestState state) {
      return data.months.get(state.month);
   }

   public static int waitHours(QuestData data, QuestState state) {
      String now = periodOf(data, state.hour);
      int i = 0;

      while (!data.periods.get(i).id.equals(now)) {
         i++;
      }

      int hours = Math.floorMod(data.periods.get((i + 1) % data.periods.size()).from - state.hour, 24);
      return hours == 0 ? 24 : hours;
   }

   private static void passHours(QuestRules.Ctx ctx, QuestState state, int hours) {
      int total = state.hour + hours;
      state.hour = total % 24;

      for (int i = 0; i < total / 24; i++) {
         newDay(ctx, state);
      }
   }

   static void newDay(QuestRules.Ctx ctx, QuestState state) {
      state.day++;

      for (QuestData.Quest q : ctx.data.quests) {
         QuestState.Progress qs = state.quests.get(q.id);
         if (!guidedHage(ctx.data, state) || !q.id.equals(state.trainingSide) && (state.session == null || !q.id.equals(state.session.quest))) {
            if (q.kind.equals("event") && qs != null && qs.active() && state.chapterDone) {
               qs.status = "lapsed";
            }

            if (q.errand() && qs != null && qs.active() && qs.step == 0) {
               qs.status = "lapsed";
            }
         }
      }
   }

   public static long enemyWorth(QuestRules.Ctx ctx, QuestState state, double enemies) {
      return Math.round(enemies * LevelRules.enemyXp(ctx.stats, state.level));
   }

   static long gainXp(QuestRules.Ctx ctx, QuestState state, long amount, String source) {
      if (ctx.pace != null && amount > 0L) {
         long offered = StoryPace.share(ctx.pace.settings(), kindOf(ctx, source), amount);
         amount = paced(ctx, state, offered, source);
         if (offered > amount) {
            state.xpPaced += offered - amount;
            state.notices.add(new QuestState.Notice("paced", null, null, null, null, source, offered - amount, 0));
         }
      }

      if (amount <= 0L) {
         return 0L;
      } else {
         int level = state.level;
         boolean held = state.held;
         XpState after = LevelHolds.addXp(ctx.stats, level, state.xp, amount, state.gatesCleared);
         state.level = after.level();
         state.xp = after.xp();
         state.held = after.held();
         state.xpEarned += amount;
         state.notices.add(new QuestState.Notice("xp", null, null, null, null, source, amount, 0));

         for (int lv = level + 1; lv <= after.level(); lv++) {
            state.notices.add(new QuestState.Notice("level_up", ctx.data.ui.get("level_up"), null, null, null, null, 0L, lv));
         }

         if (after.held() && !held) {
            state.notices.add(new QuestState.Notice("gate_held", ctx.data.ui.get("gate_held"), null, null, null, null, 0L, after.level()));
         }

         return amount;
      }
   }

   @Nullable
   private static String kindOf(QuestRules.Ctx ctx, String source) {
      QuestData.Quest q = source.contains(":") ? null : ctx.data.quest(source);
      return q == null ? null : q.kind;
   }

   private static long paced(QuestRules.Ctx ctx, QuestState state, long offered, String source) {
      Pace pace = ctx.pace;
      Integer hold = StoryPace.hold(ctx.stats, pace.holds(), state.level, state.gatesCleared);
      Position at = StoryPace.paceAt(
         pace.steps(), pace.start(), st -> st.flag() != null && state.flags.getOrDefault(st.flag(), false) && !source.equals(st.quest())
      );
      return StoryPace.pace(
         pace.settings(), ctx.stats, state.level, state.xp, offered, at, hold, (lv, xp, a) -> LevelRules.addXp(ctx.stats, lv, xp, a, state.gatesCleared)
      );
   }

   public static long rewardNow(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      if (q.roadFlag != null && state.quests.get(q.id).paid) {
         return 0L;
      } else {
         long amount = q.roadFlag == null ? enemyWorth(ctx, state, q.reward.enemies) : roadBudget(ctx, state, q);
         return ctx.pace != null && amount > 0L ? paced(ctx, state, StoryPace.share(ctx.pace.settings(), q.kind, amount), q.id) : amount;
      }
   }

   private static long roadBudget(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      int entry = state.quests.get(q.id).entryLevel;
      return Math.round(q.reward.enemies * LevelRules.enemyXp(ctx.stats, entry > 0 ? entry : state.level));
   }

   public static int pointsAt(QuestRules.Ctx ctx, int level) {
      return (level - 1) * ctx.stats.pointsPerLevel();
   }

   public static boolean isDone(QuestState state, String quest) {
      return state.flags.getOrDefault(doneFlag(quest), false);
   }

   public static boolean isActive(QuestState state, String quest) {
      QuestState.Progress qs = state.quests.get(quest);
      return qs != null && qs.active() && state.release.allows(quest);
   }

   @Nullable
   public static String respawnPlace(QuestData data, QuestState state) {
      if (!state.release.allows("journey/forest_kin")) {
         return null;
      } else {
         boolean laterMissionStarted = false;

         for (QuestData.Quest q : data.quests.reversed()) {
            if (state.release.allows(q.id) && (q.id.startsWith("journey/") || q.id.equals("prelude/sep_sendoff"))) {
               QuestState.Progress progress = state.quests.get(q.id);
               boolean done = laterMissionStarted || isDone(state, q.id) || progress != null && "done".equals(progress.status);
               int completed = done ? q.steps.size() : (progress != null && progress.active() ? Math.min(progress.step, q.steps.size()) : 0);

               for (int i = completed - 1; i >= 0; i--) {
                  String place = q.steps.get(i).respawnPlace;
                  if (place != null) {
                     return place;
                  }
               }

               laterMissionStarted = done || progress != null && progress.active();
            }
         }

         return null;
      }
   }

   @Nullable
   public static QuestData.Step currentStep(QuestData data, QuestState state, String quest) {
      QuestState.Progress qs = state.quests.get(quest);
      QuestData.Quest q = data.quest(quest);
      return qs != null && q != null && qs.active() && state.release.allows(quest) && qs.step < q.steps.size() ? q.steps.get(qs.step) : null;
   }

   public static List<QuestData.Quest> activeQuests(QuestData data, QuestState state) {
      List<QuestData.Quest> out = new ArrayList<>();

      for (QuestData.Quest q : data.quests) {
         if (isActive(state, q.id)) {
            out.add(q);
         }
      }

      out.sort(Comparator.comparingInt(qx -> KIND_ORDER.indexOf(qx.kind)));
      return out;
   }

   static void startQuest(QuestState state, QuestData.Quest q, @Nullable String kind) {
      if (state.release.allows(q.id)) {
         QuestState.Progress old = state.quests.get(q.id);
         QuestState.Progress qs = new QuestState.Progress();
         qs.stepDay = state.day;
         qs.startDay = state.day;
         qs.entryLevel = state.level;
         qs.completions = old == null ? 0 : old.completions;
         if (old != null) {
            qs.declinedMonth = old.declinedMonth;
         }

         state.quests.put(q.id, qs);
         if (kind != null) {
            note(state, kind, q.title, q.id);
         }
      }
   }

   private static boolean offerErrands(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data;
      boolean newDay = state.errandDay != state.day;
      boolean late = lateHage(data, state);
      if (!state.chapterDone && (newDay || late)) {
         for (QuestData.Quest q : activeQuests(data, state)) {
            QuestData.Step st = currentStep(data, state, q.id);
            if (st != null && st.type.equals("kill") && st.place.equals(state.place)) {
               return false;
            }
         }

         boolean guided = guidedHage(data, state);
         List<QuestData.Quest> pool = new ArrayList<>(
            data.quests
               .stream()
               .filter(
                  qx -> qx.errand()
                     && state.release.allows(qx.id)
                     && !isActive(state, qx.id)
                     && (!guided || !isDone(state, qx.id) && (state.quests.get(qx.id) == null || state.quests.get(qx.id).completions == 0))
                     && (state.level >= qx.minLevel || late && qx.combatJob())
                     && qx.prereqs().stream().allMatch(p -> isDone(state, p))
               )
               .toList()
         );
         if (pool.isEmpty()) {
            return false;
         } else {
            List<QuestData.Quest> open = new ArrayList<>(data.quests.stream().filter(qx -> qx.errand() && isActive(state, qx.id)).toList());
            boolean offered = false;
            if (late && (newDay || mainWaiting(ctx, state, activeQuests(data, state)))) {
               for (QuestData.Quest qx : pool.stream().filter(QuestData.Quest::combatJob).toList()) {
                  QuestState.Progress previous = state.quests.get(qx.id);
                  if (previous == null || previous.stepDay != state.day) {
                     if (open.size() >= data.rules.errands.perDay) {
                        QuestData.Quest idle = open.stream()
                           .filter(
                              e -> !e.combatJob()
                                 && state.quests.get(e.id).step == 0
                                 && !e.id.equals(state.tracked)
                                 && (state.session == null || !e.id.equals(state.session.quest))
                           )
                           .findFirst()
                           .orElse(null);
                        if (idle != null) {
                           state.quests.get(idle.id).status = "lapsed";
                           open.remove(idle);
                        } else if (!data.rules.errands.keepHuntsWhenBoardFull) {
                           continue;
                        }
                     }

                     startQuest(state, qx, null);
                     open.add(qx);
                     pool.remove(qx);
                     offered = true;
                  }
               }
            }

            if (!newDay) {
               return offered;
            } else {
               state.errandDay = state.day;

               for (int i = 0; i < data.rules.errands.perDay - open.size() && !pool.isEmpty(); i++) {
                  startQuest(state, pool.remove((int)Math.floor(rand01(state.seed, 1000003 + state.day * 8 + i) * pool.size())), null);
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean lateHage(QuestData data, QuestState state) {
      int june = data.month("june");
      return data.schema >= 6 && june >= 0 && state.month >= june && !state.chapterDone && !isDone(state, "prelude/sep_sendoff");
   }

   public static boolean abandon(QuestRules.Ctx ctx, QuestState state, String quest) {
      QuestData.Quest q = ctx.data.quest(quest);
      if (q != null && q.errand() && isActive(state, quest)) {
         state.quests.get(quest).status = "lapsed";
         if (quest.equals(state.trainingSide)) {
            state.trainingSide = null;
         }

         if (quest.equals(state.tracked)) {
            state.tracked = null;
         }

         if (state.session != null && quest.equals(state.session.quest)) {
            state.session = null;
         }

         refresh(ctx, state);
         return true;
      } else {
         return false;
      }
   }

   private static boolean available(QuestData data, QuestState state, QuestData.Quest q) {
      if (!q.kind.equals("main") && !q.kind.equals("side")) {
         return false;
      } else if (!state.quests.containsKey(q.id) && data.month(q.month) <= state.month) {
         if (q.beforeCompletion == null || !state.chapterDone && !isDone(state, q.beforeCompletion)) {
            if (q.offerThroughMonth != null && state.month > data.month(q.offerThroughMonth)) {
               return false;
            } else {
               return q.roadFlag != null && state.level < q.minLevel ? false : q.prereqs().stream().allMatch(p -> isDone(state, p));
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static void credit(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      if (state.release.allows(q.id)) {
         QuestState.Progress qs = state.quests.get(q.id);
         QuestData.Step st = q.steps.get(qs.step);
         if (!q.kind.equals("main") && guidedInterval(ctx, state) && (!PASSIVE.contains(st.type) || q.id.equals(state.tracked))) {
            state.trainingSide = q.id;
            if (!state.untracked) {
               state.tracked = q.id;
               state.waitDetour = true;
            }
         }

         qs.count++;
         if (st.item != null || st.type.equals("gather") || qs.count >= st.of()) {
            if (st.remembersHuntSlots(ctx.data, state.month)) {
               qs.roadBits = 0;
            }

            if (q.roadFlag != null) {
               if (st.pay && !qs.paid) {
                  qs.paid = true;
                  qs.roadPaidXp = gainXp(ctx, state, roadBudget(ctx, state, q), q.id);
                  if (q.roadPay != null) {
                     state.notices.add(new QuestState.Notice("road_reward", null, q.id, st.id, null, q.roadPay, 0L, 0));
                  }
               }

               if (st.flag != null) {
                  state.flags.put(st.flag, true);
               }

               if (st.line != null && !st.type.equals("road_scene")) {
                  state.notices.add(new QuestState.Notice("said", st.line, q.id, st.id, null, st.lineSpeaker, 0L, 0));
               }

               qs.roadBits = 0;
               qs.routeIndex = 0;
            }

            qs.step++;

            while (qs.contentPassed != null && qs.step < q.steps.size() && qs.contentPassed.remove(q.steps.get(qs.step).id)) {
               qs.step++;
            }

            qs.count = 0;
            qs.stepDay = state.day;
            qs.opened = false;
            state.minutes = state.minutes + st.minutes;
            if (st.type.equals("ceremony_received")) {
               state.flags.put("grimoire.received", true);
            }

            if (st.type.equals("recover")) {
               state.basket.put(st.item, st.of());
            }

            if (!ctx.game && st.type.equals("cook") && q.errand()) {
               state.basket.merge(st.dish, 1, Integer::sum);
            }

            st.taken().forEach((id, n) -> state.basket.computeIfPresent(id, (k, had) -> had > n ? had - n : null));
            giveItems(ctx, state, st.keepsakes);
            if (qs.step >= q.steps.size()) {
               complete(ctx, state, q);
            }

            state.notices.add(new QuestState.Notice("step_done", objectiveText(ctx, state, q, st), q.id, st.id, currentMonth(ctx.data, state).id, null, 0L, 0));
         }
      }
   }

   static void complete(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      QuestState.Progress qs = state.quests.get(q.id);
      qs.status = "done";
      if (state.contentIntroduced != null) {
         state.contentIntroduced.remove(q.id);
      }

      if (q.id.equals(state.trainingSide)) {
         state.trainingSide = null;
      }

      qs.completions++;
      boolean first = !isDone(state, q.id);
      state.flags.put(doneFlag(q.id), true);
      if (q.roadFlag != null) {
         state.flags.put(q.roadFlag, true);
      }

      if (q.id.equals("journey/kikka_gate")) {
         state.roadArrival = state.roadClock;
      }

      if (q.id.equals(state.tracked)) {
         state.tracked = null;
      }

      note(state, "quest_done", q.title, q.id);
      if (first || q.repeats()) {
         if (q.errand() && errandsLeft(ctx.data, state) == 0) {
            state.notices.add(new QuestState.Notice("gift", ctx.data.dish(q.reward.gift).name, null, null, null, q.reward.gift, 0L, 0));
         } else if (q.roadFlag == null) {
            gainXp(ctx, state, enemyWorth(ctx, state, q.reward.enemies), q.id);
         }

         if (q.errand()) {
            state.errandPaid = state.errandPaidDay == state.day ? state.errandPaid + 1 : 1;
            state.errandPaidDay = state.day;
         }

         if (q.reward.trust != null) {
            q.reward.trust.forEach((n, add) -> state.trust.merge(n, add, Integer::sum));
         }

         if (q.reward.items != null) {
            giveItems(ctx, state, q.reward.items);
         }

         ctx.data.parts.stream().filter(p -> q.id.equals(p.closesOn)).forEach(p -> state.partEnd.put(p.id, partSnapshot(state)));
      }
   }

   private static void giveItems(QuestRules.Ctx ctx, QuestState state, List<String> items) {
      for (String it : items) {
         if (!state.items.contains(it)) {
            state.items.add(it);
            note(state, "item", ctx.data.item(it).name, null);
         }
      }
   }

   public static int errandsLeft(QuestData data, QuestState state) {
      return Math.max(0, data.rules.errands.paidPerDay - (state.errandPaidDay == state.day ? state.errandPaid : 0));
   }

   public static boolean discover(QuestRules.Ctx ctx, QuestState state, @Nullable String quest) {
      QuestData.Quest q = ctx.data.quest(quest);
      if (q != null && state.release.allows(q.id) && q.kind.equals("hidden") && !state.quests.containsKey(quest) && ctx.data.month(q.month) <= state.month) {
         startQuest(state, q, "hidden_found");
         if (("discover:" + q.id).equals(state.tracked)) {
            state.tracked = q.id;
            state.waitDetour = mainWaiting(ctx, state, activeQuests(ctx.data, state));
            if (guidedInterval(ctx, state)) {
               state.trainingSide = q.id;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   @Nullable
   public static QuestData.Place waypointOf(QuestData data, QuestData.Step st) {
      QuestData.Waypoint wp = st.waypoint;
      if (wp == null) {
         return null;
      } else if (wp.place != null) {
         return data.place(wp.place);
      } else if (wp.npc != null && wp.npc.equals(st.npc) && st.place != null) {
         return data.place(st.place);
      } else {
         QuestData.Npc n = data.npc(wp.npc);
         return n == null ? null : data.place(n.home);
      }
   }

   private static boolean stepMatches(QuestRules.Ctx ctx, QuestState state, String questId, QuestData.Step st, @Nullable QuestRules.Event ev, int stepDay) {
      if (ev == null && "sleep".equals(st.type) && guidedHage(ctx.data, state)) {
         return restHours(ctx.data, state.hour) || state.day > stepDay;
      } else if ("field_deed".equals(st.type)) {
         return ev == null && state.flags.getOrDefault("hage.field." + st.deed, false);
      } else if (ev == null && "reach".equals(st.type) && st.skipFlag != null && state.flags.getOrDefault(st.skipFlag, false)) {
         return true;
      } else if (ev == null && "reach".equals(st.type) && st.anchor != null) {
         return state.flags.getOrDefault("hage.site." + st.place + "." + st.anchor, false);
      } else if (st.item != null && st.type.equals("kill") && ev == null) {
         return countOf(state, null, st) >= st.of();
      } else if (PLACE_BOUND.contains(st.type) && !state.place.equals(st.place)) {
         return false;
      } else if (ev == null) {
         if (PASSIVE.contains(st.type)) {
            String var8 = st.type;
            switch (var8) {
               case "time_window":
                  if (inWindow(ctx.data, state, List.of(st.window))) {
                     return true;
                  }
                  break;
               case "level_at_least":
                  if (state.level >= st.level) {
                     return true;
                  }
                  break;
               case "gather":
                  if (countOf(state, null, st) >= st.count) {
                     return true;
                  }
                  break;
               case "day_passed":
                  if (state.day > stepDay) {
                     return true;
                  }
                  break;
               default:
                  return true;
            }
         }

         return false;
      } else if (ev.type.equals(st.type) && EVENT_STEPS.contains(st.type)) {
         if ((st.ownerFight || ev.quest != null) && !questId.equals(ev.quest)) {
            return false;
         } else {
            String var6 = st.type;

            return switch (var6) {
               case "recover" -> questId.equals(ev.quest) && st.id.equals(ev.step) && st.item.equals(ev.id);
               case "cook" -> st.dish.equals(ev.id);
               case "drill" -> st.drill.equals(ev.id);
               case "kill" -> st.enemy.equals(ev.id);
               case "farm_visit" -> !st.mana || ev.mana;
               default -> true;
            };
         }
      } else {
         return false;
      }
   }

   public static int countOf(QuestState state, @Nullable QuestState.Progress qs, QuestData.Step st) {
      if (st.roadCargo) {
         return Integer.bitCount(state.roadCargoCollected);
      } else if (st.meatGoal > 0 && st.id.equals("resumeHunt")) {
         return Math.min(st.meatGoal, state.roadMeatCollected);
      } else {
         String held = st.item != null ? st.item : (st.type.equals("gather") ? st.crop : null);
         if (held == null && st.taken().size() == 1) {
            held = st.taken().keySet().iterator().next();
         }

         if (held == null) {
            return qs.count;
         } else {
            int stock = state.basket.getOrDefault(held, 0);
            return st.type.equals("gather") ? Math.min(stock, st.displayGoal()) : stock;
         }
      }
   }

   private static List<String> goods(QuestData data) {
      return Stream.of(data.crops.stream().map(c -> c.id), data.dishes.stream().map(x -> x.id), data.items.stream().map(x -> x.id))
         .flatMap(ids -> (Stream<? extends String>)ids)
         .toList();
   }

   public static Map<String, Integer> held(QuestData data, List<String> portions) {
      Map<String, Integer> out = new LinkedHashMap<>();

      for (String id : goods(data)) {
         int n = Collections.frequency(portions, id);
         if (n > 0) {
            out.put(id, n);
         }
      }

      return out;
   }

   public static void basket(QuestRules.Ctx ctx, QuestState state, Map<String, Integer> held) {
      state.basket = new LinkedHashMap<>();

      for (String id : goods(ctx.data)) {
         if (held.getOrDefault(id, 0) > 0) {
            state.basket.put(id, held.get(id));
         }
      }

      refresh(ctx, state);
   }

   @Nullable
   public static QuestData.Crop missing(QuestData data, QuestState state, QuestData.Step st) {
      if (!st.type.equals("cook")) {
         return null;
      } else {
         Map<String, Integer> needs = data.dish(st.dish).needs;

         for (QuestData.Crop c : data.crops) {
            if (state.basket.getOrDefault(c.id, 0) < needs.getOrDefault(c.id, 0)) {
               return c;
            }
         }

         return null;
      }
   }

   static Map<String, Integer> wanted(QuestData data, QuestState state, boolean errands) {
      Map<String, Integer> out = new LinkedHashMap<>();

      for (QuestData.Quest q : activeQuests(data, state)) {
         if (!q.errand() || errands && state.quests.get(q.id).step != 0) {
            Map<String, Integer> gather = new LinkedHashMap<>();
            Map<String, Integer> cook = new LinkedHashMap<>();

            for (int i = 0; i < q.steps.size(); i++) {
               QuestData.Step st = q.steps.get(i);
               if (st.type.equals("gather")) {
                  gather.merge(st.crop, st.count, Integer::sum);
               }

               if (st.type.equals("cook") && i >= state.quests.get(q.id).step) {
                  data.dish(st.dish).needs.forEach((c, n) -> cook.merge(c, n, Integer::sum));
               }
            }

            gather.forEach((c, n) -> out.merge(c, n, Math::max));
            cook.forEach((c, n) -> out.merge(c, n, Math::max));
         }
      }

      return out;
   }

   @Nullable
   public static String spareCrop(QuestData data, QuestState state, String crop, Map<String, Integer> held) {
      Map<String, Integer> want = wanted(data, state, true);
      Map<String, Integer> keep = wanted(data, state, false);
      boolean visit = activeQuests(data, state).stream().map(q -> currentStep(data, state, q.id)).anyMatch(s -> s != null && s.type.equals("farm_visit"));
      return !visit && held.getOrDefault(crop, 0) >= want.getOrDefault(crop, 0)
         ? null
         : data.crops
            .stream()
            .map(c -> c.id)
            .filter(c -> (visit || !c.equals(crop)) && held.getOrDefault(c, 0) > keep.getOrDefault(c, 0))
            .findFirst()
            .orElse(null);
   }

   private static boolean goodsLost(QuestState state, QuestData.Quest q) {
      QuestState.Progress qs = state.quests.get(q.id);
      if (qs.step >= q.steps.size()) {
         return false;
      } else {
         for (Entry<String, Integer> e : q.steps.get(qs.step).taken().entrySet()) {
            for (int i = 0; i < q.steps.size(); i++) {
               QuestData.Step st = q.steps.get(i);
               if (e.getKey().equals(st.crop) || e.getKey().equals(st.dish) || e.getKey().equals(st.item)) {
                  if (state.basket.getOrDefault(e.getKey(), 0) < e.getValue()) {
                     if (state.session != null && q.id.equals(state.session.quest)) {
                        state.session = null;
                     }

                     qs.step = i;
                     qs.count = 0;
                     qs.stepDay = state.day;
                     qs.opened = false;
                     return true;
                  }
                  break;
               }
            }
         }

         return false;
      }
   }

   public static boolean sparRetry(QuestRules.Ctx ctx, QuestState state, String questId, String stepId) {
      QuestData.Quest q = ctx.data.quest(questId);
      QuestState.Progress qs = state.quests.get(questId);
      QuestData.Step st = currentStep(ctx.data, state, questId);
      if (q != null && qs != null && st != null && stepId.equals(st.id) && qs.step != 0 && q.steps.get(qs.step - 1).type.equals("talk")) {
         qs.step--;
         qs.count = 0;
         qs.stepDay = state.day;
         qs.opened = false;
         refresh(ctx, state);
         return true;
      } else {
         return false;
      }
   }

   public static boolean raceOff(QuestRules.Ctx ctx, QuestState state, String drill) {
      boolean any = false;

      for (QuestData.Quest q : activeQuests(ctx.data, state)) {
         QuestState.Progress qs = state.quests.get(q.id);
         QuestData.Step st = currentStep(ctx.data, state, q.id);
         if (st != null && drill.equals(st.drill) && qs.step != 0 && q.steps.get(qs.step - 1).type.equals("talk")) {
            qs.step--;
            qs.count = 0;
            qs.stepDay = state.day;
            qs.opened = false;
            state.flags.put("prelude.race.again", true);
            any = true;
         }
      }

      if (any) {
         refresh(ctx, state);
      }

      return any;
   }

   public static void refresh(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data;
      restoreGuidance(ctx, state);

      for (int guard = 0; guard < 64; guard++) {
         boolean changed = false;
         boolean finishingSide = finishingSide(ctx, state);

         for (QuestData.Quest q : data.quests) {
            if (state.release.allows(q.id) && (!finishingSide || !q.kind.equals("main"))) {
               QuestState.Progress progress = state.quests.get(q.id);
               if (progress != null && "paused".equals(progress.status) && progress.resumeAfter != null && isDone(state, progress.resumeAfter)) {
                  progress.status = "active";
                  progress.resumeAfter = null;
                  changed = true;
               }

               if ("hidden".equals(q.kind)
                  && progress == null
                  && (
                     q.trigger != null
                           && q.trigger.anchor != null
                           && state.flags.getOrDefault("hage.site." + q.trigger.place + "." + q.trigger.anchor, false)
                           && inWindow(data, state, windows(q.trigger.window, null))
                        || q.steps.stream().anyMatch(s -> s.bankable && state.flags.getOrDefault("hage.field." + s.deed, false))
                  )) {
                  changed |= discover(ctx, state, q.id);
               }

               if (available(data, state, q)) {
                  startQuest(state, q, "quest_started");
                  changed = true;
               }
            }
         }

         changed |= offerErrands(ctx, state);

         for (QuestData.Quest qx : activeQuests(data, state)) {
            if (!finishingSide || !qx.kind.equals("main")) {
               changed |= goodsLost(state, qx);
               QuestData.Step st = currentStep(data, state, qx.id);
               if (st == null || !RoadDays.waiting(state, qx, st)) {
                  if (st != null && st.item == null && ("kill".equals(st.type) || "drill".equals(st.type)) && state.quests.get(qx.id).count >= st.of()) {
                     credit(ctx, state, qx);
                     changed = true;
                  } else {
                     if (st != null && st.type.equals("talk") && talkOpen(data, state, state.quests.get(qx.id), st, state.hour)) {
                        state.quests.get(qx.id).opened = true;
                     }

                     if (st != null && stepMatches(ctx, state, qx.id, st, null, state.quests.get(qx.id).stepDay)) {
                        credit(ctx, state, qx);
                        changed = true;
                     }
                  }
               }
            }
         }

         if (closeMonth(ctx, state)) {
            changed = true;
         }

         if (!changed) {
            break;
         }
      }

      if (state.waitDetour && !detourAvailable(ctx, state)) {
         state.tracked = null;
         state.waitDetour = false;
      }

      if (state.trainingSide != null && !isActive(state, state.trainingSide)) {
         state.trainingSide = null;
      }

      if (state.tracked == null && !state.untracked && guidedInterval(ctx, state)) {
         List<QuestRules.Suggestion> leads = waiting(ctx, state);
         if (!leads.isEmpty()) {
            state.tracked = leads.getFirst().id;
            state.waitDetour = true;
         }
      }
   }

   public static QuestRules.Gate monthGate(QuestRules.Ctx ctx, QuestState state) {
      boolean trained = isDone(state, currentMonth(ctx.data, state).closesOn);
      boolean days = state.day - state.monthStartDay >= ctx.data.rules.monthMinDays;
      return new QuestRules.Gate(trained, days, trained && days);
   }

   private static QuestState.PartEnd partSnapshot(QuestState state) {
      return new QuestState.PartEnd(state.level, state.xp, state.held, state.xpEarned, state.day, state.minutes);
   }

   private static boolean closeMonth(QuestRules.Ctx ctx, QuestState state) {
      if (!state.chapterDone && state.montage == null && !finishingSide(ctx, state) && (!guidedHage(ctx.data, state) || state.session == null)) {
         QuestRules.Gate gate = monthGate(ctx, state);
         if (gate.open
            || ctx.data.schema >= 10
               && guidedHage(ctx.data, state)
               && state.month > 0
               && gate.trained
               && waiting(ctx, state).stream().allMatch(w -> w.kind().equals("event"))) {
            QuestData.Month m = currentMonth(ctx.data, state);
            QuestState.Snapshot from = state.monthStart;
            state.montage = new QuestState.Montage(
               m.id,
               m.montage,
               state.xpEarned - from.xpEarned(),
               state.level - from.level(),
               pointsAt(ctx, state.level) - pointsAt(ctx, from.level()),
               state.day - from.day(),
               state.minutes - from.minutes()
            );
            QuestData.Month next = state.month + 1 < ctx.data.months.size() ? ctx.data.months.get(state.month + 1) : null;
            if (next == null || !next.part.equals(m.part)) {
               state.partEnd.put(m.part, partSnapshot(state));
            }

            if (next == null) {
               state.chapterDone = true;
               state.tracked = null;
            } else {
               state.month++;
               state.monthStartDay = state.day;
               state.monthStart = snapshot(state);
            }

            state.notices.add(new QuestState.Notice("montage", m.montage, null, null, m.id, null, 0L, 0));
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void dismissMontage(QuestState state) {
      state.montage = null;
   }

   @Nullable
   static QuestRules.FieldObjective fieldObjective(QuestData data, String place, String deed) {
      for (QuestData.Quest q : data.quests) {
         for (QuestData.Step st : q.steps) {
            if ("field_deed".equals(st.type) && deed.equals(st.deed) && place.equals(st.place)) {
               return new QuestRules.FieldObjective(q, st);
            }
         }
      }

      return null;
   }

   public static boolean fieldWin(QuestRules.Ctx ctx, QuestState state, String place, @Nullable String deed) {
      return fieldWin(ctx, state, place, deed, false);
   }

   public static boolean fieldWin(QuestRules.Ctx ctx, QuestState state, String place, @Nullable String deed, boolean bonus) {
      QuestRules.FieldObjective objective = deed == null ? null : fieldObjective(ctx.data(), place, deed);
      return objective != null && fieldWin(ctx, state, objective, bonus);
   }

   static boolean fieldWin(QuestRules.Ctx ctx, QuestState state, QuestRules.FieldObjective objective) {
      return fieldWin(ctx, state, objective, false);
   }

   private static void activateBankableReport(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q, QuestData.Step st) {
      if (st.bankable && !isDone(state, q.id)) {
         if (!state.quests.containsKey(q.id)) {
            startQuest(state, q, "hidden".equals(q.kind) ? "hidden_found" : "quest_started");
         }

         QuestState.Progress qs = state.quests.get(q.id);
         int deedIdx = q.steps.indexOf(st);
         if (qs != null && qs.active() && deedIdx >= 0 && qs.step <= deedIdx) {
            qs.step = deedIdx + 1;
            qs.count = 0;
            qs.stepDay = state.day;
            qs.opened = false;
            if (qs.step >= q.steps.size()) {
               complete(ctx, state, q);
            }
         }

         if (!state.untracked && isActive(state, q.id)) {
            state.tracked = q.id;
            state.waitDetour = false;
         }
      }
   }

   public static boolean activateBankableStep(QuestRules.Ctx ctx, QuestState state, String qid, String stepId) {
      QuestData.Quest q = ctx.data.quest(qid);
      if (q != null && state.release.allows(q.id) && !isDone(state, q.id)) {
         int idx = -1;

         for (int i = 0; i < q.steps.size(); i++) {
            if (stepId.equals(q.steps.get(i).id)) {
               idx = i;
               break;
            }
         }

         if (idx < 0) {
            return false;
         } else {
            if (!state.quests.containsKey(q.id)) {
               startQuest(state, q, "hidden".equals(q.kind) ? "hidden_found" : "quest_started");
            }

            QuestState.Progress qs = state.quests.get(q.id);
            if (qs != null && qs.active() && qs.step < idx) {
               qs.step = idx;
               qs.count = 0;
               qs.stepDay = state.day;
               qs.opened = false;
            }

            if (!state.untracked && isActive(state, q.id)) {
               state.tracked = q.id;
               state.waitDetour = false;
            }

            refresh(ctx, state);
            return true;
         }
      } else {
         return false;
      }
   }

   static boolean fieldWin(QuestRules.Ctx ctx, QuestState state, QuestRules.FieldObjective objective, boolean bonus) {
      QuestData.Step step = objective.step();
      String receipt = "hage.field." + step.deed;
      if ((!ctx.game || state.started) && !state.chapterDone && isDone(state, "prelude/m4") && !state.flags.getOrDefault(receipt, false)) {
         if (!state.release.allows(objective.quest().id)) {
            return false;
         } else if (!step.bankable && currentStep(ctx.data, state, objective.quest().id) != step) {
            return false;
         } else {
            state.flags.put(receipt, true);
            if (bonus && !state.flags.getOrDefault(receipt + ".bonus", false)) {
               state.flags.put(receipt + ".bonus", true);
               gainXp(ctx, state, enemyWorth(ctx, state, 0.5), "bonus:" + step.deed);
               String bonusKey = "blockclover.prelude.field.bonus." + step.deed;
               if (ctx.data.lang.containsKey(bonusKey)) {
                  note(state, "field_bonus", bonusKey, objective.quest().id);
               }
            }

            if (step.bankable) {
               activateBankableReport(ctx, state, objective.quest(), step);
            } else if ("hidden".equals(objective.quest().kind)) {
               discover(ctx, state, objective.quest().id);
            }

            refresh(ctx, state);
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean act(QuestRules.Ctx ctx, QuestState state, QuestRules.Event ev) {
      QuestData data = ctx.data;
      String var4 = ev.type;
      switch (var4) {
         case "field_visit":
            String flag = "hage.site." + ev.id + "." + ev.step;
            if (state.chapterDone || state.flags.getOrDefault(flag, false) || !isDone(state, "prelude/m4") || ev.id == null || ev.step == null) {
               return false;
            }

            boolean valid = data.quests
               .stream()
               .anyMatch(
                  qx -> qx.trigger != null && ev.id.equals(qx.trigger.place) && ev.step.equals(qx.trigger.anchor)
                     || qx.steps
                        .stream()
                        .anyMatch(
                           stx -> ev.id.equals(stx.place)
                              && (
                                 "reach".equals(stx.type) && ev.step.equals(stx.anchor)
                                    || "field_deed".equals(stx.type)
                                       && (stx.waypoint != null && ev.step.equals(stx.waypoint.anchor) || stx.landmarks.contains(ev.step))
                              )
                        )
               );
            if (!valid) {
               return false;
            }

            state.flags.put(flag, true);
            break;
         case "field_deed":
            return fieldWin(ctx, state, state.place, ev.id);
         case "travel":
            if (data.place(ev.id) == null) {
               return false;
            }

            state.place = ev.id;
            state.session = null;
            arrive(ctx, state);
            break;
         case "wait":
            passHours(ctx, state, waitHours(data, state));
            state.session = null;
            break;
         case "sleep":
            String why = cannotSleep(ctx, state);
            if (why != null) {
               note(state, "blocked", why, null);
               return false;
            }

            int hours = Math.floorMod(data.rules.sleep.wakeHour - state.hour, 24);
            passHours(ctx, state, hours == 0 ? 24 : hours);
            state.session = null;
            creditEvent(ctx, state, ev);
            break;
         case "drill":
            QuestData.Drill dr = data.drill(ev.id);
            if (dr == null || !state.place.equals(dr.place) || !dr.daily && !wants(ctx, state, ev)) {
               return false;
            }

            if (!errandWork(ctx, state, ev)) {
               payDrill(ctx, state, dr);
            }

            if (!creditEvent(ctx, state, ev)) {
               state.minutes = state.minutes + dr.minutes;
               note(state, "drill_free", dr.name, null);
            }
            break;
         case "kill":
            if (ctx.game) {
               return false;
            }

            QuestData.Quest hit = null;

            for (QuestData.Quest q : activeQuests(data, state)) {
               QuestData.Step st = currentStep(data, state, q.id);
               if (st != null && stepMatches(ctx, state, q.id, st, ev, 0)) {
                  hit = q;
                  break;
               }
            }

            if (hit == null) {
               return false;
            }

            QuestData.Step st = currentStep(data, state, hit.id);
            int lv = st.levels.get(state.quests.get(hit.id).count % st.levels.size());
            if (!ctx.game && !hit.errand()) {
               gainXp(ctx, state, LevelRules.killXp(ctx.stats, state.level, lv, data.enemy(st.enemy).kind), "kill:" + st.enemy);
            }

            if (st.item == null) {
               credit(ctx, state, hit);
            } else if (!ctx.game) {
               int attempt = ++state.quests.get(hit.id).count;
               if (trophyAt(state.seed, attempt, st.dropChance)) {
                  state.basket.merge(st.item, 1, Integer::sum);
               }
            }
            break;
         default:
            if (!EVENT_STEPS.contains(ev.type)) {
               return false;
            }

            if (ev.type.equals("open_journal")) {
               state.journalOpened = true;
            }

            if (!creditEvent(ctx, state, ev) && !Set.of("open_journal", "eat", "spend_points").contains(ev.type)) {
               return false;
            }
      }

      refresh(ctx, state);
      if (ev.type.equals("travel") || ev.type.equals("wait") || ev.type.equals("sleep")) {
         rollEvent(ctx, state);
      }

      return true;
   }

   public static void slept(QuestRules.Ctx ctx, QuestState state) {
      creditEvent(ctx, state, new QuestRules.Event("sleep"));
      refresh(ctx, state);
      rollEvent(ctx, state);
   }

   public static void clock(QuestRules.Ctx ctx, QuestState state, int hour, int days) {
      state.hour = hour;

      for (int i = 0; i < days; i++) {
         newDay(ctx, state);
      }

      refresh(ctx, state);
      rollEvent(ctx, state);
   }

   static boolean wants(QuestRules.Ctx ctx, QuestState state, QuestRules.Event ev) {
      for (QuestData.Quest q : activeQuests(ctx.data, state)) {
         QuestData.Step st = currentStep(ctx.data, state, q.id);
         if (st != null && stepMatches(ctx, state, q.id, st, ev, 0)) {
            return true;
         }
      }

      return false;
   }

   private static boolean errandWork(QuestRules.Ctx ctx, QuestState state, QuestRules.Event ev) {
      List<QuestData.Quest> asking = activeQuests(ctx.data, state).stream().filter(q -> {
         QuestData.Step st = currentStep(ctx.data, state, q.id);
         return st != null && stepMatches(ctx, state, q.id, st, ev, 0);
      }).toList();
      return !asking.isEmpty() && asking.stream().allMatch(QuestData.Quest::errand);
   }

   private static boolean creditEvent(QuestRules.Ctx ctx, QuestState state, QuestRules.Event ev) {
      boolean any = false;

      for (QuestData.Quest q : activeQuests(ctx.data, state)) {
         QuestData.Step st = currentStep(ctx.data, state, q.id);
         if (st != null && stepMatches(ctx, state, q.id, st, ev, 0)) {
            credit(ctx, state, q);
            any = true;
         }
      }

      return any;
   }

   @Nullable
   public static String cannotSleep(QuestRules.Ctx ctx, QuestState state) {
      QuestData.SleepRules r = ctx.data.rules.sleep;
      if (!state.place.equals(r.place)) {
         return ctx.data.ui.get("sleep_where");
      } else {
         return restHours(ctx.data, state.hour) ? null : ctx.data.ui.get("wait_rest");
      }
   }

   public static double drillLeft(QuestRules.Ctx ctx, QuestState state) {
      double cap = ctx.stats.xp().trainingDailyEnemies();
      return state.drillDay == state.day ? Math.max(0.0, cap - state.drillUsed) : cap;
   }

   private static void payDrill(QuestRules.Ctx ctx, QuestState state, QuestData.Drill dr) {
      double left = drillLeft(ctx, state);
      if (state.drillDay != state.day) {
         state.drillDay = state.day;
         state.drillUsed = 0.0;
      }

      double pay = Math.min(dr.enemies, left);
      state.drillUsed += pay;
      gainXp(ctx, state, enemyWorth(ctx, state, pay), "drill:" + dr.id);
   }

   private static void arrive(QuestRules.Ctx ctx, QuestState state) {
      QuestData.Place p = ctx.data.place(state.place);
      if (state.visited.putIfAbsent(p.id, true) == null && p.explore) {
         gainXp(ctx, state, enemyWorth(ctx, state, 1.0), "explore:" + p.id);
      }

      for (QuestData.Quest q : ctx.data.quests) {
         QuestData.Trigger t = q.trigger;
         if (q.kind.equals("hidden")
            && t.type.equals("reach")
            && t.anchor == null
            && p.id.equals(t.place)
            && inWindow(ctx.data, state, windows(t.window, null))) {
            discover(ctx, state, q.id);
         }
      }
   }

   public static List<QuestRules.Mark> npcMarks(QuestRules.Ctx ctx, QuestState state) {
      List<QuestRules.Mark> out = new ArrayList<>();

      for (QuestData.Npc n : ctx.data.npcs) {
         QuestData.Quest q = talkQuest(ctx, state, n.id, null);
         if (q != null) {
            out.add(new QuestRules.Mark(n.id, currentStep(ctx.data, state, q.id).place, q.id, q.kind.equals("main")));
         } else if (n.idle != null && inWindow(ctx.data, state, n.windows)) {
            out.add(new QuestRules.Mark(n.id, n.home, null, false));
         }
      }

      return out;
   }

   @Nullable
   private static QuestData.Quest talkQuest(QuestRules.Ctx ctx, QuestState state, String npc, @Nullable String place) {
      QuestData.Quest preferred = null;

      for (QuestData.Quest q : activeQuests(ctx.data, state)) {
         if (!q.kind.equals("main") || !finishingSide(ctx, state)) {
            QuestData.Step st = currentStep(ctx.data, state, q.id);
            if (st != null
               && !RoadDays.waiting(state, q, st)
               && st.type.equals("talk")
               && npc.equals(st.npc)
               && (place == null || place.equals(st.place))
               && talkOpen(ctx.data, state, state.quests.get(q.id), st, state.hour)) {
               if (q.id.equals(state.tracked)) {
                  return q;
               }

               if (preferred == null) {
                  preferred = q;
               }
            }
         }
      }

      return preferred;
   }

   @Nullable
   public static QuestRules.Box openDialogue(QuestRules.Ctx ctx, QuestState state, String npc) {
      QuestData.Npc n = ctx.data.npc(npc);
      if (n == null) {
         return null;
      } else {
         QuestData.Quest q = talkQuest(ctx, state, npc, state.place);
         String dialogue = q != null
            ? currentStep(ctx.data, state, q.id).dialogue
            : (n.home.equals(state.place) && inWindow(ctx.data, state, n.windows) ? n.idle : null);
         if (dialogue == null) {
            return null;
         } else {
            QuestState.Session s = new QuestState.Session();
            s.token = ++state.tokenSeq;
            s.npc = npc;
            s.dialogue = dialogue;
            s.node = ctx.data.dialogues.get(dialogue).start;
            s.quest = q == null ? null : q.id;
            s.stepIndex = q == null ? -1 : state.quests.get(q.id).step;
            s.trainingOffer = q != null && !q.kind.equals("main") && guidedInterval(ctx, state);
            state.session = s;
            return dialogueBox(ctx, state);
         }
      }
   }

   private static boolean condOk(QuestRules.Ctx ctx, QuestState state, QuestData.Condition c) {
      String var3 = c.type;

      return switch (var3) {
         case "flag" -> state.flags.getOrDefault(c.flag, false);
         case "notFlag" -> !state.flags.getOrDefault(c.flag, false);
         case "questDone" -> isDone(state, c.quest);
         case "questNotStarted" -> !state.quests.containsKey(c.quest);
         case "trustAtLeast" -> state.trust.getOrDefault(c.npc, 0) >= c.value;
         case "monthAtLeast" -> state.month >= ctx.data.month(c.month);
         default -> false;
      };
   }

   private static boolean all(QuestRules.Ctx ctx, QuestState state, @Nullable List<QuestData.Condition> list) {
      return list == null || list.stream().allMatch(c -> condOk(ctx, state, c));
   }

   public static String textOf(QuestRules.Ctx ctx, QuestState state, @Nullable List<QuestData.Alt> alts, String text) {
      if (alts != null) {
         for (QuestData.Alt a : alts) {
            if (all(ctx, state, a.conditions)) {
               return a.text;
            }
         }
      }

      return text;
   }

   @Nullable
   public static QuestRules.Box dialogueBox(QuestRules.Ctx ctx, QuestState state) {
      QuestState.Session s = state.session;
      if (s == null) {
         return null;
      } else {
         QuestData.Node node = ctx.data.dialogues.get(s.dialogue).nodes.get(s.node);
         List<QuestRules.Option> replies = new ArrayList<>();
         if (node.replies != null) {
            for (int i = 0; i < node.replies.size(); i++) {
               if (all(ctx, state, node.replies.get(i).conditions)) {
                  replies.add(new QuestRules.Option(i, node.replies.get(i).text));
               }
            }
         } else {
            replies.add(new QuestRules.Option(0, ctx.data.ui.get(node.next != null ? "continue" : "farewell")));
         }

         return new QuestRules.Box(s.token, s.npc, node.speaker, textOf(ctx, state, node.alt, node.text), List.copyOf(replies));
      }
   }

   public static boolean reply(QuestRules.Ctx ctx, QuestState state, int token, int index) {
      QuestState.Session s = state.session;
      if (s != null && s.token == token && !dialogueBox(ctx, state).replies.stream().noneMatch(r -> r.index == index)) {
         if (s.quest != null && isActive(state, s.quest)) {
            QuestData.Step step = currentStep(ctx.data, state, s.quest);
            if (state.quests.get(s.quest).step != s.stepIndex
               || step == null
               || step.taken().entrySet().stream().anyMatch(e -> state.basket.getOrDefault(e.getKey(), 0) < e.getValue())) {
               state.session = null;
               refresh(ctx, state);
               return false;
            }
         }

         QuestData.Node node = ctx.data.dialogues.get(s.dialogue).nodes.get(s.node);
         String next = node.next;
         if (node.replies != null) {
            QuestData.Reply r = node.replies.get(index);
            if (r.decline) {
               state.session = null;
               if (guidedHage(ctx.data, state) && s.quest != null && !ctx.data.quest(s.quest).kind.equals("main")) {
                  state.quests.get(s.quest).declinedMonth = state.month;
                  if (s.quest.equals(state.tracked)) {
                     state.tracked = null;
                  }

                  if (s.quest.equals(state.trainingSide)) {
                     state.trainingSide = null;
                  }

                  refresh(ctx, state);
               }

               return true;
            }

            if (r.actions != null) {
               r.actions.forEach(a -> runAction(ctx, state, a));
            }

            next = r.next;
         }

         if (next != null) {
            s.node = next;
            return true;
         } else {
            state.session = null;
            if (s.quest != null && isActive(state, s.quest) && state.quests.get(s.quest).step == s.stepIndex) {
               QuestData.Quest q = ctx.data.quest(s.quest);
               if (s.trainingOffer) {
                  state.trainingSide = q.id;
               }

               credit(ctx, state, q);
               QuestData.Step nextStep = currentStep(ctx.data, state, q.id);
               if (s.stepIndex == 0 && q.errand() && nextStep != null && nextStep.type.equals("cook") && state.tracked == null && !state.untracked) {
                  state.tracked = q.id;
                  state.waitDetour = mainWaiting(ctx, state, activeQuests(ctx.data, state));
               }
            }

            refresh(ctx, state);
            return true;
         }
      } else {
         return false;
      }
   }

   private static void runAction(QuestRules.Ctx ctx, QuestState state, QuestData.Action a) {
      String var3 = a.type;
      switch (var3) {
         case "setFlag":
            state.flags.put(a.flag, true);
            break;
         case "discover":
            discover(ctx, state, a.quest);
            break;
         case "trust":
            state.trust.merge(a.npc, a.add == 0 ? 1 : a.add, Integer::sum);
            break;
         case "giveItem":
            if (!state.items.contains(a.item)) {
               state.items.add(a.item);
            }
            break;
         case "race":
            note(state, "race_asked", null, null);
      }
   }

   public static int hash32(int a, int b) {
      int h = a ^ b * -1640531535;
      h = (h ^ h >>> 16) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      return h ^ h >>> 16;
   }

   public static double rand01(int seed, int n) {
      return Integer.toUnsignedLong(hash32(seed, n)) / 4.2949673E9F;
   }

   static boolean trophyAt(int seed, int attempt, double chance) {
      boolean drops = false;
      int i = 1;

      for (int dry = 0; i <= attempt; i++) {
         drops = EncounterRules.trophyDrops(chance, dry, rand01(seed, i));
         dry = drops ? 0 : dry + 1;
      }

      return drops;
   }

   static boolean betweenMainSteps(QuestRules.Ctx ctx, QuestState state) {
      return betweenMainSteps(ctx.data, state);
   }

   private static boolean betweenMainSteps(QuestData data, QuestState state) {
      for (QuestData.Quest q : activeQuests(data, state)) {
         if (q.kind.equals("main")) {
            QuestData.Step st = currentStep(data, state, q.id);
            if (state.quests.get(q.id).count > 0 || waypointOf(data, st).id.equals(state.place)) {
               return false;
            }
         }
      }

      return true;
   }

   public static boolean eventFightHeld(QuestData data, QuestState state, QuestData.Quest q, QuestData.Step st) {
      if (!q.kind.equals("event") || !st.type.equals("kill")) {
         return false;
      } else if (!betweenMainSteps(data, state)) {
         return true;
      } else {
         for (QuestData.Quest m : activeQuests(data, state)) {
            QuestData.Step ms = m.kind.equals("main") ? currentStep(data, state, m.id) : null;
            QuestData.Place wp = ms == null ? null : waypointOf(data, ms);
            if (ms != null && (st.place.equals(ms.place) || wp != null && wp.id.equals(st.place))) {
               return true;
            }
         }

         return false;
      }
   }

   public static List<QuestData.Quest> eventsEligible(QuestRules.Ctx ctx, QuestState state) {
      QuestData.Month m = currentMonth(ctx.data, state);
      if (!state.chapterDone && state.eventDay != state.day && ctx.data.part(m.part) >= ctx.data.part(ctx.data.rules.events.fromPart)) {
         QuestData.Place here = ctx.data.place(state.place);
         return (here == null || !here.dungeon) && betweenMainSteps(ctx, state)
            ? ctx.data
               .quests
               .stream()
               .filter(
                  q -> {
                     QuestState.Progress qs = state.quests.get(q.id);
                     return q.kind.equals("event")
                        && state.release.allows(q.id)
                        && q.months.contains(m.id)
                        && !isActive(state, q.id)
                        && !isDone(state, q.id)
                        && (qs == null || qs.declinedMonth != state.month)
                        && inWindow(ctx.data, state, windows(q.window, null));
                  }
               )
               .toList()
            : List.of();
      } else {
         return List.of();
      }
   }

   public static boolean eventWaiting(QuestRules.Ctx ctx, QuestState state) {
      return ctx.data.quests.stream().anyMatch(q -> q.kind.equals("event") && isActive(state, q.id) && state.day - state.quests.get(q.id).startDay() < 3);
   }

   @Nullable
   public static String rollEvent(QuestRules.Ctx ctx, QuestState state) {
      if (state.rollDay != state.day && !eventWaiting(ctx, state)) {
         List<QuestData.Quest> list = eventsEligible(ctx, state);
         if (list.isEmpty()) {
            return null;
         } else {
            state.rollDay = state.day;
            if (rand01(state.seed, state.day * 2) >= ctx.data.rules.events.chancePerDay) {
               return null;
            } else {
               QuestData.Quest q = list.get((int)Math.floor(rand01(state.seed, state.day * 2 + 1) * list.size()));
               state.eventDay = state.day;
               startQuest(state, q, "event_started");
               refresh(ctx, state);
               return q.id;
            }
         }
      } else {
         return null;
      }
   }

   public static boolean startEvent(QuestRules.Ctx ctx, QuestState state, String quest) {
      for (QuestData.Quest q : eventsEligible(ctx, state)) {
         if (q.id.equals(quest)) {
            state.eventDay = state.day;
            startQuest(state, q, "event_started");
            refresh(ctx, state);
            return true;
         }
      }

      return false;
   }

   @Nullable
   private static QuestRules.Wait gateWait(QuestRules.Ctx ctx, QuestState state) {
      return monthGate(ctx, state).trained && (state.hour < restFrom(ctx.data) || state.sleptAhead)
         ? restWait(ctx.data, state.sleptAhead ? "rested" : "wait_rest")
         : null;
   }

   @Nullable
   static QuestRules.RestObjective mainRest(QuestRules.Ctx ctx, QuestState state) {
      if (!state.started || state.chapterDone || state.montage != null || state.release.pending(state)) {
         return null;
      } else if (guidedInterval(ctx, state)) {
         return null;
      } else {
         QuestData data = ctx.data;
         QuestData.Quest main = activeQuests(data, state).stream().filter(q -> q.kind.equals("main")).findFirst().orElse(null);
         QuestRules.Wait wait;
         String openText;
         if (main == null) {
            if (!monthGate(ctx, state).trained) {
               return null;
            }

            wait = gateWait(ctx, state);
            openText = data.ui.get("month_gate");
         } else {
            QuestData.Step step = currentStep(data, state, main.id);
            if (step == null || !step.type.equals("sleep")) {
               return null;
            }

            wait = waitOf(data, state, state.quests.get(main.id), step);
            openText = textOf(ctx, state, step.alt, step.text);
         }

         boolean tomorrow = wait != null && wait.hint.equals(data.ui.get("rested"));
         return new QuestRules.RestObjective(
            main == null ? null : main.id,
            wait == null ? openText : data.ui.get(tomorrow ? "rest_next_evening" : "rest_this_evening"),
            wait == null ? null : wait.hour,
            tomorrow
         );
      }
   }

   private static boolean waits(QuestData data, QuestState state, QuestData.Quest q) {
      QuestData.Step st = currentStep(data, state, q.id);
      return st != null && waitOf(data, state, state.quests.get(q.id), st) != null;
   }

   private static boolean mainWaiting(QuestRules.Ctx ctx, QuestState state, List<QuestData.Quest> active) {
      if (!state.chapterDone && state.montage == null && !state.release.pending(state)) {
         List<QuestData.Quest> main = active.stream().filter(q -> q.kind.equals("main")).toList();
         if (!guidedHage(ctx.data, state)) {
            return main.isEmpty() ? gateWait(ctx, state) != null : main.stream().allMatch(q -> waits(ctx.data, state, q));
         } else {
            return finishingSide(ctx, state)
               || (
                  main.isEmpty()
                     ? monthGate(ctx, state).trained
                     : main.stream()
                        .allMatch(
                           q -> {
                              QuestData.Step step = currentStep(ctx.data, state, q.id);
                              return waits(ctx.data, state, q)
                                 || step != null && (step.type.equals("day_passed") || step.type.equals("level_at_least") && state.level < step.level);
                           }
                        )
               );
         }
      } else {
         return false;
      }
   }

   static boolean guidedHage(QuestData data, QuestState state) {
      return data.rules.guidedTraining && !state.chapterDone && !isDone(state, "prelude/sep_sendoff");
   }

   private static boolean finishingSide(QuestRules.Ctx ctx, QuestState state) {
      return guidedHage(ctx.data, state) && state.trainingSide != null && isActive(state, state.trainingSide);
   }

   public static boolean guidedInterval(QuestRules.Ctx ctx, QuestState state) {
      return guidedHage(ctx.data, state) && mainWaiting(ctx, state, activeQuests(ctx.data, state));
   }

   private static void restoreGuidance(QuestRules.Ctx ctx, QuestState state) {
      if (guidedHage(ctx.data, state) && !state.guidanceInitialized) {
         state.guidanceInitialized = true;
         QuestState.Progress progress = state.quests.get(state.tracked);
         QuestData.Quest quest = state.tracked == null ? null : ctx.data.quest(state.tracked);
         if (quest == null || quest.kind.equals("main") || progress == null || !progress.active() || progress.step <= 0 && progress.count <= 0) {
            if (state.tracked == null) {
               String month = currentMonth(ctx.data, state).id;
               List<QuestData.Quest> accepted = activeQuests(ctx.data, state)
                  .stream()
                  .filter(
                     q -> !q.kind.equals("main")
                        && (month.equals(q.month) || q.errand())
                        && "talk".equals(q.steps.getFirst().type)
                        && state.quests.get(q.id).step > 0
                  )
                  .toList();
               if (accepted.size() == 1) {
                  state.trainingSide = accepted.getFirst().id;
               }
            }
         } else {
            state.trainingSide = quest.id;
         }
      }
   }

   private static boolean reachable(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      QuestData.Step st = currentStep(ctx.data, state, q.id);
      return st != null
         && waypointOf(ctx.data, st) != null
         && !waits(ctx.data, state, q)
         && !RoadDays.waiting(state, q, st)
         && (!st.type.equals("level_at_least") || state.level >= st.level);
   }

   private static int waitPriority(QuestData.Quest q, String month, boolean late) {
      if (late && q.combatJob()) {
         if (month.equals(q.month) && q.kind.equals("side")) {
            return -3;
         } else {
            return q.errand() ? -2 : -1;
         }
      } else if (q.kind.equals("side")) {
         return month.equals(q.month) ? 0 : 1;
      } else {
         return q.errand() ? 2 : 3;
      }
   }

   @Nullable
   private static QuestRules.Suggestion discoverLead(QuestRules.Ctx ctx, QuestState state, String qid) {
      QuestData data = ctx.data;
      QuestData.Quest q = data.quest(qid);
      if (q != null && q.kind.equals("hidden") && !state.quests.containsKey(q.id) && !isDone(state, q.id)) {
         if (data.month(q.month) > state.month) {
            return null;
         } else if (!q.prereqs().stream().allMatch(p -> isDone(state, p))) {
            return null;
         } else {
            QuestData.Trigger t = q.trigger;
            if (t == null) {
               return null;
            } else if ("reach".equals(t.type)) {
               if (t.window != null && !inWindow(data, state, List.of(t.window))) {
                  return null;
               } else {
                  QuestData.Place target = data.place(t.place);
                  return target == null
                     ? null
                     : new QuestRules.Suggestion("discover:" + q.id, "wait", q.title, t.hint != null ? t.hint : q.summary, target, null);
               }
            } else if ("dialogue".equals(t.type)) {
               QuestData.Npc person = data.npc(t.npc);
               if (person != null && inWindow(data, state, person.windows)) {
                  QuestData.Place target = data.place(person.home);
                  return target == null
                     ? null
                     : new QuestRules.Suggestion("discover:" + q.id, "wait", q.title, t.hint != null ? t.hint : q.summary, target, person.name);
               } else {
                  return null;
               }
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   public static List<QuestRules.Suggestion> waiting(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data;
      List<QuestData.Quest> active = activeQuests(data, state);
      if (!mainWaiting(ctx, state, active)) {
         return List.of();
      } else {
         List<QuestRules.Suggestion> out = new ArrayList<>();
         String month = currentMonth(data, state).id;
         boolean guided = guidedHage(data, state);
         active.stream()
            .filter(
               q -> !q.kind.equals("main")
                  && reachable(ctx, state, q)
                  && (!guided || state.quests.get(q.id).declinedMonth != state.month && !isDone(state, q.id) && state.quests.get(q.id).completions == 0)
            )
            .sorted(
               Comparator.comparingInt(
                  q -> {
                     if (guided && q.id.equals(state.trainingSide)) {
                        return -10;
                     } else {
                        return guided && month.equals(q.month) && q.steps.stream().anyMatch(s -> s.drill != null && s.drill.startsWith("spar_"))
                           ? -3
                           : waitPriority(q, month, lateHage(data, state) || guided && state.month >= data.month("may"));
                     }
                  }
               )
            )
            .limit(2L)
            .forEach(
               q -> {
                  QuestData.Step step = currentStep(data, state, q.id);
                  QuestData.Crop missing = missing(data, state, step);
                  out.add(
                     new QuestRules.Suggestion(
                        q.id,
                        q.kind,
                        q.title,
                        q.summary,
                        missing != null ? data.place(missing.field) : waypointOf(data, step),
                        step.type.equals("talk") ? data.npc(step.npc).name : null
                     )
                  );
               }
            );
         if (guided) {
            if (out.size() < 2) {
               data.quests.stream().filter(q -> q.kind.equals("hidden")).sorted(Comparator.comparingInt(q -> month.equals(q.month) ? 0 : 1)).forEach(q -> {
                  if (out.size() < 2) {
                     QuestRules.Suggestion lead = discoverLead(ctx, state, q.id);
                     if (lead != null) {
                        out.add(lead);
                     }
                  }
               });
            }

            return List.copyOf(out);
         } else {
            if (drillLeft(ctx, state) > 0.0) {
               data.drills
                  .stream()
                  .filter(x -> x.daily)
                  .findFirst()
                  .ifPresent(x -> out.add(new QuestRules.Suggestion("drill:" + x.id, "wait", x.name, data.ui.get("drill_pays"), data.place(x.place), null)));
            }

            QuestData.Place here = data.place(state.place) != null ? data.place(state.place) : data.place(data.rules.sleep.place);
            data.crops.stream().min(Comparator.comparingDouble(c -> {
               QuestData.Place p = data.place(c.field);
               return (p.x - here.x) * (p.x - here.x) + (p.z - here.z) * (p.z - here.z);
            })).ifPresent(c -> out.add(stockUp(data, c)));
            return List.copyOf(out.subList(0, Math.min(3, out.size())));
         }
      }
   }

   private static QuestRules.Suggestion stockUp(QuestData data, QuestData.Crop crop) {
      return new QuestRules.Suggestion("row:" + crop.id, "wait", crop.stockTitle, data.ui.get("stock_food"), data.place(crop.field), null);
   }

   static boolean detourAvailable(QuestRules.Ctx ctx, QuestState state) {
      if (state.tracked == null || !mainWaiting(ctx, state, activeQuests(ctx.data, state))) {
         return false;
      } else if (finishingSide(ctx, state) && state.tracked.equals(state.trainingSide)) {
         return true;
      } else if (state.tracked.startsWith("discover:")) {
         return guidedHage(ctx.data, state) && discoverLead(ctx, state, state.tracked.substring(9)) != null;
      } else {
         QuestData.Quest q = ctx.data.quest(state.tracked);
         return q != null ? isActive(state, q.id) && reachable(ctx, state, q) : activity(ctx, state) != null;
      }
   }

   static void track(QuestRules.Ctx ctx, QuestState state, String choice) {
      boolean detour = choice.startsWith("wait:");
      String id = detour ? choice.substring(5) : choice;
      boolean suggested = detour || id.startsWith("drill:") || id.startsWith("row:") || id.startsWith("discover:");
      if (suggested ? !waiting(ctx, state).stream().noneMatch(w -> w.id.equals(id)) : id.isEmpty() || isActive(state, id) && ctx.data.quest(id) != null) {
         state.untracked = false;
         state.tracked = id.isEmpty() ? null : id;
         QuestData.Quest choiceQuest = id.isEmpty() ? null : ctx.data.quest(id);
         boolean resume = finishingSide(ctx, state) && (id.isEmpty() || choiceQuest != null && choiceQuest.kind.equals("main"));
         if (resume) {
            state.trainingSide = null;
         }

         state.waitDetour = suggested || guidedInterval(ctx, state) && choiceQuest != null && !choiceQuest.kind.equals("main");
         if (resume) {
            refresh(ctx, state);
         }
      }
   }

   static void untrack(QuestState state) {
      state.untracked = true;
      state.tracked = null;
      state.waitDetour = false;
   }

   @Nullable
   static QuestRules.Suggestion waitLead(QuestRules.Ctx ctx, QuestState state, QuestRules.Tracker t) {
      return t.step() != null && t.step().startsWith("discover:") ? discoverLead(ctx, state, t.step().substring(9)) : activity(ctx, state);
   }

   @Nullable
   static QuestRules.Suggestion activity(QuestRules.Ctx ctx, QuestState state) {
      if (guidedHage(ctx.data, state)) {
         return null;
      } else {
         String id = state.tracked == null ? "" : state.tracked;
         QuestData.Drill dr = id.startsWith("drill:") ? ctx.data.drill(id.substring(6)) : null;
         QuestData.Crop crop = id.startsWith("row:") ? ctx.data.crop(id.substring(4)) : null;
         if ((dr != null || crop != null) && !waiting(ctx, state).isEmpty() && (dr == null || !(drillLeft(ctx, state) <= 0.0))) {
            return dr != null
               ? new QuestRules.Suggestion(id, "wait", dr.name, ctx.data.ui.get("drill_pays"), ctx.data.place(dr.place), null)
               : stockUp(ctx.data, crop);
         } else {
            return null;
         }
      }
   }

   public static QuestRules.Tracker tracker(QuestRules.Ctx ctx, QuestState state) {
      QuestRules.Suggestion at = activity(ctx, state);
      if (at != null) {
         return new QuestRules.Tracker(null, at.id, "wait", at.text, null, 0, 0, at.place, null, 0, null, 0);
      } else {
         if (state.tracked != null && state.tracked.startsWith("discover:") && guidedHage(ctx.data, state)) {
            QuestRules.Suggestion disc = discoverLead(ctx, state, state.tracked.substring(9));
            if (disc != null) {
               return new QuestRules.Tracker(null, disc.id, "wait", disc.text, null, 0, 0, disc.place, null, 0, null, 0);
            }
         }

         QuestData.Quest selected = state.tracked == null ? null : ctx.data.quest(state.tracked);
         return selected == null || !isActive(state, selected.id) || selected.kind.equals("main") && guidedInterval(ctx, state)
            ? mainTracker(ctx, state)
            : questTracker(ctx, state, selected);
      }
   }

   static QuestRules.Tracker mainTracker(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data;
      if (state.release.pending(state)) {
         String last = respawnPlace(data, state);
         return new QuestRules.Tracker(
            null, null, "release", state.release.message(), null, 0, 0, data.place(last == null ? data.rules.endPlace : last), null, 0, null, 0
         );
      } else if (guidedInterval(ctx, state)) {
         if (finishingSide(ctx, state)) {
            return questTracker(ctx, state, data.quest(state.trainingSide));
         } else {
            List<QuestRules.Suggestion> leads = waiting(ctx, state);
            if (!leads.isEmpty()) {
               QuestRules.Suggestion first = leads.getFirst();
               return first.id.startsWith("discover:")
                  ? new QuestRules.Tracker(null, first.id, "wait", first.text, null, 0, 0, first.place, null, 0, null, 0)
                  : questTracker(ctx, state, data.quest(first.id));
            } else {
               QuestData.Place here = data.place(state.place);
               QuestData.Place fallback = data.place("well") != null ? data.place("well") : data.place(data.rules.sleep.place);
               return new QuestRules.Tracker(
                  null, null, "explore", "blockclover.quest.guidance.explore", null, 0, 0, here != null ? here : fallback, null, 0, null, 0
               );
            }
         }
      } else {
         if (isDone(state, "journey/kikka_gate")) {
            QuestData.Quest gate = data.quest("journey/kikka_gate");
            if (gate != null) {
               int minutes = RoadDays.examWait(state);
               boolean low = minutes == 0 && state.level < gate.examLevel;
               return new QuestRules.Tracker(
                  null,
                  null,
                  null,
                  "blockclover.road.arrived",
                  null,
                  0,
                  0,
                  waypointOf(data, gate.steps.getLast()),
                  minutes > 0 ? "blockclover.road.wait.exam" : (low ? "blockclover.road.level.exam" : "blockclover.road.ready.exam"),
                  low ? gate.examLevel : minutes,
                  null,
                  0
               );
            }
         }

         if (state.chapterDone && data.quests.stream().noneMatch(qx -> qx.roadFlag != null && isActive(state, qx.id))) {
            return new QuestRules.Tracker(null, null, null, data.ui.get("chapter_end"), null, 0, 0, data.place(data.rules.endPlace), null, 0, null, 0);
         } else {
            QuestData.Quest q = activeQuests(data, state).stream().filter(x -> x.kind.equals("main")).findFirst().orElse(null);
            if (q == null) {
               boolean trained = monthGate(ctx, state).trained;
               QuestRules.Wait rest = gateWait(ctx, state);
               return new QuestRules.Tracker(
                  null,
                  null,
                  null,
                  data.ui.get(trained ? "month_gate" : "month_gate_training"),
                  trained ? null : data.quest(currentMonth(data, state).closesOn).title,
                  0,
                  0,
                  data.place(data.rules.sleep.place),
                  rest == null ? null : rest.hint,
                  0,
                  rest,
                  0
               );
            } else {
               return questTracker(ctx, state, q);
            }
         }
      }
   }

   static String objectiveText(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q, QuestData.Step st) {
      return "prelude/sep_sendoff".equals(q.id) && "s6".equals(st.id) && !state.release.allows("journey/forest_kin")
         ? "blockclover.release.sendoff"
         : textOf(ctx, state, st.alt, st.text);
   }

   private static QuestRules.Tracker questTracker(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q) {
      QuestData data = ctx.data;
      QuestState.Progress qs = state.quests.get(q.id);
      QuestData.Step st = q.steps.get(qs.step);
      if (RoadDays.waiting(state, q, st)) {
         return new QuestRules.Tracker(
            q.id,
            st.id,
            st.type,
            st.text,
            null,
            0,
            st.of(),
            waypointOf(data, st),
            "blockclover.road.wait.day",
            RoadDays.minutes(state, q),
            null,
            q.suggestedLevel
         );
      } else {
         QuestRules.Wait wait = waitOf(data, state, qs, st);
         String hint = wait != null ? wait.hint : (eventFightHeld(data, state, q, st) ? st.heldHint : st.waypoint.hint);
         int arg = 0;
         if (st.type.equals("level_at_least") && state.level < st.level) {
            hint = data.ui.get("needs_level");
            arg = st.level;
         }

         QuestData.Crop lack = missing(data, state, st);
         return new QuestRules.Tracker(
            q.id,
            st.id,
            st.type,
            lack != null ? lack.hint : objectiveText(ctx, state, q, st),
            null,
            countOf(state, qs, st),
            st.displayGoal(),
            lack != null ? data.place(lack.field) : waypointOf(data, st),
            hint,
            arg,
            wait,
            q.suggestedLevel
         );
      }
   }

   public record Box(int token, String npc, String speaker, String text, List<QuestRules.Option> replies) {
   }

   public record Ctx(QuestData data, StatsTable stats, boolean game, @Nullable Pace pace) {
      public Ctx(QuestData data, StatsTable stats, boolean game) {
         this(data, stats, game, null);
      }
   }

   public record Event(String type, @Nullable String id, boolean mana, @Nullable String quest, @Nullable String step) {
      public Event(String type, @Nullable String id, boolean mana) {
         this(type, id, mana, null, null);
      }

      public Event(String type) {
         this(type, null, false);
      }

      public Event(String type, @Nullable String id) {
         this(type, id, false);
      }
   }

   record FieldObjective(QuestData.Quest quest, QuestData.Step step) {
   }

   public record Gate(boolean trained, boolean days, boolean open) {
   }

   public record Mark(String npc, String place, @Nullable String quest, boolean main) {
   }

   public record Option(int index, String text) {
   }

   public record RestObjective(@Nullable String quest, String text, @Nullable Integer hour, boolean tomorrow) {
   }

   public record Suggestion(String id, String kind, String title, String text, QuestData.Place place, @Nullable String npc) {
   }

   public record Tracker(
      @Nullable String quest,
      @Nullable String step,
      @Nullable String type,
      String text,
      @Nullable String textArg,
      int count,
      int of,
      QuestData.Place place,
      @Nullable String hint,
      int hintArg,
      @Nullable QuestRules.Wait opens,
      int suggestedLevel
   ) {
   }

   public record Wait(String hint, @Nullable String who, @Nullable String when, int hour) {
   }
}
