package com.blockclover.combat;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record ControlLockPayload(int kind, int ticks) implements CustomPacketPayload {
   public static final int STUN = 0;
   public static final int BIND = 1;
   public static final int MAX_TICKS = 200;
   public static final Type<ControlLockPayload> TYPE = new Type(BlockClover.id("control_lock"));
   public static final StreamCodec<FriendlyByteBuf, ControlLockPayload> STREAM_CODEC = CustomPacketPayload.codec((p, buf) -> {
      buf.writeByte(p.kind);
      buf.writeVarInt(p.ticks);
   }, buf -> new ControlLockPayload(buf.readByte(), buf.readVarInt()));

   public ControlLockPayload(int kind, int ticks) {
      kind = kind == 1 ? 1 : 0;
      ticks = Math.max(0, Math.min(200, ticks));
      this.kind = kind;
      this.ticks = ticks;
   }

   public Type<ControlLockPayload> type() {
      return TYPE;
   }
}
