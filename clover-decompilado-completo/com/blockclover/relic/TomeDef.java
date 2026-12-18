package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

public record TomeDef(
   String id,
   String name,
   String element,
   int tier,
   int maxTier,
   String move,
   String take,
   int cooldownTicks,
   RelicCodecs.CastBeats cast,
   TomeDef.Interruptible interruptible,
   RelicCodecs.Art art,
   String sound,
   List<String> source,
   boolean npc
) {
   public static final Codec<TomeDef> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(TomeDef::id),
            Codec.STRING.fieldOf("name").forGetter(TomeDef::name),
            Codec.STRING.optionalFieldOf("element", "none").forGetter(TomeDef::element),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(TomeDef::tier),
            Codec.INT.optionalFieldOf("maxTier", 3).forGetter(TomeDef::maxTier),
            Codec.STRING.fieldOf("move").forGetter(TomeDef::move),
            Codec.STRING.fieldOf("take").forGetter(TomeDef::take),
            Codec.INT.fieldOf("cooldownTicks").forGetter(TomeDef::cooldownTicks),
            RelicCodecs.CastBeats.CODEC.optionalFieldOf("cast", RelicCodecs.CastBeats.MISSING).forGetter(TomeDef::cast),
            RelicCodecs.enumCodec(TomeDef.Interruptible.class)
               .optionalFieldOf("interruptible", TomeDef.Interruptible.BEFORE_RELEASE)
               .forGetter(TomeDef::interruptible),
            RelicCodecs.Art.CODEC.fieldOf("art").forGetter(TomeDef::art),
            Codec.STRING.fieldOf("sound").forGetter(TomeDef::sound),
            Codec.STRING.listOf().optionalFieldOf("source", List.of()).forGetter(TomeDef::source),
            Codec.BOOL.optionalFieldOf("npc", true).forGetter(TomeDef::npc)
         )
         .apply(i, TomeDef::new)
   );

   public TomeDef withCast(RelicCodecs.CastBeats cast) {
      return new TomeDef(
         this.id,
         this.name,
         this.element,
         this.tier,
         this.maxTier,
         this.move,
         this.take,
         this.cooldownTicks,
         cast,
         this.interruptible,
         this.art,
         this.sound,
         this.source,
         this.npc
      );
   }

   public static enum Interruptible {
      BEFORE_RELEASE,
      NEVER;
   }
}
