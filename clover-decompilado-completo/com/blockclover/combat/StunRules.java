package com.blockclover.combat;

import java.util.ArrayDeque;

public final class StunRules {
   private static final long NEVER = -4611686018427387904L;

   private StunRules() {
   }

   public static boolean hit(StunRules.Clock c, long now, int ticks, int cap, int gap) {
      if (ticks > 0 && !c.armoured(now)) {
         if (!c.stunned(now)) {
            if (now < c.freeUntil) {
               return false;
            }

            c.stunFrom = now;
         }

         long until = Math.min(c.stunFrom + cap, Math.max(c.stunUntil, now + ticks));
         if (until > now && until > c.stunUntil) {
            c.stunUntil = until;
            c.freeUntil = until + gap;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void parried(StunRules.Clock c, long now, int stun, int opening, int gap) {
      c.armourUntil = c.attackArmourUntil = -4611686018427387904L;
      c.stunFrom = now;
      c.stunUntil = Math.max(c.stunUntil, now + stun);
      c.freeUntil = c.stunUntil + gap;
      c.openUntil = c.stunUntil + opening;
   }

   public static void blow(StunRules.Clock c, long now, int blows) {
      c.blows.addLast(now);

      while (c.blows.size() > blows) {
         c.blows.removeFirst();
      }
   }

   public static boolean flinches(boolean bossStun, boolean opening) {
      return !bossStun || opening;
   }

   public static boolean hitStuns(boolean victimIsPlayer, boolean modStrike, boolean attackerIsFighterOrPlayer) {
      return !victimIsPlayer || modStrike || attackerIsFighterOrPlayer;
   }

   public static boolean breakoutDue(StunRules.Clock c, long now, int blows, int window) {
      return c.blows.size() >= blows && now - c.blows.peekFirst() <= window;
   }

   public static boolean bindThroughAttack(StunRules.Clock c, long now, int ticks, int max, int immune) {
      if (ticks > 0 && now >= c.bindFreeUntil && c.attackArmourOnly(now)) {
         c.attackArmourUntil = now;
      }

      return bind(c, now, ticks, max, immune);
   }

   public static boolean bind(StunRules.Clock c, long now, int ticks, int max, int immune) {
      if (ticks > 0 && !c.armoured(now) && now >= c.bindFreeUntil) {
         c.bindUntil = now + Math.min(ticks, max);
         c.bindFreeUntil = c.bindUntil + immune;
         c.lastPress = now;
         return true;
      } else {
         return false;
      }
   }

   public static boolean press(StunRules.Clock c, long now, int cut, int gap, int immune) {
      if (c.bound(now) && now - c.lastPress >= gap) {
         c.lastPress = now;
         c.bindUntil = Math.max(now, c.bindUntil - cut);
         c.bindFreeUntil = c.bindUntil + immune;
         return true;
      } else {
         return false;
      }
   }

   public static final class Clock {
      long stunFrom;
      long stunUntil = -4611686018427387904L;
      long freeUntil = -4611686018427387904L;
      long armourUntil = -4611686018427387904L;
      long openUntil = -4611686018427387904L;
      long guardUntil = -4611686018427387904L;
      long parryUntil = -4611686018427387904L;
      long guardedAt = -4611686018427387904L;
      long attackArmourUntil = -4611686018427387904L;
      long bindUntil = -4611686018427387904L;
      long bindFreeUntil = -4611686018427387904L;
      long lastPress = -4611686018427387904L;
      final ArrayDeque<Long> blows = new ArrayDeque<>();

      public boolean stunned(long now) {
         return now < this.stunUntil;
      }

      public boolean bound(long now) {
         return now < this.bindUntil;
      }

      public boolean armoured(long now) {
         return now < this.armourUntil || now < this.attackArmourUntil;
      }

      boolean attackArmourOnly(long now) {
         return now < this.attackArmourUntil && now >= this.armourUntil;
      }

      public boolean opening(long now) {
         return now < this.openUntil;
      }

      public boolean idle(long now, int blowWindow) {
         long until = Math.max(
            Math.max(Math.max(this.stunUntil, this.freeUntil), Math.max(this.armourUntil, this.openUntil)),
            Math.max(Math.max(this.guardUntil, this.parryUntil), Math.max(this.bindUntil, this.bindFreeUntil))
         );
         return now >= until && now >= this.attackArmourUntil && (this.blows.isEmpty() || now - this.blows.peekLast() > blowWindow);
      }
   }
}
