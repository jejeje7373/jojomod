package com.blockclover.combat.ai;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class PlayerHabits {
   private static final int SPAM = 160;
   private static final int STRING_GAP = 16;
   private static final int LINGER = 40;
   private final ArrayDeque<Long> casts = new ArrayDeque<>();
   private final Map<PlayerHabits.Key, Double> levels = new HashMap<>();
   private Set<PlayerHabits.Habit> doing = EnumSet.noneOf(PlayerHabits.Habit.class);
   private long lastSwing = -4611686018427387904L;
   private long left = this.lastSwing;
   private long right = this.lastSwing;
   private int chain;
   private int unsafeSwings;
   private int closeSwings;
   private int closePressure;
   private int sidestepTicks;
   private long lastDamage = -4611686018427387904L;
   private long closeSwingAt = -4611686018427387904L;
   private long lastUnsafe = -4611686018427387904L;
   private long lastSidestep = -4611686018427387904L;
   private long previousHeal = -4611686018427387904L;
   private long healingUntil = -4611686018427387904L;

   public void observe(long tick, boolean castBegan, boolean swung, double distance, double away, double side, boolean threatened) {
      this.observe(tick, castBegan, swung, distance, away, side, threatened, false);
   }

   public void observe(long tick, boolean castBegan, boolean swung, double distance, double away, double side, boolean threatened, boolean guarding) {
      this.observe(tick, castBegan, swung, distance, away, side, threatened, guarding, false, false, side, 0.0, !swung);
   }

   void observe(
      long tick,
      boolean castBegan,
      boolean swung,
      double distance,
      double away,
      double side,
      boolean threatened,
      boolean guarding,
      boolean healthRose,
      boolean healthFell,
      double sidewaysToFacing,
      double advances,
      boolean freeFootwork
   ) {
      if (healthRose) {
         if (tick - this.previousHeal <= 40L) {
            this.healingUntil = tick + 55L;
         }

         this.previousHeal = tick;
      }

      if (castBegan) {
         this.casts.addLast(tick);
      }

      while (!this.casts.isEmpty() && tick - this.casts.peekFirst() > 160L) {
         this.casts.removeFirst();
      }

      if (swung) {
         this.chain = tick - this.lastSwing <= 16L ? this.chain + 1 : 1;
         this.lastSwing = tick;
      }

      if (healthFell) {
         this.lastDamage = tick;
      }

      boolean movedAside = Math.abs(sidewaysToFacing) > 0.11 && Math.abs(sidewaysToFacing) > Math.abs(advances) * 1.3;
      boolean ranClear = away > 0.14 && advances > 0.14;
      boolean deliberateStep = threatened && freeFootwork && tick - this.lastDamage > 12L && (movedAside || ranClear);
      this.sidestepTicks = deliberateStep ? this.sidestepTicks + 1 : 0;
      if (castBegan || guarding || this.sidestepTicks >= 3) {
         this.lastSidestep = tick;
      }

      if (tick - this.lastSidestep < 145L) {
         this.closePressure = 0;
      } else {
         this.closePressure = Math.clamp((long)(this.closePressure + (distance < 3.2 && tick - this.lastSwing <= 32L ? 1 : -1)), 0, 100);
      }

      if (tick - this.closeSwingAt > 36L || distance > 8.0 || tick - this.lastSidestep < 150L) {
         this.closeSwings = 0;
      }

      if (swung && distance < 3.3 && tick - this.lastSidestep >= 150L) {
         this.closeSwings++;
         this.closeSwingAt = tick;
      }

      if (distance > 8.0 || tick - this.lastUnsafe > 110L || tick - this.lastSidestep < 150L) {
         this.unsafeSwings = 0;
      }

      boolean stoodInTell = swung && threatened && Math.abs(away) < 0.08 && Math.abs(side) < 0.08;
      boolean tradedHit = healthFell && tick - this.lastSwing <= 18L;
      if (distance < 3.4 && tick - this.lastSidestep >= 150L && (stoodInTell || tradedHit)) {
         this.unsafeSwings++;
         this.lastUnsafe = tick;
      }

      boolean across = Math.abs(side) > 0.12;
      if (threatened && across) {
         if (side > 0.0) {
            this.left = tick;
         } else {
            this.right = tick;
         }
      }

      this.doing = EnumSet.noneOf(PlayerHabits.Habit.class);
      this.add(PlayerHabits.Habit.CAST_SPAM, this.casts.size() >= 2);
      this.add(PlayerHabits.Habit.HUG, distance < 2.8);
      this.add(PlayerHabits.Habit.RUN, away > 0.12 && distance > 3.0);
      this.add(PlayerHabits.Habit.CIRCLE, across && !threatened);
      this.add(PlayerHabits.Habit.STAND_STILL, Math.abs(away) < 0.02 && Math.abs(side) < 0.02);
      this.add(PlayerHabits.Habit.DODGE_LEFT, tick - this.left < 40L);
      this.add(PlayerHabits.Habit.DODGE_RIGHT, tick - this.right < 40L);
      this.add(PlayerHabits.Habit.MELEE_STRING, this.chain >= 3 && tick - this.lastSwing < 40L);
      this.add(PlayerHabits.Habit.GUARD, guarding);
      this.add(PlayerHabits.Habit.HEALING, tick < this.healingUntil);
      this.add(PlayerHabits.Habit.TRADE, this.unsafeSwings >= 3 || this.closeSwings >= 4 || this.closePressure >= 42);
      this.levels.replaceAll((k, v) -> Math.clamp(v + (this.doing.contains(k.habit) ? 1.0 / (20.0 * k.learn) : -1.0 / (20.0 * k.forget)), 0.0, 1.0));
   }

   private void add(PlayerHabits.Habit habit, boolean on) {
      if (on) {
         this.doing.add(habit);
      }
   }

   public Set<PlayerHabits.Habit> doing() {
      return Set.copyOf(this.doing);
   }

   public double level(PlayerHabits.Habit habit, double learn, double forget) {
      return this.levels.computeIfAbsent(new PlayerHabits.Key(habit, learn, forget), k -> 0.0);
   }

   public static enum Habit {
      CAST_SPAM,
      HUG,
      RUN,
      CIRCLE,
      STAND_STILL,
      DODGE_LEFT,
      DODGE_RIGHT,
      MELEE_STRING,
      GUARD,
      HEALING,
      TRADE;
   }

   private record Key(PlayerHabits.Habit habit, double learn, double forget) {
   }
}
