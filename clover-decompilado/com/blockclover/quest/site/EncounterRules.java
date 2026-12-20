package com.blockclover.quest.site;

import java.util.List;

public final class EncounterRules {
   public static final double NEAR = 48.0;
   public static final double LEAVE = 72.0;
   public static final int LEAVE_TICKS = 200;
   public static final int CAP = 2;
   public static final int REFILL_TICKS = 40;
   public static final int COOLDOWN_TICKS = 100;
   public static final double STRAY = 48.0;
   public static final double FALLEN = 16.0;
   public static final int STUCK_TICKS = 600;

   private EncounterRules() {
   }

   public static int spawn(int of, int count, int standing, boolean near, boolean ready) {
      return spawn(of, count, standing, 2, near, ready);
   }

   public static int spawn(int of, int count, int standing, int cap, boolean near, boolean ready) {
      return near && ready ? Math.max(0, Math.min(of - count, Math.max(1, cap)) - standing) : 0;
   }

   public static int level(List<Integer> levels, int count, int standing) {
      return levels.get((count + standing) % levels.size());
   }

   public static int fallenSlots(int total, int count, int saved) {
      int valid = saved & lowBits(total);
      return Integer.bitCount(valid) == count ? valid : lowBits(count);
   }

   private static int lowBits(int count) {
      return count >= 32 ? -1 : (1 << count) - 1;
   }

   public static int nextSlot(int occupied) {
      return Integer.numberOfTrailingZeros(~occupied);
   }

   public static int pityKills(double chance) {
      return chance >= 1.0 ? 1 : (int)Math.ceil(1.0 / chance) + 1;
   }

   public static boolean trophyDrops(double chance, int dry, double roll) {
      return roll < chance || dry + 1 >= pityKills(chance);
   }

   static boolean paysKillXp(boolean handIn, boolean privateHunt, boolean creditedBlow) {
      return !handIn && (!privateHunt || creditedBlow);
   }

   public static boolean lost(double fromSite, double underSite, int still, double ownerAway) {
      return underSite > 16.0 || fromSite > 96.0 || fromSite > 48.0 && ownerAway > 20.0 || still >= 600 && ownerAway > 12.0;
   }
}
