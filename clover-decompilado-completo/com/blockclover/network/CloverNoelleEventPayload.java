package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverNoelleEventPayload(int ownerId, int targetId, long startTick, long tick, String kind, Vec3 at) implements CustomPacketPayload {
   public static final Type<CloverNoelleEventPayload> TYPE = new Type(BlockClover.id("noelle_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverNoelleEventPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.ownerId);
         b.writeVarInt(p.targetId);
         b.writeVarLong(p.startTick);
         b.writeVarLong(p.tick);
         b.writeUtf(p.kind, 24);
         b.writeDouble(p.at.x);
         b.writeDouble(p.at.y);
         b.writeDouble(p.at.z);
      },
      b -> new CloverNoelleEventPayload(
         b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readUtf(24), new Vec3(b.readDouble(), b.readDouble(), b.readDouble())
      )
   );

   public Type<CloverNoelleEventPayload> type() {
      return TYPE;
   }
}
