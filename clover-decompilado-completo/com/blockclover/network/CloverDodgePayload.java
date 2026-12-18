package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.DodgeLog;
import com.blockclover.combat.telemetry.CombatTelemetry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public record CloverDodgePayload(int entityId, long startTick, int strafe, int forward, float yaw, int travelTicks, Vec3 travel, Vec3 origin)
   implements CustomPacketPayload {
   public static final Type<CloverDodgePayload> TYPE = new Type(BlockClover.id("dodge_start"));
   public static final StreamCodec<FriendlyByteBuf, CloverDodgePayload> CODEC = CustomPacketPayload.codec(
      (dodge, buf) -> {
         buf.writeVarInt(dodge.entityId);
         buf.writeVarLong(dodge.startTick);
         buf.writeByte(dodge.strafe);
         buf.writeByte(dodge.forward);
         buf.writeFloat(dodge.yaw);
         buf.writeVarInt(dodge.travelTicks);
         Vec3.STREAM_CODEC.encode(buf, dodge.travel);
         Vec3.STREAM_CODEC.encode(buf, dodge.origin);
      },
      buf -> new CloverDodgePayload(
         buf.readVarInt(),
         buf.readVarLong(),
         buf.readByte(),
         buf.readByte(),
         buf.readFloat(),
         buf.readVarInt(),
         (Vec3)Vec3.STREAM_CODEC.decode(buf),
         (Vec3)Vec3.STREAM_CODEC.decode(buf)
      )
   );

   public static void send(ServerPlayer player, long startTick, int strafe, int forward, int travelTicks, Vec3 travel) {
      send(player, startTick, strafe, forward, travelTicks, travel, player.getYRot());
   }

   public static void send(ServerPlayer player, long startTick, int strafe, int forward, int travelTicks, Vec3 travel, float yaw) {
      CombatTelemetry.onPlayerDodge(player, startTick);
      DodgeLog.started(player, startTick);
      int side = strafe == 0 && forward == 0 ? 1 : strafe;
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         player, new CloverDodgePayload(player.getId(), startTick, side, forward, yaw, travelTicks, travel, player.position()), new CustomPacketPayload[0]
      );
   }

   public Type<CloverDodgePayload> type() {
      return TYPE;
   }
}
