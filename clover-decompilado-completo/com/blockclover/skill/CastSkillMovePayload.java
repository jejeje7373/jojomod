package com.blockclover.skill;

import com.blockclover.BlockClover;
import com.blockclover.network.CastPageReplyPayload;
import com.blockclover.network.CloverNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

public record CastSkillMovePayload(String moveId, int request) implements CustomPacketPayload {
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.serverAudit") && Boolean.parseBoolean(System.getenv("CLOVER_QA_TWO_PLAYER"));
   public static final int MAX_ID = 64;
   public static final Type<CastSkillMovePayload> TYPE = new Type(BlockClover.id("cast_skill_move"));
   public static final StreamCodec<FriendlyByteBuf, CastSkillMovePayload> STREAM_CODEC = CustomPacketPayload.codec(
      CastSkillMovePayload::write, CastSkillMovePayload::read
   );
   static final IPayloadHandler<CastSkillMovePayload> GAMEPLAY_HANDLER = CloverNetwork.duringGameplay(CastSkillMovePayload::handle);

   public CastSkillMovePayload(String moveId, int request) {
      moveId = moveId == null ? "" : (moveId.length() > 64 ? moveId.substring(0, 64) : moveId);
      this.moveId = moveId;
      this.request = request;
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.moveId, 64);
      buf.writeVarInt(this.request);
   }

   private static CastSkillMovePayload read(FriendlyByteBuf buf) {
      return new CastSkillMovePayload(buf.readUtf(64), buf.readVarInt());
   }

   public static void handle(CastSkillMovePayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player && CloverSkills.admitMoveRequest(player)) {
         boolean accepted = CloverSkills.tryCastSkillMove(player, payload.moveId());
         if (AUDIT) {
            ServerSkillTwoPlayerDirector.recordCastRequest(player, payload.moveId(), payload.request(), accepted);
         }

         context.reply(new CastPageReplyPayload(payload.request()));
      }
   }

   public Type<CastSkillMovePayload> type() {
      return TYPE;
   }
}
