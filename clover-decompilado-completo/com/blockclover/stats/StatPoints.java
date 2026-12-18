package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record StatPoints(int body, int power, int control) {
   public static final StatPoints ZERO = new StatPoints(0, 0, 0);
   public static final Codec<StatPoints> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
            Codec.INT.optionalFieldOf("body", 0).forGetter(StatPoints::body),
            Codec.INT.optionalFieldOf("power", 0).forGetter(StatPoints::power),
            Codec.INT.optionalFieldOf("control", 0).forGetter(StatPoints::control)
         )
         .apply(instance, StatPoints::new)
   );
   public static final StreamCodec<ByteBuf, StatPoints> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, StatPoints::body, ByteBufCodecs.VAR_INT, StatPoints::power, ByteBufCodecs.VAR_INT, StatPoints::control, StatPoints::new
   );

   public int get(Stat stat) {
      return switch (stat) {
         case BODY -> this.body;
         case POWER -> this.power;
         case CONTROL -> this.control;
      };
   }

   public StatPoints with(Stat stat, int value) {
      return switch (stat) {
         case BODY -> new StatPoints(value, this.power, this.control);
         case POWER -> new StatPoints(this.body, value, this.control);
         case CONTROL -> new StatPoints(this.body, this.power, value);
      };
   }

   public int sum() {
      return this.body + this.power + this.control;
   }
}
