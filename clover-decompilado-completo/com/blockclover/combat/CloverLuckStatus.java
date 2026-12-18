package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverLuckStatus(
   boolean boots,
   boolean gloves,
   int staticStacks,
   long staticUntil,
   long shockedUntil,
   long flickerUntil,
   long whiffUntil,
   long zeroUpkeepUntil,
   long comboBridgeUntil,
   float speed,
   boolean guarding,
   int meleeForm,
   int meleeStep,
   long meleeStart,
   float meleeYaw,
   int meleeTargetId,
   double meleeOriginX,
   double meleeOriginZ,
   float skillStrafePct,
   float skillRetreatPct
) {
   public static final int FORM_NONE = 0;
   public static final int FORM_GLOVES = 1;
   public static final int FORM_BOOTS = 2;
   public static final int FORM_BOTH = 3;
   public static final int FORM_SPRINT = 4;
   public static final CloverLuckStatus NONE = new CloverLuckStatus(
      false, false, 0, 0L, 0L, 0L, 0L, 0L, 0L, 1.0F, false, 0, -1, 0L, 0.0F, -1, 0.0, 0.0, 0.0F, 0.0F
   );
   public static final StreamCodec<ByteBuf, CloverLuckStatus> CODEC = StreamCodec.of(
      (b, s) -> {
         int mask = (s.boots ? 1 : 0) | (s.gloves ? 2 : 0) | (s.guarding ? 4 : 0);
         b.writeByte(mask);
         b.writeByte(s.staticStacks);
         b.writeLong(s.staticUntil);
         b.writeLong(s.shockedUntil);
         b.writeLong(s.flickerUntil);
         b.writeLong(s.whiffUntil);
         b.writeLong(s.zeroUpkeepUntil);
         b.writeLong(s.comboBridgeUntil);
         b.writeFloat(s.speed);
         b.writeByte(s.meleeForm);
         b.writeByte(s.meleeStep);
         b.writeLong(s.meleeStart);
         b.writeFloat(s.meleeYaw);
         b.writeInt(s.meleeTargetId);
         b.writeDouble(s.meleeOriginX);
         b.writeDouble(s.meleeOriginZ);
         b.writeFloat(s.skillStrafePct);
         b.writeFloat(s.skillRetreatPct);
      },
      b -> {
         int mask = b.readUnsignedByte();
         return new CloverLuckStatus(
            (mask & 1) != 0,
            (mask & 2) != 0,
            b.readByte(),
            b.readLong(),
            b.readLong(),
            b.readLong(),
            b.readLong(),
            b.readLong(),
            b.readLong(),
            b.readFloat(),
            (mask & 4) != 0,
            b.readByte(),
            b.readByte(),
            b.readLong(),
            b.readFloat(),
            b.readInt(),
            b.readDouble(),
            b.readDouble(),
            b.readFloat(),
            b.readFloat()
         );
      }
   );

   public boolean fullCharge() {
      return this.boots && this.gloves;
   }

   public static CloverLuckStatus of(LivingEntity entity) {
      return entity.hasData(CloverAttachments.LUCK_STATUS) ? (CloverLuckStatus)entity.getData(CloverAttachments.LUCK_STATUS) : NONE;
   }
}
