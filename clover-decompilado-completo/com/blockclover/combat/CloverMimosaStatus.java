package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverMimosaStatus(
   float castSpeed,
   boolean noSprint,
   boolean noJump,
   boolean sheltered,
   long slowUntil,
   long weakenUntil,
   long markUntil,
   long underFireUntil,
   long healingUntil,
   int shieldPercent,
   boolean worn,
   boolean regenerating,
   long boundUntil,
   long immuneUntil
) {
   public static final CloverMimosaStatus NONE = new CloverMimosaStatus(1.0F, false, false, false, 0L, 0L, 0L, 0L, 0L, 0, false, false, 0L, 0L);
   public static final StreamCodec<ByteBuf, CloverMimosaStatus> CODEC = StreamCodec.of(
      (buf, s) -> buf.writeFloat(s.castSpeed)
         .writeBoolean(s.noSprint)
         .writeBoolean(s.noJump)
         .writeBoolean(s.sheltered)
         .writeLong(s.slowUntil)
         .writeLong(s.weakenUntil)
         .writeLong(s.markUntil)
         .writeLong(s.underFireUntil)
         .writeLong(s.healingUntil)
         .writeByte(s.shieldPercent)
         .writeBoolean(s.worn)
         .writeBoolean(s.regenerating)
         .writeLong(s.boundUntil)
         .writeLong(s.immuneUntil),
      buf -> new CloverMimosaStatus(
         buf.readFloat(),
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readUnsignedByte(),
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readLong(),
         buf.readLong()
      )
   );

   public static CloverMimosaStatus of(LivingEntity actor) {
      return actor.hasData(CloverAttachments.MIMOSA_STATUS) ? (CloverMimosaStatus)actor.getData(CloverAttachments.MIMOSA_STATUS) : NONE;
   }

   public void apply(LivingEntity actor) {
      if (!this.equals(of(actor))) {
         actor.setData(CloverAttachments.MIMOSA_STATUS, this);
      }
   }
}
