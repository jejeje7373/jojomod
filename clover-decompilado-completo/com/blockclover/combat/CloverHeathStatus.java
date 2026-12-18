package com.blockclover.combat;

import com.blockclover.magic.CloverHeathKit;
import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverHeathStatus(
   int frost,
   long frostEnd,
   int frostDuration,
   long frozenEnd,
   long thawEnd,
   long funeralEnd,
   float charge,
   long stunEnd,
   int stunDuration,
   float speed,
   float castSpeed,
   boolean guarding,
   float coat,
   long coatEnd,
   int coatDuration
) {
   public static final int DEFAULT_FROST_DURATION = 160;
   public static final CloverHeathStatus NONE = new CloverHeathStatus(0, 0L, 160, 0L, 0L, 0L, 0.0F, 0L, 0, 1.0F, 1.0F, false, 0.0F, 0L, 0);
   public static final StreamCodec<ByteBuf, CloverHeathStatus> CODEC = StreamCodec.of(
      (b, s) -> {
         b.writeByte(s.frost);
         b.writeLong(s.frostEnd);
         b.writeInt(s.frostDuration);
         b.writeLong(s.frozenEnd);
         b.writeLong(s.thawEnd);
         b.writeLong(s.funeralEnd);
         b.writeFloat(s.charge);
         b.writeLong(s.stunEnd);
         b.writeInt(s.stunDuration);
         b.writeFloat(s.speed);
         b.writeFloat(s.castSpeed);
         b.writeBoolean(s.guarding);
         b.writeFloat(s.coat);
         b.writeLong(s.coatEnd);
         b.writeInt(s.coatDuration);
      },
      b -> new CloverHeathStatus(
         b.readUnsignedByte(),
         b.readLong(),
         b.readInt(),
         b.readLong(),
         b.readLong(),
         b.readLong(),
         b.readFloat(),
         b.readLong(),
         b.readInt(),
         b.readFloat(),
         b.readFloat(),
         b.readBoolean(),
         b.readFloat(),
         b.readLong(),
         b.readInt()
      )
   );

   public CloverHeathStatus(
      int frost,
      long frostEnd,
      int frostDuration,
      long frozenEnd,
      long thawEnd,
      long funeralEnd,
      float charge,
      long stunEnd,
      int stunDuration,
      float speed,
      float castSpeed,
      boolean guarding,
      float coat,
      long coatEnd,
      int coatDuration
   ) {
      frostDuration = frostDuration <= 0 ? 160 : frostDuration;
      this.frost = frost;
      this.frostEnd = frostEnd;
      this.frostDuration = frostDuration;
      this.frozenEnd = frozenEnd;
      this.thawEnd = thawEnd;
      this.funeralEnd = funeralEnd;
      this.charge = charge;
      this.stunEnd = stunEnd;
      this.stunDuration = stunDuration;
      this.speed = speed;
      this.castSpeed = castSpeed;
      this.guarding = guarding;
      this.coat = coat;
      this.coatEnd = coatEnd;
      this.coatDuration = coatDuration;
   }

   public CloverHeathStatus(
      int frost,
      long frostEnd,
      long frozenEnd,
      long thawEnd,
      long funeralEnd,
      float charge,
      long stunEnd,
      int stunDuration,
      float speed,
      float castSpeed,
      boolean guarding
   ) {
      this(
         frost,
         frostEnd,
         CloverHeathKit.DATA.rime().ticks(),
         frozenEnd,
         thawEnd,
         funeralEnd,
         charge,
         stunEnd,
         stunDuration,
         speed,
         castSpeed,
         guarding,
         0.0F,
         0L,
         0
      );
   }

   public static CloverHeathStatus of(LivingEntity e) {
      return e.hasData(CloverAttachments.HEATH_STATUS) ? (CloverHeathStatus)e.getData(CloverAttachments.HEATH_STATUS) : NONE;
   }
}
