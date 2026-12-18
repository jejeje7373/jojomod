package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

public record ScrollDef(
   String id,
   String name,
   String element,
   int tier,
   String move,
   String take,
   RelicCodecs.CastBeats cast,
   RelicCodecs.Art art,
   String sound,
   List<String> source,
   boolean npc
) {
   public static final int MAX_TIER = 1;
   public static final Codec<ScrollDef> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(ScrollDef::id),
            Codec.STRING.fieldOf("name").forGetter(ScrollDef::name),
            Codec.STRING.fieldOf("element").forGetter(ScrollDef::element),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(ScrollDef::tier),
            Codec.STRING.fieldOf("move").forGetter(ScrollDef::move),
            Codec.STRING.fieldOf("take").forGetter(ScrollDef::take),
            RelicCodecs.CastBeats.CODEC.optionalFieldOf("cast", RelicCodecs.CastBeats.MISSING).forGetter(ScrollDef::cast),
            RelicCodecs.Art.CODEC.fieldOf("art").forGetter(ScrollDef::art),
            Codec.STRING.fieldOf("sound").forGetter(ScrollDef::sound),
            Codec.STRING.listOf().optionalFieldOf("source", List.of()).forGetter(ScrollDef::source),
            Codec.BOOL.optionalFieldOf("npc", true).forGetter(ScrollDef::npc)
         )
         .apply(i, ScrollDef::new)
   );

   public ScrollDef withCast(RelicCodecs.CastBeats cast) {
      return new ScrollDef(this.id, this.name, this.element, this.tier, this.move, this.take, cast, this.art, this.sound, this.source, this.npc);
   }
}
