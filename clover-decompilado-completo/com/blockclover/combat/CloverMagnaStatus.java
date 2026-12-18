package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverMagnaStatus(
   int burnStacks,
   long cageUntil,
   boolean slowed,
   float castSpeed,
   long ropeStart,
   int ropeTarget,
   long ropeEnd,
   long burnUntil,
   long slowUntil,
   int slowStacks,
   int slowTicks,
   long slowImmuneUntil,
   long bindImmuneUntil,
   boolean scorched
) {
   public static final CloverMagnaStatus NONE = new CloverMagnaStatus(0, 0L, false, 1.0F, -1L, -1, -1L, 0L, 0L, 0, 0, 0L, 0L, false);
   public static final StreamCodec<ByteBuf, CloverMagnaStatus> CODEC = StreamCodec.of(
      (buf, s) -> buf.writeByte(s.burnStacks())
         .writeLong(s.cageUntil())
         .writeBoolean(s.slowed())
         .writeFloat(s.castSpeed())
         .writeLong(s.ropeStart())
         .writeInt(s.ropeTarget())
         .writeLong(s.ropeEnd())
         .writeLong(s.burnUntil())
         .writeLong(s.slowUntil())
         .writeByte(s.slowStacks())
         .writeInt(s.slowTicks())
         .writeLong(s.slowImmuneUntil())
         .writeLong(s.bindImmuneUntil())
         .writeBoolean(s.scorched()),
      buf -> new CloverMagnaStatus(
         buf.readUnsignedByte(),
         buf.readLong(),
         buf.readBoolean(),
         buf.readFloat(),
         buf.readLong(),
         buf.readInt(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readUnsignedByte(),
         buf.readInt(),
         buf.readLong(),
         buf.readLong(),
         buf.readBoolean()
      )
   );

   public boolean caged() {
      return this.cageUntil > 0L;
   }

   public static CloverMagnaStatus of(LivingEntity e) {
      return e.hasData(CloverAttachments.MAGNA_STATUS) ? (CloverMagnaStatus)e.getData(CloverAttachments.MAGNA_STATUS) : NONE;
   }
}
