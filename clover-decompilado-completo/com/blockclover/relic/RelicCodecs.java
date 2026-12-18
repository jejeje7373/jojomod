package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;

public final class RelicCodecs {
   private RelicCodecs() {
   }

   public static <E extends Enum<E>> Codec<E> enumCodec(Class<E> type) {
      return Codec.STRING.comapFlatMap(s -> {
         for (E e : (Enum[])type.getEnumConstants()) {
            if (e.name().equalsIgnoreCase(s)) {
               return DataResult.success(e);
            }
         }

         return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + s);
      }, e -> e.name().toLowerCase(Locale.ROOT));
   }

   public static Codec<Integer> schema(int current) {
      return Codec.INT.validate(v -> v <= current ? DataResult.success(v) : DataResult.error(() -> "relic save schema " + v + " is newer than " + current));
   }

   public record Art(String item, String book) {
      public static final Codec<RelicCodecs.Art> CODEC = RecordCodecBuilder.create(
         i -> i.group(Codec.STRING.fieldOf("item").forGetter(RelicCodecs.Art::item), Codec.STRING.optionalFieldOf("book", "").forGetter(RelicCodecs.Art::book))
            .apply(i, RelicCodecs.Art::new)
      );
   }

   public record CastBeats(int commit, int release, int end) {
      public static final RelicCodecs.CastBeats MISSING = new RelicCodecs.CastBeats(-1, -1, -1);
      public static final Codec<RelicCodecs.CastBeats> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("commit").forGetter(RelicCodecs.CastBeats::commit),
               Codec.INT.fieldOf("release").forGetter(RelicCodecs.CastBeats::release),
               Codec.INT.fieldOf("end").forGetter(RelicCodecs.CastBeats::end)
            )
            .apply(i, RelicCodecs.CastBeats::new)
      );

      public boolean ordered() {
         return this.commit >= 0 && this.commit <= this.release && this.release < this.end;
      }
   }
}
