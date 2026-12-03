package com.jojo.mod.network;

import com.jojo.mod.client.animation.TuskGlideClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskGlideStatePacket(int playerId, boolean active, Vec3 normal, Vec3 direction, Vec3 velocity) {
   public static void encode(S2CTuskGlideStatePacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.playerId);
      buffer.writeBoolean(packet.active);
      if (packet.active) {
         writeVector(buffer, packet.normal);
         writeVector(buffer, packet.direction);
         writeVector(buffer, packet.velocity);
      }
   }

   public static S2CTuskGlideStatePacket decode(FriendlyByteBuf buffer) {
      int playerId = buffer.readVarInt();
      boolean active = buffer.readBoolean();
      return !active
         ? new S2CTuskGlideStatePacket(playerId, false, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO)
         : new S2CTuskGlideStatePacket(playerId, true, readVector(buffer), readVector(buffer), readVector(buffer));
   }

   public static void handle(S2CTuskGlideStatePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(
               Dist.CLIENT, () -> () -> TuskGlideClientState.update(packet.playerId, packet.active, packet.normal, packet.direction, packet.velocity)
            )
      );
      context.setPacketHandled(true);
   }

   private static void writeVector(FriendlyByteBuf buffer, Vec3 vector) {
      Vec3 safe = vector == null ? Vec3.ZERO : vector;
      buffer.writeFloat((float)safe.x);
      buffer.writeFloat((float)safe.y);
      buffer.writeFloat((float)safe.z);
   }

   private static Vec3 readVector(FriendlyByteBuf buffer) {
      return new Vec3((double)buffer.readFloat(), (double)buffer.readFloat(), (double)buffer.readFloat());
   }
}
