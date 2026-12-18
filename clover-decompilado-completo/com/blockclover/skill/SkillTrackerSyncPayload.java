package com.blockclover.skill;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record SkillTrackerSyncPayload(int entityId, boolean enabled, String book, List<String> nodes) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final int MAX_NODES = 64;
   public static final Type<SkillTrackerSyncPayload> TYPE = new Type(BlockClover.id("skill_tracker_sync"));
   public static final StreamCodec<FriendlyByteBuf, SkillTrackerSyncPayload> STREAM_CODEC = CustomPacketPayload.codec(
      SkillTrackerSyncPayload::write, SkillTrackerSyncPayload::read
   );

   public SkillTrackerSyncPayload(int entityId, boolean enabled, String book, List<String> nodes) {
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

      this.entityId = entityId;
      this.enabled = enabled;
      this.book = book;
      this.nodes = nodes;
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeBoolean(this.enabled);
      buf.writeUtf(this.book, 64);
      buf.writeVarInt(this.nodes.size());

      for (String id : this.nodes) {
         buf.writeUtf(id, 64);
      }
   }

   private static SkillTrackerSyncPayload read(FriendlyByteBuf buf) {
      int entityId = buf.readVarInt();
      boolean enabled = buf.readBoolean();
      String book = buf.readUtf(64);
      int count = buf.readVarInt();
      if (count >= 0 && count <= 64) {
         List<String> nodes = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            nodes.add(buf.readUtf(64));
         }

         return new SkillTrackerSyncPayload(entityId, enabled, book, nodes);
      } else {
         throw new IllegalArgumentException("Invalid tracker skill node count: " + count);
      }
   }

   public Type<SkillTrackerSyncPayload> type() {
      return TYPE;
   }
}
