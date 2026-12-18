package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record HageOverlookCutscenePayload(boolean active, long startTick, boolean preview, boolean skippable, String scene, double holdAt, int holdSeq)
   implements CustomPacketPayload {
   public static final Type<HageOverlookCutscenePayload> TYPE = new Type(BlockClover.id("hage_overlook_cutscene"));
   public static final StreamCodec<FriendlyByteBuf, HageOverlookCutscenePayload> STREAM_CODEC = CustomPacketPayload.codec(
      HageOverlookCutscenePayload::write, HageOverlookCutscenePayload::read
   );
   public static final HageOverlookCutscenePayload STOP = new HageOverlookCutscenePayload(false, -1L, false, false, "", -1.0, 0);

   private static HageOverlookCutscenePayload read(FriendlyByteBuf buf) {
      return new HageOverlookCutscenePayload(
         buf.readBoolean(), buf.readVarLong(), buf.readBoolean(), buf.readBoolean(), buf.readUtf(64), buf.readDouble(), buf.readVarInt()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.active);
      buf.writeVarLong(this.startTick);
      buf.writeBoolean(this.preview);
      buf.writeBoolean(this.skippable);
      buf.writeUtf(this.scene, 64);
      buf.writeDouble(this.holdAt);
      buf.writeVarInt(this.holdSeq);
   }

   public Type<HageOverlookCutscenePayload> type() {
      return TYPE;
   }
}
