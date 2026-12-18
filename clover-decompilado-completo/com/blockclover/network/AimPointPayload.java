package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AimPointPayload(boolean active, Vec3 point, Vec3 rayStart) implements CustomPacketPayload {
   public static final Type<AimPointPayload> TYPE = new Type(BlockClover.id("aim_point"));
   public static final StreamCodec<FriendlyByteBuf, AimPointPayload> STREAM_CODEC = CustomPacketPayload.codec(AimPointPayload::write, AimPointPayload::read);

   public AimPointPayload(boolean active, Vec3 point, Vec3 rayStart) {
      point = point != null && point.isFinite() ? point : Vec3.ZERO;
      rayStart = rayStart != null && rayStart.isFinite() ? rayStart : Vec3.ZERO;
      this.active = active;
      this.point = point;
      this.rayStart = rayStart;
   }

   private static AimPointPayload read(FriendlyByteBuf buffer) {
      return new AimPointPayload(buffer.readBoolean(), vec(buffer), vec(buffer));
   }

   private static Vec3 vec(FriendlyByteBuf buffer) {
      return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
   }

   private void write(FriendlyByteBuf buffer) {
      buffer.writeBoolean(this.active);

      for (Vec3 v : new Vec3[]{this.point, this.rayStart}) {
         buffer.writeDouble(v.x);
         buffer.writeDouble(v.y);
         buffer.writeDouble(v.z);
      }
   }

   public Type<AimPointPayload> type() {
      return TYPE;
   }

   public static void handle(AimPointPayload payload, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverAimServer.update(player, payload.active() ? payload.point() : null, payload.rayStart());
         }
      });
   }
}
