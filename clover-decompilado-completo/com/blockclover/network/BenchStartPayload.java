package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record BenchStartPayload(int figures, int distance, int warmupSeconds, int sampleSeconds, boolean variedLooks) implements CustomPacketPayload {
   public static final int MAX_WARMUP_SECONDS = 60;
   public static final int MAX_SAMPLE_SECONDS = 120;
   public static final Type<BenchStartPayload> TYPE = new Type(BlockClover.id("bench_start"));
   public static final StreamCodec<ByteBuf, BenchStartPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      BenchStartPayload::figures,
      ByteBufCodecs.VAR_INT,
      BenchStartPayload::distance,
      ByteBufCodecs.VAR_INT,
      BenchStartPayload::warmupSeconds,
      ByteBufCodecs.VAR_INT,
      BenchStartPayload::sampleSeconds,
      ByteBufCodecs.BOOL,
      BenchStartPayload::variedLooks,
      BenchStartPayload::new
   );

   public BenchStartPayload(int figures, int distance, int warmupSeconds, int sampleSeconds, boolean variedLooks) {
      figures = Math.max(0, Math.min(100, figures));
      distance = Math.max(1, Math.min(64, distance));
      warmupSeconds = Math.max(0, Math.min(60, warmupSeconds));
      sampleSeconds = Math.max(1, Math.min(120, sampleSeconds));
      this.figures = figures;
      this.distance = distance;
      this.warmupSeconds = warmupSeconds;
      this.sampleSeconds = sampleSeconds;
      this.variedLooks = variedLooks;
   }

   public Type<BenchStartPayload> type() {
      return TYPE;
   }
}
