package com.blockclover.network;

import com.blockclover.BlockClover;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public final class TabListStatusPayloads {
   public static final int MAX_SNAPSHOT = 4096;
   private static final int MAX_ID_LEN = 32;

   private TabListStatusPayloads() {
   }

   private static void writeEntry(FriendlyByteBuf buf, TabListStatusPayloads.Entry e) {
      buf.writeUtf(e.status(), 32);
      buf.writeUtf(e.squad(), 32);
   }

   private static TabListStatusPayloads.Entry readEntry(FriendlyByteBuf buf) {
      return new TabListStatusPayloads.Entry(buf.readUtf(32), buf.readUtf(32));
   }

   public record Entry(String status, String squad) {
      public static final TabListStatusPayloads.Entry EMPTY = new TabListStatusPayloads.Entry("", "");

      public Entry(String status, String squad) {
         status = status == null ? "" : status;
         squad = squad == null ? "" : squad;
         this.status = status;
         this.squad = squad;
      }
   }

   public record Remove(UUID player) implements CustomPacketPayload {
      public static final Type<TabListStatusPayloads.Remove> TYPE = new Type(BlockClover.id("tab_list_status_remove"));
      public static final StreamCodec<FriendlyByteBuf, TabListStatusPayloads.Remove> CODEC = CustomPacketPayload.codec(
         (msg, buf) -> UUIDUtil.STREAM_CODEC.encode(buf, msg.player), buf -> new TabListStatusPayloads.Remove((UUID)UUIDUtil.STREAM_CODEC.decode(buf))
      );

      public Type<TabListStatusPayloads.Remove> type() {
         return TYPE;
      }
   }

   public record Snapshot(Map<UUID, TabListStatusPayloads.Entry> entries) implements CustomPacketPayload {
      public static final Type<TabListStatusPayloads.Snapshot> TYPE = new Type(BlockClover.id("tab_list_status_snapshot"));
      public static final StreamCodec<FriendlyByteBuf, TabListStatusPayloads.Snapshot> CODEC = CustomPacketPayload.codec((msg, buf) -> {
         int n = Math.min(msg.entries.size(), 4096);
         buf.writeVarInt(n);
         int wrote = 0;

         for (Map.Entry<UUID, TabListStatusPayloads.Entry> e : msg.entries.entrySet()) {
            if (wrote++ >= n) {
               break;
            }

            UUIDUtil.STREAM_CODEC.encode(buf, e.getKey());
            TabListStatusPayloads.writeEntry(buf, e.getValue());
         }
      }, buf -> {
         int n = Math.clamp((long)buf.readVarInt(), 0, 4096);
         Map<UUID, TabListStatusPayloads.Entry> out = new LinkedHashMap<>(Math.min(n, 256));

         for (int i = 0; i < n; i++) {
            UUID id = (UUID)UUIDUtil.STREAM_CODEC.decode(buf);
            out.put(id, TabListStatusPayloads.readEntry(buf));
         }

         return new TabListStatusPayloads.Snapshot(out);
      });

      public Snapshot(Map<UUID, TabListStatusPayloads.Entry> entries) {
         entries = Map.copyOf(entries);
         this.entries = entries;
      }

      public Type<TabListStatusPayloads.Snapshot> type() {
         return TYPE;
      }
   }

   public record Update(UUID player, TabListStatusPayloads.Entry entry) implements CustomPacketPayload {
      public static final Type<TabListStatusPayloads.Update> TYPE = new Type(BlockClover.id("tab_list_status_update"));
      public static final StreamCodec<FriendlyByteBuf, TabListStatusPayloads.Update> CODEC = CustomPacketPayload.codec((msg, buf) -> {
         UUIDUtil.STREAM_CODEC.encode(buf, msg.player);
         TabListStatusPayloads.writeEntry(buf, msg.entry);
      }, buf -> new TabListStatusPayloads.Update((UUID)UUIDUtil.STREAM_CODEC.decode(buf), TabListStatusPayloads.readEntry(buf)));

      public Type<TabListStatusPayloads.Update> type() {
         return TYPE;
      }
   }
}
