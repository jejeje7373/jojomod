package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.squad.Squads;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SquadRobeTogglePayload(boolean show) implements CustomPacketPayload {
   public static final Type<SquadRobeTogglePayload> TYPE = new Type(BlockClover.id("squad_robe_toggle"));
   public static final StreamCodec<ByteBuf, SquadRobeTogglePayload> STREAM_CODEC = ByteBufCodecs.BOOL
      .map(SquadRobeTogglePayload::new, SquadRobeTogglePayload::show);

   public Type<SquadRobeTogglePayload> type() {
      return TYPE;
   }

   public static void handle(SquadRobeTogglePayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player && player.isAlive() && !Squads.squad(player).isEmpty() && CloverAppearances.tryRequest(player)) {
         Squads.setShowRobe(player, payload.show());
      }
   }
}
