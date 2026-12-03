package com.jojo.mod.network;

import com.jojo.mod.client.sound.TuskSoundController;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskSoundPacket(
   int keyEntityId, int followEntityId, ResourceLocation soundId, byte action, boolean nonSpatial, Vec3 position, float volume, float pitch
) {
   public static final byte PLAY_UNINTERRUPTED = 0;
   public static final byte PLAY_RESTART = 1;
   public static final byte PLAY_CONTROLLED = 2;
   public static final byte STOP_CONTROLLED = 3;

   public static void encode(S2CTuskSoundPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.keyEntityId);
      buffer.writeVarInt(packet.followEntityId);
      buffer.writeResourceLocation(packet.soundId);
      buffer.writeByte(packet.action);
      buffer.writeBoolean(packet.nonSpatial);
      Vec3 position = packet.position == null ? Vec3.ZERO : packet.position;
      buffer.writeDouble(position.x);
      buffer.writeDouble(position.y);
      buffer.writeDouble(position.z);
      buffer.writeFloat(packet.volume);
      buffer.writeFloat(packet.pitch);
   }

   public static S2CTuskSoundPacket decode(FriendlyByteBuf buffer) {
      return new S2CTuskSoundPacket(
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readResourceLocation(),
         buffer.readByte(),
         buffer.readBoolean(),
         new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
         buffer.readFloat(),
         buffer.readFloat()
      );
   }

   public static void handle(S2CTuskSoundPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TuskSoundController.handle(packet)));
      context.setPacketHandled(true);
   }
}
