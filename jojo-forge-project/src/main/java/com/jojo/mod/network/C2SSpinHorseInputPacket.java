package com.jojo.mod.network;

import com.jojo.mod.spin.SpinHorseController;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2SSpinHorseInputPacket(float forward, float strafe, boolean sprint, boolean jump) {
   public static void encode(C2SSpinHorseInputPacket packet, FriendlyByteBuf buffer) {
      buffer.writeFloat(packet.forward);
      buffer.writeFloat(packet.strafe);
      buffer.writeBoolean(packet.sprint);
      buffer.writeBoolean(packet.jump);
   }

   public static C2SSpinHorseInputPacket decode(FriendlyByteBuf buffer) {
      float rawForward = buffer.readFloat();
      float rawStrafe = buffer.readFloat();
      return new C2SSpinHorseInputPacket(
         Float.isFinite(rawForward) ? Mth.clamp(rawForward, -1.0F, 1.0F) : 0.0F,
         Float.isFinite(rawStrafe) ? Mth.clamp(rawStrafe, -1.0F, 1.0F) : 0.0F,
         buffer.readBoolean(),
         buffer.readBoolean()
      );
   }

   public static void handle(C2SSpinHorseInputPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null) {
            SpinHorseController.acceptInput(player, packet.forward, packet.strafe, packet.sprint, packet.jump);
         }
      });
      context.setPacketHandled(true);
   }
}
