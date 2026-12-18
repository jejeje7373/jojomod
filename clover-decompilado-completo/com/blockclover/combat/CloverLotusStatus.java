package com.blockclover.combat;

import com.blockclover.magic.CloverLotusKit;
import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverLotusStatus(
   int stacks,
   long exposureNext,
   boolean inside,
   long slowUntil,
   long bindUntil,
   long immuneUntil,
   long cloakUntil,
   long revealedUntil,
   float castSpeed,
   boolean riding,
   int slowTicks,
   int exposureDecay
) {
   public static final CloverLotusStatus NONE = new CloverLotusStatus(0, 0L, false, 0L, 0L, 0L, 0L, 0L, 1.0F, false, 0, 0);
   public static final StreamCodec<ByteBuf, CloverLotusStatus> CODEC = StreamCodec.of(
      (buf, s) -> buf.writeByte(s.stacks)
         .writeLong(s.exposureNext)
         .writeBoolean(s.inside)
         .writeLong(s.slowUntil)
         .writeLong(s.bindUntil)
         .writeLong(s.immuneUntil)
         .writeLong(s.cloakUntil)
         .writeLong(s.revealedUntil)
         .writeFloat(s.castSpeed)
         .writeBoolean(s.riding)
         .writeByte(s.slowTicks)
         .writeByte(s.exposureDecay),
      buf -> new CloverLotusStatus(
         buf.readUnsignedByte(),
         buf.readLong(),
         buf.readBoolean(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readFloat(),
         buf.readBoolean(),
         buf.readUnsignedByte(),
         buf.readUnsignedByte()
      )
   );

   public CloverLotusStatus(
      int stacks,
      long exposureNext,
      boolean inside,
      long slowUntil,
      long bindUntil,
      long immuneUntil,
      long cloakUntil,
      long revealedUntil,
      float castSpeed,
      boolean riding,
      int slowTicks
   ) {
      this(
         stacks,
         exposureNext,
         inside,
         slowUntil,
         bindUntil,
         immuneUntil,
         cloakUntil,
         revealedUntil,
         castSpeed,
         riding,
         slowTicks,
         stacks > 0 ? CloverLotusKit.exposure().decay() : 0
      );
   }

   public static CloverLotusStatus of(LivingEntity actor) {
      return actor.hasData(CloverAttachments.LOTUS_STATUS) ? (CloverLotusStatus)actor.getData(CloverAttachments.LOTUS_STATUS) : NONE;
   }

   public static void set(
      LivingEntity actor, int stacks, long next, boolean inside, long slow, long bind, long immune, long cloak, long revealed, float speed, boolean riding
   ) {
      set(actor, stacks, next, inside, slow, bind, immune, cloak, revealed, speed, riding, 20, stacks > 0 ? CloverLotusKit.exposure().decay() : 0);
   }

   public static void set(
      LivingEntity actor,
      int stacks,
      long next,
      boolean inside,
      long slow,
      long bind,
      long immune,
      long cloak,
      long revealed,
      float speed,
      boolean riding,
      int slowTicks
   ) {
      set(actor, stacks, next, inside, slow, bind, immune, cloak, revealed, speed, riding, slowTicks, stacks > 0 ? CloverLotusKit.exposure().decay() : 0);
   }

   public static void set(
      LivingEntity actor,
      int stacks,
      long next,
      boolean inside,
      long slow,
      long bind,
      long immune,
      long cloak,
      long revealed,
      float speed,
      boolean riding,
      int slowTicks,
      int exposureDecay
   ) {
      CloverLotusStatus status = new CloverLotusStatus(
         stacks, next, inside, slow, bind, immune, cloak, revealed, speed, riding, slow > 0L ? slowTicks : 0, stacks > 0 ? Math.max(1, exposureDecay) : 0
      );
      if (!status.equals(of(actor))) {
         actor.setData(CloverAttachments.LOTUS_STATUS, status);
      }
   }
}
