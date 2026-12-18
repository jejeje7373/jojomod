package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatResetRules;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public record ResetStatsPayload(int request) implements CustomPacketPayload {
   private static final Map<ServerGamePacketListenerImpl, ResetStatsPayload.Requests> REQUESTS = new WeakHashMap<>();
   public static final Type<ResetStatsPayload> TYPE = new Type(BlockClover.id("reset_stats"));
   public static final StreamCodec<ByteBuf, ResetStatsPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ResetStatsPayload::request, ResetStatsPayload::new
   );

   public Type<ResetStatsPayload> type() {
      return TYPE;
   }

   public static void handle(ResetStatsPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player && payload.request() > 0) {
         ResetStatsPayload.Requests requests = REQUESTS.computeIfAbsent(player.connection, connection -> new ResetStatsPayload.Requests());
         boolean fresh = StatResetRules.nextRequest(requests.lastRequest, payload.request());
         boolean repeat = requests.lastSuccess != null && requests.lastSuccess.request() == payload.request();
         if (fresh || repeat) {
            if (fresh) {
               requests.lastRequest = payload.request();
            }

            if (CloverStats.canAllocate(player) && !CloverTaskLock.sceneActive(player)) {
               long tick = CloverStats.worldClock(player);
               if (requests.lastTick != tick) {
                  requests.lastTick = tick;
                  FightCueOrigin.run(player, () -> answer(player, payload.request(), requests, !fresh));
               }
            }
         }
      }
   }

   private static void answer(ServerPlayer player, int id, ResetStatsPayload.Requests requests, boolean repeat) {
      if (repeat && requests.lastSuccess != null) {
         PacketDistributor.sendToPlayer(player, requests.lastSuccess, new CustomPacketPayload[0]);
      } else {
         StatResetRules.Result result = CloverStats.requestReset(player);
         ResetResultPayload answer = new ResetResultPayload(
            id, result, CloverStats.resetWaitSeconds(player, result == StatResetRules.Result.COOLDOWN), CloverStats.stats(player).unspent(CloverStats.table())
         );
         if (result == StatResetRules.Result.OK) {
            requests.lastSuccess = answer;
         }

         PacketDistributor.sendToPlayer(player, answer, new CustomPacketPayload[0]);
      }
   }

   private static final class Requests {
      int lastRequest;
      long lastTick = Long.MIN_VALUE;
      @Nullable
      ResetResultPayload lastSuccess;
   }
}
