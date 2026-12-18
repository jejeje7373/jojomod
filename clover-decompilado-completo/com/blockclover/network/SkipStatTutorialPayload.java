package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.stats.StatTutorial;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SkipStatTutorialPayload() implements CustomPacketPayload {
   public static final SkipStatTutorialPayload INSTANCE = new SkipStatTutorialPayload();
   public static final Type<SkipStatTutorialPayload> TYPE = new Type(BlockClover.id("skip_stat_tutorial"));
   public static final StreamCodec<ByteBuf, SkipStatTutorialPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

   public Type<SkipStatTutorialPayload> type() {
      return TYPE;
   }

   public static void handle(SkipStatTutorialPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         StatTutorial.skip(player);
      }
   }
}
