package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public record CloverNoelleStatus(
   boolean soaked,
   float shieldPool,
   long shieldUntil,
   long drownUntil,
   long immuneUntil,
   int nestHp,
   long nestUntil,
   Vec3 nestCentre,
   float castSpeed,
   boolean slowed,
   int shieldTarget,
   boolean shieldEnemy,
   long shieldStart,
   long nestStart,
   long bubbleStart,
   int bubbleOwner,
   long soakUntil,
   long slowUntil,
   float shieldMax
) {
   public static final CloverNoelleStatus NONE = new CloverNoelleStatus(
      false, 0.0F, 0L, 0L, 0L, 0, 0L, Vec3.ZERO, 1.0F, false, -1, false, -1L, -1L, -1L, -1, 0L, 0L, 0.0F
   );
   public static final StreamCodec<ByteBuf, CloverNoelleStatus> CODEC = StreamCodec.of(
      (b, s) -> b.writeBoolean(s.soaked)
         .writeFloat(s.shieldPool)
         .writeLong(s.shieldUntil)
         .writeLong(s.drownUntil)
         .writeLong(s.immuneUntil)
         .writeInt(s.nestHp)
         .writeLong(s.nestUntil)
         .writeDouble(s.nestCentre.x)
         .writeDouble(s.nestCentre.y)
         .writeDouble(s.nestCentre.z)
         .writeFloat(s.castSpeed)
         .writeBoolean(s.slowed)
         .writeInt(s.shieldTarget)
         .writeBoolean(s.shieldEnemy)
         .writeLong(s.shieldStart)
         .writeLong(s.nestStart)
         .writeLong(s.bubbleStart)
         .writeInt(s.bubbleOwner)
         .writeLong(s.soakUntil)
         .writeLong(s.slowUntil)
         .writeFloat(s.shieldMax),
      b -> new CloverNoelleStatus(
         b.readBoolean(),
         b.readFloat(),
         b.readLong(),
         b.readLong(),
         b.readLong(),
         b.readInt(),
         b.readLong(),
         new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
         b.readFloat(),
         b.readBoolean(),
         b.readInt(),
         b.readBoolean(),
         b.readLong(),
         b.readLong(),
         b.readLong(),
         b.readInt(),
         b.readLong(),
         b.readLong(),
         b.readFloat()
      )
   );

   public static CloverNoelleStatus of(LivingEntity e) {
      return e.hasData(CloverAttachments.NOELLE_STATUS) ? (CloverNoelleStatus)e.getData(CloverAttachments.NOELLE_STATUS) : NONE;
   }
}
