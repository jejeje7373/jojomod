package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record MoveHitFlashPayload(int caster, String move, long start, long hitTick) implements CustomPacketPayload {
   public static final Type<MoveHitFlashPayload> TYPE = new Type(BlockClover.id("move_hit_flash"));
   public static final StreamCodec<FriendlyByteBuf, MoveHitFlashPayload> STREAM_CODEC = CustomPacketPayload.codec((p, b) -> {
      b.writeVarInt(p.caster);
      b.writeUtf(p.move, 128);
      b.writeVarLong(p.start);
      b.writeVarLong(p.hitTick);
   }, b -> new MoveHitFlashPayload(b.readVarInt(), b.readUtf(128), b.readVarLong(), b.readVarLong()));

   public boolean sameCast(int entity, String moveId, long startTick) {
      return this.caster == entity && this.start == startTick && this.move.equals(moveId);
   }

   public Type<MoveHitFlashPayload> type() {
      return TYPE;
   }
}
