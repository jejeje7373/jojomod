package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverMarsStatus(
   int facets,
   long facetEnd,
   float armorHp,
   long armorEnd,
   float titanHp,
   long titanEnd,
   int swordNext,
   long swordEnd,
   int titanNext,
   float speed,
   int focusId,
   float focusThreat,
   boolean guarding,
   boolean forming
) {
   public static final CloverMarsStatus NONE = new CloverMarsStatus(0, 0L, 0.0F, 0L, 0.0F, 0L, -1, 0L, -1, 1.0F, -1, 0.0F, false, false);
   public static final StreamCodec<ByteBuf, CloverMarsStatus> CODEC = StreamCodec.of(
      (b, s) -> {
         b.writeByte(s.facets);
         b.writeLong(s.facetEnd);
         b.writeFloat(s.armorHp);
         b.writeLong(s.armorEnd);
         b.writeFloat(s.titanHp);
         b.writeLong(s.titanEnd);
         b.writeByte(s.swordNext);
         b.writeLong(s.swordEnd);
         b.writeByte(s.titanNext);
         b.writeFloat(s.speed);
         b.writeInt(s.focusId);
         b.writeFloat(s.focusThreat);
         b.writeBoolean(s.guarding);
         b.writeBoolean(s.forming);
      },
      b -> new CloverMarsStatus(
         b.readByte(),
         b.readLong(),
         b.readFloat(),
         b.readLong(),
         b.readFloat(),
         b.readLong(),
         b.readByte(),
         b.readLong(),
         b.readByte(),
         b.readFloat(),
         b.readInt(),
         b.readFloat(),
         b.readBoolean(),
         b.readBoolean()
      )
   );

   public static CloverMarsStatus of(LivingEntity entity) {
      return entity.hasData(CloverAttachments.MARS_STATUS) ? (CloverMarsStatus)entity.getData(CloverAttachments.MARS_STATUS) : NONE;
   }
}
