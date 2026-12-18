package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.TrainingRules;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TrainStatPayload(String stat, int points, int request) implements CustomPacketPayload {
   public static final int MAX_STAT_CHARS = 16;
   public static final int MAX_POINTS = 1000;
   public static final int MAX_PER_TICK = Stat.values().length;
   private static final Map<ServerPlayer, long[]> RECENT = new WeakHashMap<>();
   public static final Type<TrainStatPayload> TYPE = new Type(BlockClover.id("train_stat"));
   public static final StreamCodec<ByteBuf, TrainStatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(16),
      TrainStatPayload::stat,
      ByteBufCodecs.VAR_INT,
      TrainStatPayload::points,
      ByteBufCodecs.VAR_INT,
      TrainStatPayload::request,
      TrainStatPayload::new
   );

   public TrainStatPayload(String stat, int points) {
      this(stat, points, 0);
   }

   public TrainStatPayload(String stat, int points, int request) {
      stat = stat == null ? "" : (stat.length() > 16 ? stat.substring(0, 16) : stat);
      points = Math.max(1, Math.min(1000, points));
      this.stat = stat;
      this.points = points;
      this.request = request;
   }

   public Type<TrainStatPayload> type() {
      return TYPE;
   }

   public static void handle(TrainStatPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player && CloverStats.canAllocate(player)) {
         long tick = CloverStats.worldClock(player);
         long[] recent = RECENT.computeIfAbsent(player, p -> new long[]{tick, 0L});
         if (recent[0] != tick) {
            recent[0] = tick;
            recent[1] = 0L;
         }

         if (++recent[1] <= MAX_PER_TICK) {
            Stat stat = Stat.byId(payload.stat());
            if (stat == null) {
               BlockClover.LOGGER.debug("Stats: {} asked to train an unknown stat '{}'", player.getPlainTextName(), payload.stat());
               PacketDistributor.sendToPlayer(player, new TrainResultPayload(payload.request(), payload.stat(), null), new CustomPacketPayload[0]);
            } else {
               TrainingRules.Result result = CloverStats.train(player, stat, payload.points());
               if (result != TrainingRules.Result.OK) {
                  BlockClover.LOGGER
                     .debug("Stats: {} could not train {} by {}: {}", new Object[]{player.getPlainTextName(), stat.id(), payload.points(), result});
               }

               PacketDistributor.sendToPlayer(player, new TrainResultPayload(payload.request(), stat.id(), result), new CustomPacketPayload[0]);
               if (result == TrainingRules.Result.OK) {
                  StoryHooks.spentPoints(player);
               }
            }
         }
      }
   }
}
