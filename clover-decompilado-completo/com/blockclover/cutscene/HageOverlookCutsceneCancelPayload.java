package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record HageOverlookCutsceneCancelPayload() implements CustomPacketPayload {
   public static final HageOverlookCutsceneCancelPayload INSTANCE = new HageOverlookCutsceneCancelPayload();
   public static final Type<HageOverlookCutsceneCancelPayload> TYPE = new Type(BlockClover.id("hage_overlook_cutscene_cancel"));
   public static final StreamCodec<ByteBuf, HageOverlookCutsceneCancelPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

   public static void handle(HageOverlookCutsceneCancelPayload ignored, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         HageOverlookCutscene.cancel(player);
      }
   }

   public Type<HageOverlookCutsceneCancelPayload> type() {
      return TYPE;
   }
}
