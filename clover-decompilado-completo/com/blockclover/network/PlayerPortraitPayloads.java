package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.PlayerPortraitKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public final class PlayerPortraitPayloads {
   public static final int MAX_SNAPSHOT = 4096;

   private PlayerPortraitPayloads() {
   }

   private static void writeKey(FriendlyByteBuf buf, PlayerPortraitKey key) {
      buf.writeVarLong(key.lo());
      buf.writeVarLong(key.hi());
   }

   private static PlayerPortraitKey readKey(FriendlyByteBuf buf) {
      return new PlayerPortraitKey(buf.readVarLong(), buf.readVarLong());
   }

   public record Snapshot(Map<UUID, PlayerPortraitKey> keys) implements CustomPacketPayload {
      public static final Type<PlayerPortraitPayloads.Snapshot> TYPE = new Type(BlockClover.id("player_portraits_snapshot"));
      public static final StreamCodec<FriendlyByteBuf, PlayerPortraitPayloads.Snapshot> CODEC = CustomPacketPayload.codec((msg, buf) -> {
         int n = Math.min(msg.keys.size(), 4096);
         buf.writeVarInt(n);
         int wrote = 0;

         for (Entry<UUID, PlayerPortraitKey> e : msg.keys.entrySet()) {
            if (wrote++ >= n) {
               break;
            }

            UUIDUtil.STREAM_CODEC.encode(buf, e.getKey());
            PlayerPortraitPayloads.writeKey(buf, e.getValue());
         }
      }, buf -> {
         int n = Math.clamp((long)buf.readVarInt(), 0, 4096);
         Map<UUID, PlayerPortraitKey> out = new LinkedHashMap<>(Math.min(n, 256));

         for (int i = 0; i < n; i++) {
            UUID id = (UUID)UUIDUtil.STREAM_CODEC.decode(buf);
            out.put(id, PlayerPortraitPayloads.readKey(buf));
         }

         return new PlayerPortraitPayloads.Snapshot(out);
      });

      public Snapshot(Map<UUID, PlayerPortraitKey> keys) {
         keys = Map.copyOf(keys);
         this.keys = keys;
      }

      public Type<PlayerPortraitPayloads.Snapshot> type() {
         return TYPE;
      }
   }

   public record Update(UUID player, PlayerPortraitKey key) implements CustomPacketPayload {
      public static final Type<PlayerPortraitPayloads.Update> TYPE = new Type(BlockClover.id("player_portrait_update"));
      public static final StreamCodec<FriendlyByteBuf, PlayerPortraitPayloads.Update> CODEC = CustomPacketPayload.codec((msg, buf) -> {
         UUIDUtil.STREAM_CODEC.encode(buf, msg.player);
         PlayerPortraitPayloads.writeKey(buf, msg.key);
      }, buf -> new PlayerPortraitPayloads.Update((UUID)UUIDUtil.STREAM_CODEC.decode(buf), PlayerPortraitPayloads.readKey(buf)));

      public Type<PlayerPortraitPayloads.Update> type() {
         return TYPE;
      }
   }
}
