package com.blockclover.skill;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SkillConfirmPayload(String book, List<String> nodes, int revision) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final int MAX_NODES = 64;
   public static final Type<SkillConfirmPayload> TYPE = new Type(BlockClover.id("skill_confirm"));
   public static final StreamCodec<FriendlyByteBuf, SkillConfirmPayload> STREAM_CODEC = CustomPacketPayload.codec(
      SkillConfirmPayload::write, SkillConfirmPayload::read
   );

   public SkillConfirmPayload(String book, List<String> nodes, int revision) {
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

      revision = Math.max(0, revision);
      this.book = book;
      this.nodes = nodes;
      this.revision = revision;
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.book, 64);
      buf.writeVarInt(this.nodes.size());

      for (String id : this.nodes) {
         buf.writeUtf(id, 64);
      }

      buf.writeVarInt(this.revision);
   }

   private static SkillConfirmPayload read(FriendlyByteBuf buf) {
      String book = buf.readUtf(64);
      int count = buf.readVarInt();
      if (count >= 0 && count <= 64) {
         List<String> nodes = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            nodes.add(buf.readUtf(64));
         }

         int revision = buf.readVarInt();
         return new SkillConfirmPayload(book, nodes, revision);
      } else {
         throw new IllegalArgumentException("Invalid skill confirm node count: " + count);
      }
   }

   public static void handle(SkillConfirmPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         CloverSkills.handleConfirmRequest(player, payload.book(), payload.nodes(), payload.revision());
      }
   }

   public Type<SkillConfirmPayload> type() {
      return TYPE;
   }
}
