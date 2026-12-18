package com.blockclover.skill;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record SkillCastSyncPayload(int casterId, int castId, String book, List<String> nodes) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final int MAX_NODES = 64;
   public static final Type<SkillCastSyncPayload> TYPE = new Type(BlockClover.id("skill_cast_sync"));
   public static final StreamCodec<FriendlyByteBuf, SkillCastSyncPayload> STREAM_CODEC = CustomPacketPayload.codec(
      SkillCastSyncPayload::write, SkillCastSyncPayload::read
   );

   public SkillCastSyncPayload(int casterId, int castId, String book, List<String> nodes) {
      book = book == null ? "" : (book.length() > 64 ? book.substring(0, 64) : book);
      if (nodes != null && !nodes.isEmpty()) {
         int n = Math.min(nodes.size(), 64);
         List<String> copy = new ArrayList<>(n);

         for (int i = 0; i < n; i++) {
            String id = nodes.get(i);
            copy.add(id == null ? "" : (id.length() > 64 ? id.substring(0, 64) : id));
         }

         nodes = List.copyOf(copy);
      } else {
         nodes = List.of();
      }

      this.casterId = casterId;
      this.castId = castId;
      this.book = book;
      this.nodes = nodes;
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.casterId);
      buf.writeInt(this.castId);
      buf.writeUtf(this.book, 64);
      buf.writeVarInt(this.nodes.size());

      for (String id : this.nodes) {
         buf.writeUtf(id, 64);
      }
   }

   private static SkillCastSyncPayload read(FriendlyByteBuf buf) {
      int casterId = buf.readVarInt();
      int castId = buf.readInt();
      String book = buf.readUtf(64);
      int count = buf.readVarInt();
      if (count >= 0 && count <= 64) {
         List<String> nodes = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            nodes.add(buf.readUtf(64));
         }

         return new SkillCastSyncPayload(casterId, castId, book, nodes);
      } else {
         throw new IllegalArgumentException("Invalid cast skill node count: " + count);
      }
   }

   public Type<SkillCastSyncPayload> type() {
      return TYPE;
   }
}
