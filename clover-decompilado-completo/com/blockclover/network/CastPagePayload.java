package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CastPagePayload(int page, int request) implements CustomPacketPayload {
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.serverAudit") && Boolean.parseBoolean(System.getenv("CLOVER_QA_TWO_PLAYER"));
   public static final Type<CastPagePayload> TYPE = new Type(BlockClover.id("cast_page"));
   public static final StreamCodec<ByteBuf, CastPagePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, CastPagePayload::page, ByteBufCodecs.VAR_INT, CastPagePayload::request, CastPagePayload::new
   );

   public Type<CastPagePayload> type() {
      return TYPE;
   }

   public static void handle(CastPagePayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            boolean accepted = CloverPages.cast(player, request.page());
            if (AUDIT) {
               CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
               int page = request.page();
               String move = book != null && page >= 0 && page < book.moves().size() ? book.moves().get(page).id() : "invalid_page";
               ServerSkillTwoPlayerDirector.recordCastRequest(player, move, request.request(), accepted);
            }

            context.reply(new CastPageReplyPayload(request.request()));
         }
      });
   }
}
