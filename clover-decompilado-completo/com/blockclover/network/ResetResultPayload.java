package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.stats.StatResetRules;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import org.jspecify.annotations.Nullable;

public record ResetResultPayload(int request, @Nullable StatResetRules.Result result, int waitSeconds, int unspent) implements CustomPacketPayload {
   public static final Type<ResetResultPayload> TYPE = new Type(BlockClover.id("reset_result"));
   public static final StreamCodec<ByteBuf, ResetResultPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      ResetResultPayload::request,
      ByteBufCodecs.VAR_INT,
      ResetResultPayload::code,
      ByteBufCodecs.VAR_INT,
      ResetResultPayload::waitSeconds,
      ByteBufCodecs.VAR_INT,
      ResetResultPayload::unspent,
      ResetResultPayload::new
   );

   private ResetResultPayload(int request, int code, int waitSeconds, int unspent) {
      this(request, code >= 0 && code < StatResetRules.Result.values().length ? StatResetRules.Result.values()[code] : null, waitSeconds, unspent);
   }

   public int code() {
      return this.result == null ? -1 : this.result.ordinal();
   }

   public Type<ResetResultPayload> type() {
      return TYPE;
   }
}
