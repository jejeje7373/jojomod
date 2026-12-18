package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public final class StatResetRules {
   public static final MapCodec<Long> LAST_RESET_CODEC = Codec.LONG.optionalFieldOf("tick", 0L);
   public static final int MIN_ACCEPTED_GAP = 20;

   private StatResetRules() {
   }

   public static StatResetRules.Result check(PlayerStats stats, boolean inCombat, long now, long lastReset, long cooldownTicks) {
      return check(stats, inCombat, waitTicks(now, lastReset, cooldownTicks));
   }

   public static StatResetRules.Result check(PlayerStats stats, boolean inCombat, long remainingCooldownTicks) {
      if (!stats.rolled()) {
         return StatResetRules.Result.NOT_ROLLED;
      } else if (stats.trained().equals(StatPoints.ZERO)) {
         return StatResetRules.Result.NOTHING_SPENT;
      } else if (inCombat) {
         return StatResetRules.Result.IN_COMBAT;
      } else {
         return remainingCooldownTicks > 0L ? StatResetRules.Result.COOLDOWN : StatResetRules.Result.OK;
      }
   }

   public static boolean nextRequest(int previous, int received) {
      return received > 0 && (previous == 0 || received == (previous == Integer.MAX_VALUE ? 1 : previous + 1));
   }

   public static long waitTicks(long now, long lastReset, long cooldownTicks) {
      if (cooldownTicks > 0L && lastReset > 0L) {
         long end = lastReset > Long.MAX_VALUE - cooldownTicks ? Long.MAX_VALUE : lastReset + cooldownTicks;
         return Math.max(0L, end - now);
      } else {
         return 0L;
      }
   }

   public static StatResetRules.Applied apply(StatsTable table, PlayerStats stats) {
      StatsTable.Race race = StatRules.findRace(table, stats.race());
      int earned = StatRules.pointsAvailable(table, stats.level(), StatRules.findClass(race, stats.cls()));
      StatPoints trained = stats.trained();
      long spent = (long)trained.body() + trained.power() + trained.control();
      boolean repaired = spent > earned;

      for (Stat stat : Stat.values()) {
         int points = trained.get(stat);
         repaired |= points < 0 || points > StatRules.capOf(table, race, stat);
      }

      return new StatResetRules.Applied(stats.withTrained(StatPoints.ZERO), repaired, spent, earned);
   }

   public record Applied(PlayerStats stats, boolean repaired, long spentBefore, int earned) {
   }

   public static enum Result {
      OK,
      NOT_ROLLED,
      NOTHING_SPENT,
      IN_COMBAT,
      COOLDOWN,
      UNAVAILABLE;
   }

   public record Window(long combatUntil, long cooldownUntil) {
      public static final StatResetRules.Window NONE = new StatResetRules.Window(0L, 0L);
      public static final StreamCodec<ByteBuf, StatResetRules.Window> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_LONG, StatResetRules.Window::combatUntil, ByteBufCodecs.VAR_LONG, StatResetRules.Window::cooldownUntil, StatResetRules.Window::new
      );

      public boolean blocked(long now) {
         return now < this.combatUntil || now < this.cooldownUntil;
      }
   }
}
