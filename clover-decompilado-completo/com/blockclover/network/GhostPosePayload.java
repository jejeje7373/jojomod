package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record GhostPosePayload(int id, Vec3 feet, float yaw, boolean moving, boolean crouching, boolean remove) implements CustomPacketPayload {
   public static final Type<GhostPosePayload> TYPE = new Type(BlockClover.id("ghost_pose"));
   public static final StreamCodec<FriendlyByteBuf, GhostPosePayload> CODEC = CustomPacketPayload.codec((pose, buf) -> {
      buf.writeVarInt(pose.id);
      buf.writeByte((pose.remove ? 1 : 0) | (pose.moving ? 2 : 0) | (pose.crouching ? 4 : 0));
      if (!pose.remove) {
         writeCoordinate(buf, pose.feet.x);
         writeCoordinate(buf, pose.feet.y);
         writeCoordinate(buf, pose.feet.z);
         buf.writeByte(Math.round(pose.yaw * 256.0F / 360.0F));
      }
   }, buf -> {
      int id = buf.readVarInt();
      int flags = buf.readUnsignedByte();
      if ((flags & 1) != 0) {
         return removal(id);
      } else {
         Vec3 feet = new Vec3(readCoordinate(buf), readCoordinate(buf), readCoordinate(buf));
         return new GhostPosePayload(id, feet, buf.readByte() * 360.0F / 256.0F, (flags & 2) != 0, (flags & 4) != 0, false);
      }
   });

   private static void writeCoordinate(FriendlyByteBuf buf, double value) {
      long grid = Math.round(value * 256.0);
      buf.writeVarLong(grid << 1 ^ grid >> 63);
   }

   private static double readCoordinate(FriendlyByteBuf buf) {
      long encoded = buf.readVarLong();
      return (encoded >>> 1 ^ -(encoded & 1L)) / 256.0;
   }

   public static GhostPosePayload removal(int id) {
      return new GhostPosePayload(id, Vec3.ZERO, 0.0F, false, false, true);
   }

   public Type<GhostPosePayload> type() {
      return TYPE;
   }
}
