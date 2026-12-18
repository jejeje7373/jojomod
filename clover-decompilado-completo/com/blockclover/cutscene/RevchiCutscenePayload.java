package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record RevchiCutscenePayload(boolean active, long startTick, Vec3 origin, boolean preview, boolean skippable) implements CustomPacketPayload {
   public static final Type<RevchiCutscenePayload> TYPE = new Type(BlockClover.id("revchi_cutscene"));
   public static final StreamCodec<FriendlyByteBuf, RevchiCutscenePayload> STREAM_CODEC = CustomPacketPayload.codec(
      RevchiCutscenePayload::write, RevchiCutscenePayload::read
   );
   public static final RevchiCutscenePayload STOP = new RevchiCutscenePayload(false, -1L, Vec3.ZERO, false, false);

   private static RevchiCutscenePayload read(FriendlyByteBuf buf) {
      return new RevchiCutscenePayload(
         buf.readBoolean(), buf.readVarLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readBoolean(), buf.readBoolean()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.active);
      buf.writeVarLong(this.startTick);
      buf.writeDouble(this.origin.x);
      buf.writeDouble(this.origin.y);
      buf.writeDouble(this.origin.z);
      buf.writeBoolean(this.preview);
      buf.writeBoolean(this.skippable);
   }

   public Type<RevchiCutscenePayload> type() {
      return TYPE;
   }
}
