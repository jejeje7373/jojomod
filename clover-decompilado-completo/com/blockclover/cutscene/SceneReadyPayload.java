package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SceneReadyPayload(int holdSeq, boolean built) implements CustomPacketPayload {
   public static final Type<SceneReadyPayload> TYPE = new Type(BlockClover.id("scene_ready"));
   public static final StreamCodec<ByteBuf, SceneReadyPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, SceneReadyPayload::holdSeq, ByteBufCodecs.BOOL, SceneReadyPayload::built, SceneReadyPayload::new
   );

   public static void handle(SceneReadyPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         SceneCamera.clientReady(player, payload.holdSeq(), payload.built());
      }
   }

   public Type<SceneReadyPayload> type() {
      return TYPE;
   }
}
