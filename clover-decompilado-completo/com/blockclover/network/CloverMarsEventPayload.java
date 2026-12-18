package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverMarsEventPayload(int casterId, String move, long start, String event, int step, int targetId, Vec3 origin, Vec3 pos, float yaw, long tick)
   implements CustomPacketPayload {
   public static final Type<CloverMarsEventPayload> TYPE = new Type(BlockClover.id("mars_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverMarsEventPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.casterId);
         b.writeUtf(p.move, 80);
         b.writeVarLong(p.start);
         b.writeUtf(p.event, 16);
         b.writeByte(p.step);
         b.writeVarInt(p.targetId);
         Vec3.STREAM_CODEC.encode(b, p.origin);
         Vec3.STREAM_CODEC.encode(b, p.pos);
         b.writeFloat(p.yaw);
         b.writeVarLong(p.tick);
      },
      b -> new CloverMarsEventPayload(
         b.readVarInt(),
         b.readUtf(80),
         b.readVarLong(),
         b.readUtf(16),
         b.readByte(),
         b.readVarInt(),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         b.readFloat(),
         b.readVarLong()
      )
   );

   public String key() {
      if (this.step < 0) {
         return this.move;
      } else if (this.event.equals("plant")) {
         return this.step == 0 ? "left" : "right";
      } else {
         String var1 = this.move;

         return switch (var1) {
            case "mars_harpe" -> "blade" + this.step;
            case "mars_talos_puppet_cluster" -> "puppet" + this.step;
            case "mars_laevateinn" -> this.step == 0 ? "sweep_left" : (this.step == 1 ? "sweep_right" : "chop");
            case "mars_heavy_armored_titan" -> this.step == 0 ? "jab" : (this.step == 1 ? "hook" : "slam");
            default -> this.move;
         };
      }
   }

   public Type<CloverMarsEventPayload> type() {
      return TYPE;
   }
}
