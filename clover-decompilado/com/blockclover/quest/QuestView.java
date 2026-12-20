package com.blockclover.quest;

import com.blockclover.loot.LootSlot;
import com.blockclover.loot.RewardLoot;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.RoadTrinkets.Source;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.YardTargetProgress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record QuestView(
   boolean started,
   @Nullable String offer,
   @Nullable String offerTitle,
   boolean untracked,
   @Nullable QuestView.TrackerView tracker,
   List<QuestView.Entry> journal,
   String month,
   int monthIndex,
   int day,
   String periodId,
   String period,
   @Nullable QuestView.MontageView montage,
   List<QuestView.MarkView> marks,
   boolean chapterDone,
   List<String> items,
   List<QuestView.WaitView> waiting,
   @Nullable QuestRules.RestObjective mainRest,
   @Nullable QuestView.TrackerView journalWait,
   boolean guidedTraining,
   Map<String, Integer> yardFaces
) {
   public static final QuestView EMPTY = new QuestView(false, null, null, false, null, List.of(), "", 0, 0, "", "", null, List.of(), false, List.of());

   public QuestView(
      boolean started,
      @Nullable String offer,
      @Nullable String offerTitle,
      boolean untracked,
      @Nullable QuestView.TrackerView tracker,
      List<QuestView.Entry> journal,
      String month,
      int monthIndex,
      int day,
      String periodId,
      String period,
      @Nullable QuestView.MontageView montage,
      List<QuestView.MarkView> marks,
      boolean chapterDone,
      List<String> items,
      List<QuestView.WaitView> waiting,
      QuestRules.RestObjective mainRest,
      @Nullable QuestView.TrackerView journalWait,
      boolean guidedTraining,
      Map<String, Integer> yardFaces
   ) {
      yardFaces = yardFaces == null ? Map.of() : Map.copyOf(yardFaces);
      this.started = started;
      this.offer = offer;
      this.offerTitle = offerTitle;
      this.untracked = untracked;
      this.tracker = tracker;
      this.journal = journal;
      this.month = month;
      this.monthIndex = monthIndex;
      this.day = day;
      this.periodId = periodId;
      this.period = period;
      this.montage = montage;
      this.marks = marks;
      this.chapterDone = chapterDone;
      this.items = items;
      this.waiting = waiting;
      this.mainRest = mainRest;
      this.journalWait = journalWait;
      this.guidedTraining = guidedTraining;
      this.yardFaces = yardFaces;
   }

   public QuestView(
      boolean started,
      @Nullable String offer,
      @Nullable String offerTitle,
      boolean untracked,
      @Nullable QuestView.TrackerView tracker,
      List<QuestView.Entry> journal,
      String month,
      int monthIndex,
      int day,
      String periodId,
      String period,
      @Nullable QuestView.MontageView montage,
      List<QuestView.MarkView> marks,
      boolean chapterDone,
      List<String> items,
      List<QuestView.WaitView> waiting,
      @Nullable QuestRules.RestObjective mainRest,
      @Nullable QuestView.TrackerView journalWait
   ) {
      this(
         started,
         offer,
         offerTitle,
         untracked,
         tracker,
         journal,
         month,
         monthIndex,
         day,
         periodId,
         period,
         montage,
         marks,
         chapterDone,
         items,
         waiting,
         mainRest,
         journalWait,
         false,
         Map.of()
      );
   }

   public QuestView(
      boolean started,
      @Nullable String offer,
      @Nullable String offerTitle,
      boolean untracked,
      @Nullable QuestView.TrackerView tracker,
      List<QuestView.Entry> journal,
      String month,
      int monthIndex,
      int day,
      String periodId,
      String period,
      @Nullable QuestView.MontageView montage,
      List<QuestView.MarkView> marks,
      boolean chapterDone,
      List<String> items,
      List<QuestView.WaitView> waiting,
      @Nullable QuestRules.RestObjective mainRest
   ) {
      this(
         started,
         offer,
         offerTitle,
         untracked,
         tracker,
         journal,
         month,
         monthIndex,
         day,
         periodId,
         period,
         montage,
         marks,
         chapterDone,
         items,
         waiting,
         mainRest,
         null
      );
   }

   public QuestView(
      boolean started,
      @Nullable String offer,
      @Nullable String offerTitle,
      boolean untracked,
      @Nullable QuestView.TrackerView tracker,
      List<QuestView.Entry> journal,
      String month,
      int monthIndex,
      int day,
      String periodId,
      String period,
      @Nullable QuestView.MontageView montage,
      List<QuestView.MarkView> marks,
      boolean chapterDone,
      List<String> items,
      List<QuestView.WaitView> waiting
   ) {
      this(started, offer, offerTitle, untracked, tracker, journal, month, monthIndex, day, periodId, period, montage, marks, chapterDone, items, waiting, null);
   }

   public QuestView(
      boolean started,
      @Nullable String offer,
      @Nullable String offerTitle,
      boolean untracked,
      @Nullable QuestView.TrackerView tracker,
      List<QuestView.Entry> journal,
      String month,
      int monthIndex,
      int day,
      String periodId,
      String period,
      @Nullable QuestView.MontageView montage,
      List<QuestView.MarkView> marks,
      boolean chapterDone,
      List<String> items
   ) {
      this(
         started, offer, offerTitle, untracked, tracker, journal, month, monthIndex, day, periodId, period, montage, marks, chapterDone, items, List.of(), null
      );
   }

   static QuestView of(QuestRules.Ctx ctx, QuestState state) {
      QuestData data = ctx.data();
      QuestData.Month month = QuestRules.currentMonth(data, state);
      boolean road = state.started
         && state.release.allows("journey/forest_kin")
         && data.quest("journey/forest_kin") != null
         && QuestRules.isDone(state, "prelude/sep_sendoff");
      String period = QuestRules.periodOf(data, state.hour);
      String periodName = data.periods.stream().filter(p -> p.id.equals(period)).findFirst().orElseThrow().name;
      if (!state.started) {
         QuestData.Quest open = QuestServiceRules.opening(data, state);
         List<QuestView.MarkView> marks = open != null && open.giver != null
            ? List.of(new QuestView.MarkView(open.giver, data.npc(open.giver).name, open.id, true, true))
            : List.of();
         return new QuestView(
            false,
            open == null ? null : open.id,
            open == null ? null : open.title,
            state.untracked,
            null,
            List.of(),
            month.name,
            state.month,
            state.day,
            period,
            periodName,
            null,
            marks,
            false,
            List.of()
         );
      } else {
         boolean guidedTraining = data.rules.guidedTraining && !road;
         boolean interval = guidedTraining && QuestRules.guidedInterval(ctx, state);
         List<QuestView.Entry> journal = new ArrayList<>();

         for (QuestData.Quest q : data.quests) {
            if (state.release.allows(q.id)) {
               QuestState.Progress qs = state.quests.get(q.id);
               if (qs != null && (!q.errand() || qs.active()) && (!interval || !qs.active() || !q.kind.equals("main"))) {
                  journal.add(entry(ctx, state, q, qs));
               }
            }
         }

         List<String> kinds = QuestRules.KIND_ORDER;
         List<QuestView.Entry> open = journal.stream()
            .filter(e -> e.status.equals("active"))
            .sorted(Comparator.comparingInt(e -> kinds.indexOf(e.kind)))
            .toList();
         List<QuestView.Entry> closed = new ArrayList<>(journal.stream().filter(e -> !e.status.equals("active")).toList());
         Collections.reverse(closed);
         List<QuestView.Entry> ordered = new ArrayList<>(open);
         ordered.addAll(closed);
         List<QuestView.MarkView> marks = QuestRules.npcMarks(ctx, state)
            .stream()
            .filter(m -> !interval || !m.main())
            .map(m -> new QuestView.MarkView(m.npc(), data.npc(m.npc()).name, m.quest(), m.main(), false))
            .toList();
         QuestState.Montage card = state.montage;
         QuestView.MontageView montage = card == null
            ? null
            : new QuestView.MontageView(
               data.months.get(data.month(card.month())).name,
               card.card(),
               card.xp(),
               card.levels(),
               card.points(),
               card.days(),
               card.minutes(),
               data.quests
                  .stream()
                  .filter(qx -> card.month().equals(qx.month) && QuestRules.isDone(state, qx.id))
                  .flatMap(qx -> data.pages(qx.id).stream())
                  .toList(),
               data.month(card.month()) == data.months.size() - 1
            );
         QuestRules.RestObjective rest = QuestRules.mainRest(ctx, state);
         boolean journalWait = state.release.pending(state)
            || rest != null && rest.quest() == null
            || data.quest("journey/kikka_gate") != null && QuestRules.isDone(state, "journey/kikka_gate");
         QuestView.TrackerView tracker = tracker(ctx, state);
         Map<String, Integer> yardFaces = YardTargetProgress.faces(state, YardTargetProgress.active(data, state), tracker == null ? null : tracker.step());
         return new QuestView(
            true,
            null,
            null,
            state.untracked,
            tracker,
            List.copyOf(ordered),
            road ? "blockclover.road.chapter" : month.name,
            state.month,
            road ? RoadDays.day(state) : state.day,
            period,
            periodName,
            montage,
            marks,
            road ? state.release.allows("journey/kikka_gate") && QuestRules.isDone(state, "journey/kikka_gate") : state.chapterDone,
            state.items.stream().map(data::item).filter(Objects::nonNull).map(i -> i.name).toList(),
            QuestRules.waiting(ctx, state).stream().map(w -> new QuestView.WaitView(w.id(), w.kind(), w.title(), w.text(), w.place().name, w.npc())).toList(),
            rest,
            journalWait ? tracker(ctx, state, QuestRules.mainTracker(ctx, state)) : null,
            guidedTraining,
            yardFaces
         );
      }
   }

   @Nullable
   static QuestView.TrackerView tracker(QuestRules.Ctx ctx, QuestState state) {
      return !state.untracked && state.started ? tracker(ctx, state, QuestRules.tracker(ctx, state)) : null;
   }

   private static QuestView.TrackerView tracker(QuestRules.Ctx ctx, QuestState state, QuestRules.Tracker t) {
      if ("wait".equals(t.type())) {
         QuestView.Counter counter = t.step().startsWith("drill:") ? drillCounter(state, t.step().substring(6), 0, 1) : null;
         QuestRules.Suggestion lead = QuestRules.waitLead(ctx, state, t);
         String title = lead != null ? lead.title() : t.text();
         return new QuestView.TrackerView(
            null, title, "wait", t.step(), t.text(), 0, 0, t.place().name, null, 0, null, false, 0, false, null, null, null, counter
         );
      } else {
         QuestData.Quest q = ctx.data().quest(t.quest());
         QuestData.Step st = q == null ? null : QuestRules.currentStep(ctx.data(), state, t.quest());
         boolean fight = st != null
            && (
               st.type.equals("road_fight")
                  || st.type.equals("kill")
                  || st.type.equals("field_deed")
                  || st.type.equals("drill") && st.drill.startsWith("spar_")
            );
         String destination = "release".equals(t.type()) ? "" : t.place().name;
         return new QuestView.TrackerView(
            t.quest(),
            q == null ? null : q.title,
            q == null ? null : q.kind,
            t.step(),
            t.text(),
            t.count(),
            t.of(),
            destination,
            t.hint(),
            t.hintArg(),
            t.opens() != null ? null : lost(ctx, state, q, t),
            waitingLevel(ctx, state, t),
            t.suggestedLevel(),
            fight,
            t.textArg(),
            t.opens(),
            tally(state, st),
            counter(state, st, t.count(), t.of())
         );
      }
   }

   @Nullable
   static QuestView.Counter counter(QuestState state, @Nullable QuestData.Step step, int count, int goal) {
      if (step == null) {
         return null;
      } else {
         if (step.drill != null) {
            QuestView.Counter drill = drillCounter(state, step.drill, count, goal);
            if (drill != null) {
               return drill;
            }
         }

         String unit;
         if (step.item != null) {
            unit = step.item;
         } else if (step.taken().size() == 1) {
            unit = "held";
         } else if (step.roadCargo) {
            unit = "cargo";
         } else if (step.retreatHealth > 0.0) {
            unit = "total";
         } else if (step.type.equals("kill") || step.type.equals("road_fight")) {
            unit = "kills";
         } else if (step.type.equals("gather")) {
            unit = "crops";
         } else if (step.drill != null && step.drill.startsWith("spar_")) {
            unit = "spars";
         } else if (step.type.equals("road_action") && step.meatGoal > 0) {
            unit = step.id.equals("hunt") ? "deer" : "meat";
         } else if (step.type.equals("road_action") && step.id.equals("gather")) {
            unit = "iron";
         } else {
            if (goal <= 1) {
               return null;
            }

            unit = "total";
         }

         return new QuestView.Counter(unit, count, goal, 1, 1);
      }
   }

   @Nullable
   private static QuestView.Counter drillCounter(QuestState state, String drill, int doneRounds, int rounds) {
      DrillRules.Spec spec = DrillRules.SPECS.get(drill);
      if (spec == null) {
         return null;
      } else {
         int hits = DrillRules.total(state.drillHits.getOrDefault(drill, Map.of()));
         return new QuestView.Counter(drill, Math.min(hits, spec.need()), spec.need(), Math.min(doneRounds + 1, rounds), rounds);
      }
   }

   @Nullable
   private static String lost(QuestRules.Ctx ctx, QuestState state, @Nullable QuestData.Quest q, QuestRules.Tracker t) {
      QuestData.Step st = q == null ? null : QuestRules.currentStep(ctx.data(), state, t.quest());
      QuestData.Npc giver = st == null ? null : ctx.data().npc(q.giver);
      return giver != null && !giver.id.equals(st.npc) && List.of("kill", "drill", "talk").contains(st.type) ? giver.name : null;
   }

   static boolean waitingLevel(QuestRules.Ctx ctx, QuestState state, QuestRules.Tracker t) {
      QuestData.Step st = QuestRules.currentStep(ctx.data(), state, t.quest());
      return st != null && st.type.equals("level_at_least") && state.level < st.level;
   }

   private static QuestView.Entry entry(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q, QuestState.Progress qs) {
      List<QuestView.StepView> steps = new ArrayList<>();
      String hint = q.hint;

      for (int i = 0; i < q.steps.size(); i++) {
         QuestData.Step st = q.steps.get(i);
         boolean done = qs.status.equals("done") || i < qs.step;
         if (done || qs.active() && i == qs.step) {
            QuestData.Crop missing = done ? null : QuestRules.missing(ctx.data(), state, st);
            if (!done) {
               QuestData.Place destination = missing == null ? QuestRules.waypointOf(ctx.data(), st) : ctx.data().place(missing.field);
               if (missing != null && destination != null) {
                  hint = destination.name;
               } else if (st.waypoint != null && st.waypoint.hint != null) {
                  hint = st.waypoint.hint;
               } else if (i > 0) {
                  hint = destination == null ? null : destination.name;
               }
            }

            int goal = st.displayGoal();
            int count = done ? goal : QuestRules.countOf(state, qs, st);
            if (!done && goal == 1 && ("cast_targets".equals(st.drill) || "moving_target".equals(st.drill))) {
               QuestView.Counter faces = drillCounter(state, st.drill, 0, 1);
               if (faces != null) {
                  count = faces.count();
                  goal = faces.goal();
               }
            }

            steps.add(
               new QuestView.StepView(
                  missing != null ? missing.hint : QuestRules.objectiveText(ctx, state, q, st), count, goal, done, done ? null : tally(state, st)
               )
            );
         }
      }

      QuestData.Npc giver = ctx.data().npc(q.giver);
      int month = q.month == null ? -1 : ctx.data().month(q.month);
      return new QuestView.Entry(
         q.id,
         q.kind,
         q.title,
         q.summary,
         hint,
         giver == null ? null : giver.name,
         q.roadFlag != null ? "blockclover.road.chapter" : (month < 0 ? null : ctx.data().months.get(month).name),
         qs.status,
         q.suggestedLevel,
         List.copyOf(steps),
         rewards(ctx, state, q, qs)
      );
   }

   @Nullable
   private static QuestView.Tally tally(QuestState state, @Nullable QuestData.Step step) {
      if (step == null) {
         return null;
      } else if (step.roadCargo) {
         return new QuestView.Tally(
            "blockclover.road.cargo", Integer.bitCount(state.roadCargoCollected & 3), Integer.bitCount(state.roadCargoCollected >> 2 & 3)
         );
      } else {
         return step.meatGoal > 0 ? new QuestView.Tally("blockclover.road.meat", state.roadMeatCollected, step.meatGoal) : null;
      }
   }

   private static QuestView.Rewards rewards(QuestRules.Ctx ctx, QuestState state, QuestData.Quest q, QuestState.Progress qs) {
      Map<String, Integer> trust = new LinkedHashMap<>();
      if (q.reward.trust != null) {
         q.reward.trust.forEach((npc, add) -> trust.put(ctx.data().npc(npc).name, add));
      }

      boolean gift = q.errand() && QuestRules.errandsLeft(ctx.data(), state) == 0;
      LootSlot loot = qs.active() && !QuestRules.isDone(state, q.id) ? LootSlot.ofQuest(q.id) : null;
      boolean piece = RewardLoot.realPiece(loot);
      Source roadLoot = q.roadPay == null ? null : RoadTrinkets.source(q.roadPay).orElse(null);
      return new QuestView.Rewards(
         qs.paid ? qs.roadPaidXp : (qs.active() && !gift ? QuestRules.rewardNow(ctx, state, q) : 0L),
         gift
            ? List.of(ctx.data().dish(q.reward.gift).name)
            : (q.reward.items == null ? List.of() : q.reward.items.stream().map(i -> ctx.data().item(i).name).toList()),
         trust,
         ctx.data().pages(q.id),
         roadLoot != null ? roadLoot.tier() : (piece ? loot.tier() : ""),
         roadLoot != null ? roadLoot.slot() : (piece ? loot.slot() : "")
      );
   }

   public record Counter(String unit, int count, int goal, int round, int rounds) {
   }

   public record Entry(
      String quest,
      String kind,
      String title,
      String summary,
      @Nullable String hint,
      @Nullable String giver,
      @Nullable String month,
      String status,
      int suggestedLevel,
      List<QuestView.StepView> steps,
      QuestView.Rewards rewards
   ) {
   }

   public record MarkView(String npc, String name, @Nullable String quest, boolean main, boolean offer) {
   }

   public record MontageView(String month, String card, long xp, int levels, int points, int days, int minutes, List<String> pages, boolean last) {
   }

   public record Rewards(long xp, List<String> items, Map<String, Integer> trust, List<String> pages, String lootTier, String lootSlot) {
      public static final QuestView.Rewards NONE = new QuestView.Rewards(0L, List.of(), Map.of(), List.of(), "", "");
   }

   public record StepView(String text, int count, int of, boolean done, @Nullable QuestView.Tally tally) {
   }

   public record Tally(String label, int first, int second) {
   }

   public record TrackerView(
      @Nullable String quest,
      @Nullable String title,
      @Nullable String kind,
      @Nullable String step,
      String text,
      int count,
      int of,
      String place,
      @Nullable String hint,
      int hintArg,
      @Nullable String lost,
      boolean waitingLevel,
      int suggestedLevel,
      boolean fight,
      @Nullable String textArg,
      @Nullable QuestRules.Wait opens,
      @Nullable QuestView.Tally tally,
      @Nullable QuestView.Counter counter
   ) {
      public TrackerView(
         @Nullable String quest,
         @Nullable String title,
         @Nullable String kind,
         @Nullable String step,
         String text,
         int count,
         int of,
         String place,
         @Nullable String hint,
         int hintArg,
         @Nullable String lost,
         boolean waitingLevel,
         int suggestedLevel,
         boolean fight,
         @Nullable String textArg,
         @Nullable QuestRules.Wait opens,
         @Nullable QuestView.Tally tally
      ) {
         this(quest, title, kind, step, text, count, of, place, hint, hintArg, lost, waitingLevel, suggestedLevel, fight, textArg, opens, tally, null);
      }
   }

   public record WaitView(String id, String kind, String title, String text, String place, @Nullable String npc) {
   }
}
