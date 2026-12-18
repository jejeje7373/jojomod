package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record RelicRulesData(
   int scrollSlotCooldownTicks,
   int scrollStack,
   RelicRulesData.Lockouts tomeDungeon,
   RelicRulesData.Lockouts hideout,
   int pickOfferCount,
   int relogGraceSeconds
) {
   public static final Codec<RelicRulesData> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.INT.fieldOf("scrollSlotCooldownTicks").forGetter(RelicRulesData::scrollSlotCooldownTicks),
            Codec.INT.fieldOf("scrollStack").forGetter(RelicRulesData::scrollStack),
            RelicRulesData.Lockouts.CODEC.fieldOf("tomeDungeon").forGetter(RelicRulesData::tomeDungeon),
            RelicRulesData.Lockouts.CODEC.fieldOf("hideout").forGetter(RelicRulesData::hideout),
            Codec.INT.fieldOf("pickOfferCount").forGetter(RelicRulesData::pickOfferCount),
            Codec.INT.fieldOf("relogGraceSeconds").forGetter(RelicRulesData::relogGraceSeconds)
         )
         .apply(i, RelicRulesData::new)
   );

   public RelicRulesData.Lockouts lockouts(RelicRun.Kind kind) {
      return kind == RelicRun.Kind.TOME ? this.tomeDungeon : this.hideout;
   }

   public long relogGraceMs() {
      return this.relogGraceSeconds * 1000L;
   }

   public record Lockouts(int winLockoutMinutes, int deathLockoutMinutes) {
      public static final Codec<RelicRulesData.Lockouts> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("winLockoutMinutes").forGetter(RelicRulesData.Lockouts::winLockoutMinutes),
               Codec.INT.fieldOf("deathLockoutMinutes").forGetter(RelicRulesData.Lockouts::deathLockoutMinutes)
            )
            .apply(i, RelicRulesData.Lockouts::new)
      );

      public long winMs() {
         return this.winLockoutMinutes * 60000L;
      }

      public long deathMs() {
         return this.deathLockoutMinutes * 60000L;
      }
   }
}
