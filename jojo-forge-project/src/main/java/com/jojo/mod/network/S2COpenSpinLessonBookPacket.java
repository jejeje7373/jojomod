package com.jojo.mod.network;

import com.jojo.mod.client.network.SpinClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2COpenSpinLessonBookPacket(int completedLessons, boolean corpseLeftArmBound, boolean sunflowerObserved, boolean nautilusObserved) {
   public static void encode(S2COpenSpinLessonBookPacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.completedLessons);
      buffer.writeBoolean(packet.corpseLeftArmBound);
      buffer.writeBoolean(packet.sunflowerObserved);
      buffer.writeBoolean(packet.nautilusObserved);
   }

   public static S2COpenSpinLessonBookPacket decode(FriendlyByteBuf buffer) {
      return new S2COpenSpinLessonBookPacket(
         Math.max(0, Math.min(5, buffer.readUnsignedByte())), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean()
      );
   }

   public static void handle(S2COpenSpinLessonBookPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SpinClientPacketHandlers.handleOpenLessonBook(packet)));
      context.setPacketHandled(true);
   }
}
