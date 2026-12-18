package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.stats.TrainingRules;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import org.jspecify.annotations.Nullable;

public record TrainResultPayload(int request, String stat, @Nullable TrainingRules.Result result) implements CustomPacketPayload {
   public static final Type<TrainResultPayload> TYPE = new Type(BlockClover.id("train_result"));
   public static final StreamCodec<ByteBuf, TrainResultPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      TrainResultPayload::request,
      ByteBufCodecs.stringUtf8(16),
      TrainResultPayload::stat,
      ByteBufCodecs.VAR_INT,
      TrainResultPayload::code,
      TrainResultPayload::new
   );

   public TrainResultPayload(int request, String stat, TrainingRules.Result result) {
      stat = stat == null ? "" : (stat.length() > 16 ? stat.substring(0, 16) : stat);
      this.request = request;
      this.stat = stat;
      this.result = result;
   }

   private TrainResultPayload(int request, String stat, int code) {
      this(request, stat, code >= 0 && code < TrainingRules.Result.values().length ? TrainingRules.Result.values()[code] : null);
   }

   public int code() {
      return this.result == null ? -1 : this.result.ordinal();
   }

   public Type<TrainResultPayload> type() {
      return TYPE;
   }
}
