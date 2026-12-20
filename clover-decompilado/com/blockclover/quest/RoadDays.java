package com.blockclover.quest;

public final class RoadDays {
   private static final int DAY = 24000;

   private RoadDays() {
   }

   static boolean travelling(QuestState state) {
      return QuestRules.isDone(state, "prelude/sep_sendoff") && !state.release.pending(state) && (state.roadArrival < 0L || examWait(state) > 0);
   }

   static void tick(QuestState state, long personalTicks) {
      if (state.roadClockStart < 0L) {
         state.roadClock = Math.floorMod(personalTicks - 6000L, 24000);
         state.roadClockStart = state.roadClock;
      } else if (state.roadPersonalTicks >= 0L) {
         state.roadClock = state.roadClock + Math.max(0L, personalTicks - state.roadPersonalTicks);
      }

      state.roadPersonalTicks = personalTicks;
      if (state.roadDayTwoStart < 0L
         && state.flags.getOrDefault("journey.copperwood_forest.done", false)
         && state.roadClock >= midnightAfter(state.roadClockStart)) {
         state.roadDayTwoStart = state.roadClock;
      }
   }

   private static long midnightAfter(long clock) {
      return (Math.floorDiv(clock + 6000L, 24000) + 1L) * 24000L - 6000L;
   }

   static int day(QuestState state) {
      return state.roadClockStart < 0L
         ? 1
         : Math.clamp(1L + QuestServiceRules.worldDay(state.roadClock) - QuestServiceRules.worldDay(state.roadClockStart), 1, Integer.MAX_VALUE);
   }

   public static boolean waiting(QuestState state, QuestData.Quest q, QuestData.Step step) {
      return q.roadGateStep != null && q.roadGateStep.equals(step.id) && minutes(state, q) > 0;
   }

   static int minutes(QuestState state, QuestData.Quest q) {
      if (q.roadDay == 2 && state.roadDayTwoStart >= 0L) {
         return 0;
      } else {
         long start = q.roadDay == 2 ? state.roadClockStart : state.roadDayTwoStart;
         return start < 0L ? 1 : minutesUntil(state.roadClock, midnightAfter(start));
      }
   }

   static int examWait(QuestState state) {
      return state.roadArrival < 0L ? 0 : minutesUntil(state.roadClock, midnightAfter(state.roadArrival) + 6000L);
   }

   private static int minutesUntil(long now, long threshold) {
      return (int)Math.max(0.0, Math.ceil((threshold - now) / 1200.0));
   }
}
