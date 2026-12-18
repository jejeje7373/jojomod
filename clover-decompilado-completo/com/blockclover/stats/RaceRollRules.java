package com.blockclover.stats;

public final class RaceRollRules {
   public static final int CUSTOMIZE = -1;
   public static final int NOT_ROLLED = 0;
   public static final int RACE_ROLLED = 1;
   public static final int CLASS_ROLLED = 2;
   public static final int DONE = 3;
   public static final int ROLL_RACE = 0;
   public static final int ROLL_CLASS = 1;
   public static final int ENTER = 2;
   public static final int MIN_TICKS_BETWEEN = 5;

   private RaceRollRules() {
   }

   public static int stage(boolean hasRace, int saved) {
      return hasRace ? 3 : Math.max(-1, Math.min(2, saved));
   }

   public static boolean allowed(int stage, int action) {
      return stage >= 0 && stage < 3 && action == stage;
   }

   public static int next(int stage) {
      return Math.min(3, stage + 1);
   }

   public static boolean ready(long last, long now) {
      return last == Long.MIN_VALUE || now - last >= 5L || now < last;
   }
}
