package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverRevchiStatus(
   long boundUntil,
   long immuneUntil,
   long manaSealUntil,
   int manaSealDuration,
   int rendStacks,
   long rendUntil,
   long manaReadUntil,
   int readMana,
   int readManaMax,
   float chainHp,
   float castSpeed,
   long dragSlowUntil,
   int dragSlowDuration,
   long manaReadStart,
   int manaReadDuration,
   int bindDuration,
   boolean relayBind
) {
   public static final CloverRevchiStatus NONE = new CloverRevchiStatus(0L, 0L, 0L, 0, 0, 0L, 0L, 0, 0, 0.0F, 1.0F, 0L, 0, 0L, 0, 0, false);
   public static final StreamCodec<ByteBuf, CloverRevchiStatus> CODEC = StreamCodec.of(
      (buf, s) -> buf.writeLong(s.boundUntil)
         .writeLong(s.immuneUntil)
         .writeLong(s.manaSealUntil)
         .writeShort(s.manaSealDuration)
         .writeByte(s.rendStacks)
         .writeLong(s.rendUntil)
         .writeLong(s.manaReadUntil)
         .writeInt(s.readMana)
         .writeInt(s.readManaMax)
         .writeFloat(s.chainHp)
         .writeFloat(s.castSpeed)
         .writeLong(s.dragSlowUntil)
         .writeShort(s.dragSlowDuration)
         .writeLong(s.manaReadStart)
         .writeShort(s.manaReadDuration)
         .writeShort(s.bindDuration)
         .writeBoolean(s.relayBind),
      buf -> new CloverRevchiStatus(
         buf.readLong(),
         buf.readLong(),
         buf.readLong(),
         buf.readUnsignedShort(),
         buf.readUnsignedByte(),
         buf.readLong(),
         buf.readLong(),
         buf.readInt(),
         buf.readInt(),
         buf.readFloat(),
         buf.readFloat(),
         buf.readLong(),
         buf.readUnsignedShort(),
         buf.readLong(),
         buf.readUnsignedShort(),
         buf.readUnsignedShort(),
         buf.readBoolean()
      )
   );

   public CloverRevchiStatus(
      long boundUntil,
      long immuneUntil,
      long manaSealUntil,
      int manaSealDuration,
      int rendStacks,
      long rendUntil,
      long manaReadUntil,
      int readMana,
      int readManaMax,
      float chainHp,
      float castSpeed,
      long dragSlowUntil,
      int dragSlowDuration
   ) {
      this(
         boundUntil,
         immuneUntil,
         manaSealUntil,
         manaSealDuration,
         rendStacks,
         rendUntil,
         manaReadUntil,
         readMana,
         readManaMax,
         chainHp,
         castSpeed,
         dragSlowUntil,
         dragSlowDuration,
         0L,
         0,
         0,
         false
      );
   }

   public static CloverRevchiStatus of(LivingEntity actor) {
      return actor.hasData(CloverAttachments.REVCHI_STATUS) ? (CloverRevchiStatus)actor.getData(CloverAttachments.REVCHI_STATUS) : NONE;
   }

   public static void set(LivingEntity actor, CloverRevchiStatus status) {
      if (!status.equals(of(actor))) {
         actor.setData(CloverAttachments.REVCHI_STATUS, status);
      }
   }

   public boolean manaSealed(long now) {
      return this.manaSealUntil > now;
   }

   public boolean bound(long now) {
      return this.boundUntil > now;
   }

   public boolean manaRead(long now) {
      return this.manaReadUntil > now;
   }
}
