package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RevchiCutsceneCancelPayload() implements CustomPacketPayload {
   public static final RevchiCutsceneCancelPayload INSTANCE = new RevchiCutsceneCancelPayload();
   public static final Type<RevchiCutsceneCancelPayload> TYPE = new Type(BlockClover.id("revchi_cutscene_cancel"));
   public static final StreamCodec<ByteBuf, RevchiCutsceneCancelPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

   public static void handle(RevchiCutsceneCancelPayload ignored, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         RevchiAmbushCutscene.cancel(player);
      }
   }

   public Type<RevchiCutsceneCancelPayload> type() {
      return TYPE;
   }
}
