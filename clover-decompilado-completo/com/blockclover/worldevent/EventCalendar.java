package com.blockclover.worldevent;

import com.blockclover.BlockClover;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class EventCalendar extends SavedData {
   static final Codec<EventCalendar> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.LONG.optionalFieldOf("next", 0L).forGetter(c -> c.next),
            Codec.STRING.optionalFieldOf("last", "").forGetter(c -> c.last),
            Codec.INT.optionalFieldOf("interval", 0).forGetter(c -> c.interval),
            Codec.LONG.optionalFieldOf("last_slot", 0L).forGetter(c -> c.lastSlot),
            Codec.LONG.optionalFieldOf("base", 0L).forGetter(c -> c.base)
         )
         .apply(i, EventCalendar::new)
   );
   static final SavedDataType<EventCalendar> TYPE = new SavedDataType(BlockClover.id("public_event_calendar"), () -> new EventCalendar(0L, "", 0), CODEC);
   private long next;
   private String last;
   private int interval;
   private long lastSlot;
   private long base;

   EventCalendar(long next, String last, int interval) {
      this(next, last, interval, 0L, 0L);
   }

   private EventCalendar(long next, String last, int interval, long lastSlot, long base) {
      this.next = next;
      this.last = last;
      this.interval = interval;
      this.lastSlot = lastSlot;
      this.base = base;
   }

   void start(long now, int minutes) {
      long period = minutes * 60000L;
      if (this.next <= now || this.next > now + period || this.interval != minutes) {
         this.reschedule(now, minutes);
      }
   }

   long takeSlot(long now, int minutes) {
      long period = minutes * 60000L;
      if (minutes != this.interval || this.next > now + period) {
         this.reschedule(now, minutes);
      }

      if (now < this.next) {
         return 0L;
      } else {
         this.lastSlot = Math.max(this.next, this.lastSlot + 1L);
         this.next = this.nextBoundary(now, period);
         this.setDirty();
         return this.lastSlot;
      }
   }

   private void reschedule(long now, int minutes) {
      long period = minutes * 60000L;
      boolean rolledBack = this.interval == minutes && this.next > now + period;
      if (this.interval != minutes) {
         this.base = 0L;
      }

      this.interval = minutes;
      this.next = this.nextBoundary(now, period);
      if (rolledBack) {
         this.next = Math.max(this.next, this.lastSlot + 1L);
         if (this.next > now + period) {
            this.next = now + period;
            this.base = this.next;
         }
      }

      this.setDirty();
   }

   private long nextBoundary(long now, long period) {
      return now + (period - Math.floorMod(now - this.base, period));
   }

   String choose(RandomGenerator random) {
      List<String> choices = EventBattleRules.KINDS.stream().filter(k -> !k.equals(this.last)).toList();
      this.last = choices.get(random.nextInt(choices.size()));
      this.setDirty();
      return this.last;
   }
}
