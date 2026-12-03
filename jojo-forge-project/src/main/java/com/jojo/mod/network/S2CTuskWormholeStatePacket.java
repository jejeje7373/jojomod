package com.jojo.mod.network;

import com.jojo.mod.client.animation.TuskWormholeClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskWormholeStatePacket(int playerId, boolean active, Vec3 surfaceNormal, int targetId) {
   public static void encode(S2CTuskWormholeStatePacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.playerId);
      buffer.writeBoolean(packet.active);
      if (packet.active) {
         Vec3 normal = packet.surfaceNormal == null ? new Vec3(0.0, 1.0, 0.0) : packet.surfaceNormal;
         buffer.writeFloat((float)normal.x);
         buffer.writeFloat((float)normal.y);
         buffer.writeFloat((float)normal.z);
         buffer.writeVarInt(packet.targetId + 1);
      }
   }

   public static S2CTuskWormholeStatePacket decode(FriendlyByteBuf buffer) {
      int playerId = buffer.readVarInt();
      boolean active = buffer.readBoolean();
      return !active
         ? new S2CTuskWormholeStatePacket(playerId, false, new Vec3(0.0, 1.0, 0.0), -1)
         : new S2CTuskWormholeStatePacket(
            playerId, true, new Vec3((double)buffer.readFloat(), (double)buffer.readFloat(), (double)buffer.readFloat()), buffer.readVarInt() - 1
         );
   }

   public static void handle(S2CTuskWormholeStatePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(
               Dist.CLIENT, () -> () -> TuskWormholeClientState.update(packet.playerId, packet.active, packet.surfaceNormal, packet.targetId)
            )
      );
      context.setPacketHandled(true);
   }
}
