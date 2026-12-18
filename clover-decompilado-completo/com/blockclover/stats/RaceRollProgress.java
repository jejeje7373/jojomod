package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record RaceRollProgress(int stage, String race, String cls) {
   public static final RaceRollProgress NONE = new RaceRollProgress(-1, "", "");
   public static final MapCodec<RaceRollProgress> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.INT.optionalFieldOf("stage", 0).forGetter(RaceRollProgress::stage),
            Codec.STRING.optionalFieldOf("race", "").forGetter(RaceRollProgress::race),
            Codec.STRING.optionalFieldOf("class", "").forGetter(RaceRollProgress::cls)
         )
         .apply(instance, RaceRollProgress::new)
   );
}
