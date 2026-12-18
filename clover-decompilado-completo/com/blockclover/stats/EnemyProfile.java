package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record EnemyProfile(int level, String kind) {
   public static final EnemyProfile NONE = new EnemyProfile(0, "");
   public static final MapCodec<EnemyProfile> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.INT.optionalFieldOf("level", 0).forGetter(EnemyProfile::level), Codec.STRING.optionalFieldOf("kind", "").forGetter(EnemyProfile::kind)
         )
         .apply(instance, EnemyProfile::new)
   );

   public boolean isEnemy() {
      return this.level > 0;
   }
}
