package com.blockclover.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.level.ServerPlayer;

public final class StoryClock {
   static final long DAY = 24000L;
   static final MapCodec<StoryClock> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(Codec.LONG.fieldOf("ticks").forGetter(c -> c.elapsed), Codec.LONG.optionalFieldOf("prepaid_midnight", -1L).forGetter(c -> c.prepaidMidnight))
         .apply(i, StoryClock::new)
   );
   private long elapsed;
   private long prepaidMidnight;

   StoryClock() {
      this(-1L, -1L);
   }

   private StoryClock(long elapsed, long prepaidMidnight) {
      this.elapsed = elapsed;
      this.prepaidMidnight = prepaidMidnight;
   }

   static StoryClock of(ServerPlayer player) {
      StoryClock clock = (StoryClock)player.getData(CloverQuests.STORY_CLOCK);
      if (clock.elapsed < 0L) {
         JsonObject old = ((QuestSave)player.getData(CloverQuests.QUEST_SAVE)).json();
         clock.seed(old);
      }

      return clock;
   }

   void seed(JsonObject old) {
      int day = Math.max(1, savedInt(old, "day", 1));
      int hour = Math.clamp((long)savedInt(old, "hour", 6), 0, 23);
      this.elapsed = (day - 1L) * 24000L + hour * 1000L;
      this.prepaidMidnight = old.has("sleptAhead") && old.get("sleptAhead").isJsonPrimitive() && old.get("sleptAhead").getAsBoolean() ? day * 24000L : -1L;
   }

   private static int savedInt(JsonObject old, String key, int fallback) {
      JsonElement value = old.get(key);
      return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsInt() : fallback;
   }

   public static int day(ServerPlayer player) {
      return of(player).day();
   }

   public static int timeOfDay(ServerPlayer player) {
      return of(player).timeOfDay();
   }

   long ticks() {
      return this.elapsed;
   }

   int day() {
      long day = this.elapsed / 24000L + 1L;
      if (this.prepaidMidnight >= 0L && this.elapsed >= this.prepaidMidnight) {
         day--;
      }

      return (int)Math.min(2147483647L, day);
   }

   boolean hasPrepaidNight() {
      return this.prepaidMidnight >= 0L && this.elapsed < this.prepaidMidnight;
   }

   int timeOfDay() {
      return (int)Math.floorMod(this.elapsed - 6000L, 24000L);
   }

   void advance(long ticks) {
      if (ticks < 0L) {
         throw new IllegalArgumentException("Cannot subtract played ticks");
      } else {
         this.elapsed += ticks;
      }
   }

   static void tick(ServerPlayer player) {
      of(player).advance(1L);
   }

   void wakeAt(int hour) {
      this.advance(Math.floorMod(hour * 1000L - this.elapsed, 24000L));
   }

   static void setFixture(ServerPlayer player, int day, int solarTicks) {
      player.setData(CloverQuests.STORY_CLOCK, at(day, solarTicks));
   }

   static StoryClock at(int day, int solarTicks) {
      if (day >= 1 && solarTicks >= 0 && solarTicks < 24000L) {
         long elapsed = (day - 1L) * 24000L + (solarTicks + 6000L) % 24000L;
         return new StoryClock(elapsed, -1L);
      } else {
         throw new IllegalArgumentException("Invalid fixture date");
      }
   }
}
