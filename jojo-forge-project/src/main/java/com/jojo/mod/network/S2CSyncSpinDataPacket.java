package com.jojo.mod.network;

import com.jojo.mod.client.network.SpinClientPacketHandlers;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CSyncSpinDataPacket(
   boolean spinUser,
   boolean bookStarted,
   int completedLessons,
   boolean corpseLeftArmBound,
   boolean sunflowerObserved,
   boolean nautilusObserved,
   boolean companionHorseAssigned,
   UUID companionHorseUuid,
   boolean lessonFiveRead,
   int horseStamina,
   int horseSpin,
   int spinVisualGauge,
   boolean spinCharging,
   boolean spinChargeMounted,
   boolean goldenRectangleReady,
   int spinDecayDelayTicks,
   boolean completeGoldenRotationActive
) {
   public static void encode(S2CSyncSpinDataPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.spinUser);
      buffer.writeBoolean(packet.bookStarted);
      buffer.writeByte(packet.completedLessons);
      buffer.writeBoolean(packet.corpseLeftArmBound);
      buffer.writeBoolean(packet.sunflowerObserved);
      buffer.writeBoolean(packet.nautilusObserved);
      buffer.writeBoolean(packet.companionHorseAssigned);
      buffer.writeBoolean(packet.companionHorseUuid != null);
      if (packet.companionHorseUuid != null) {
         buffer.writeUUID(packet.companionHorseUuid);
      }

      buffer.writeBoolean(packet.lessonFiveRead);
      buffer.writeVarInt(Math.max(0, packet.horseStamina));
      buffer.writeVarInt(Math.max(0, packet.horseSpin));
      buffer.writeVarInt(Math.max(0, packet.spinVisualGauge));
      buffer.writeBoolean(packet.spinCharging);
      buffer.writeBoolean(packet.spinChargeMounted);
      buffer.writeBoolean(packet.goldenRectangleReady);
      buffer.writeVarInt(packet.spinDecayDelayTicks);
      buffer.writeBoolean(packet.completeGoldenRotationActive);
   }

   public static S2CSyncSpinDataPacket decode(FriendlyByteBuf buffer) {
      boolean spinUser = buffer.readBoolean();
      boolean bookStarted = buffer.readBoolean();
      int completedLessons = Math.max(0, Math.min(5, buffer.readUnsignedByte()));
      boolean corpseLeftArmBound = buffer.readBoolean();
      boolean sunflowerObserved = buffer.readBoolean();
      boolean nautilusObserved = buffer.readBoolean();
      boolean companionAssigned = buffer.readBoolean();
      UUID companionUuid = buffer.readBoolean() ? buffer.readUUID() : null;
      boolean lessonFiveRead = buffer.readBoolean();
      return new S2CSyncSpinDataPacket(
         spinUser,
         bookStarted,
         completedLessons,
         corpseLeftArmBound,
         sunflowerObserved,
         nautilusObserved,
         companionAssigned,
         companionUuid,
         lessonFiveRead,
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readVarInt(),
         buffer.readBoolean()
      );
   }

   public static void handle(S2CSyncSpinDataPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SpinClientPacketHandlers.handleSync(packet)));
      context.setPacketHandled(true);
   }
}
