package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CeremonyStatePayload(
   boolean spoken,
   boolean received,
   int leaf,
   String book,
   long talkTick,
   long startTick,
   Vec3 feet,
   float yaw,
   boolean deliveryPending,
   boolean preview,
   boolean departed
) implements CustomPacketPayload {
   public static final Type<CeremonyStatePayload> TYPE = new Type(BlockClover.id("ceremony_state"));
   public static final StreamCodec<FriendlyByteBuf, CeremonyStatePayload> STREAM_CODEC = CustomPacketPayload.codec(
      CeremonyStatePayload::write, CeremonyStatePayload::read
   );

   private void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.spoken);
      buf.writeBoolean(this.received);
      buf.writeVarInt(this.leaf);
      buf.writeUtf(this.book, 64);
      buf.writeVarLong(this.talkTick);
      buf.writeVarLong(this.startTick);
      buf.writeDouble(this.feet.x);
      buf.writeDouble(this.feet.y);
      buf.writeDouble(this.feet.z);
      buf.writeFloat(this.yaw);
      buf.writeBoolean(this.deliveryPending);
      buf.writeBoolean(this.preview);
      buf.writeBoolean(this.departed);
   }

   private static CeremonyStatePayload read(FriendlyByteBuf buf) {
      return new CeremonyStatePayload(
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readVarInt(),
         buf.readUtf(64),
         buf.readVarLong(),
         buf.readVarLong(),
         new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
         buf.readFloat(),
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readBoolean()
      );
   }

   public Type<CeremonyStatePayload> type() {
      return TYPE;
   }
}
