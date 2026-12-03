package com.jojo.mod.network;

import com.jojo.mod.client.stand.TheWorldClientData;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CTheWorldCombatPacket {
   private final int[] cooldownTicks;
   private final int[] cooldownTotalTicks;
   private final boolean standOwned;
   private final boolean timeStopCharging;
   private final int timeStopChargeTicks;
   private final boolean knifeCharging;
   private final int knifeChargeTicks;
   private final int counterReadyTicks;
   private final int rushType;
   private final boolean timeStopActive;
   private final boolean counterTimeStop;
   private final UUID timeStopOwner;
   private final boolean localPlayerIsTimeStopOwner;
   private final int timeStopOwnerStandEntityId;
   private final int timeStopRemainingTicks;
   private final int timeStopTotalTicks;

   public S2CTheWorldCombatPacket(
      int[] cooldownTicks,
      int[] cooldownTotalTicks,
      boolean standOwned,
      boolean timeStopCharging,
      int timeStopChargeTicks,
      boolean knifeCharging,
      int knifeChargeTicks,
      int counterReadyTicks,
      int rushType,
      boolean timeStopActive,
      boolean counterTimeStop,
      UUID timeStopOwner,
      boolean localPlayerIsTimeStopOwner,
      int timeStopOwnerStandEntityId,
      int timeStopRemainingTicks,
      int timeStopTotalTicks
   ) {
      this.cooldownTicks = copy(cooldownTicks);
      this.cooldownTotalTicks = copy(cooldownTotalTicks);
      this.standOwned = standOwned;
      this.timeStopCharging = timeStopCharging;
      this.timeStopChargeTicks = Math.max(0, timeStopChargeTicks);
      this.knifeCharging = knifeCharging;
      this.knifeChargeTicks = Math.max(0, knifeChargeTicks);
      this.counterReadyTicks = Math.max(0, counterReadyTicks);
      this.rushType = Math.max(0, rushType);
      this.timeStopActive = timeStopActive;
      this.counterTimeStop = timeStopActive && counterTimeStop;
      this.timeStopOwner = timeStopOwner;
      this.localPlayerIsTimeStopOwner = localPlayerIsTimeStopOwner;
      this.timeStopOwnerStandEntityId = timeStopOwnerStandEntityId;
      this.timeStopRemainingTicks = Math.max(0, timeStopRemainingTicks);
      this.timeStopTotalTicks = Math.max(0, timeStopTotalTicks);
   }

   public int[] cooldownTicks() {
      return copy(this.cooldownTicks);
   }

   public int[] cooldownTotalTicks() {
      return copy(this.cooldownTotalTicks);
   }

   public boolean standOwned() {
      return this.standOwned;
   }

   public boolean timeStopCharging() {
      return this.timeStopCharging;
   }

   public int timeStopChargeTicks() {
      return this.timeStopChargeTicks;
   }

   public boolean knifeCharging() {
      return this.knifeCharging;
   }

   public int knifeChargeTicks() {
      return this.knifeChargeTicks;
   }

   public int counterReadyTicks() {
      return this.counterReadyTicks;
   }

   public int rushType() {
      return this.rushType;
   }

   public boolean timeStopActive() {
      return this.timeStopActive;
   }

   public boolean counterTimeStop() {
      return this.counterTimeStop;
   }

   public UUID timeStopOwner() {
      return this.timeStopOwner;
   }

   public boolean localPlayerIsTimeStopOwner() {
      return this.localPlayerIsTimeStopOwner;
   }

   public int timeStopOwnerStandEntityId() {
      return this.timeStopOwnerStandEntityId;
   }

   public int timeStopRemainingTicks() {
      return this.timeStopRemainingTicks;
   }

   public int timeStopTotalTicks() {
      return this.timeStopTotalTicks;
   }

   public static void encode(S2CTheWorldCombatPacket packet, FriendlyByteBuf buffer) {
      for (int slot = 1; slot <= 5; slot++) {
         buffer.writeVarInt(packet.cooldownTicks[slot]);
      }

      for (int slot = 1; slot <= 5; slot++) {
         buffer.writeVarInt(packet.cooldownTotalTicks[slot]);
      }

      buffer.writeBoolean(packet.standOwned);
      buffer.writeBoolean(packet.timeStopCharging);
      buffer.writeVarInt(packet.timeStopChargeTicks);
      buffer.writeBoolean(packet.knifeCharging);
      buffer.writeVarInt(packet.knifeChargeTicks);
      buffer.writeVarInt(packet.counterReadyTicks);
      buffer.writeByte(packet.rushType);
      buffer.writeBoolean(packet.timeStopActive);
      buffer.writeBoolean(packet.counterTimeStop);
      buffer.writeBoolean(packet.timeStopOwner != null);
      if (packet.timeStopOwner != null) {
         buffer.writeUUID(packet.timeStopOwner);
      }

      buffer.writeBoolean(packet.localPlayerIsTimeStopOwner);
      buffer.writeVarInt(packet.timeStopOwnerStandEntityId);
      buffer.writeVarInt(packet.timeStopRemainingTicks);
      buffer.writeVarInt(packet.timeStopTotalTicks);
   }

   public static S2CTheWorldCombatPacket decode(FriendlyByteBuf buffer) {
      int[] cooldowns = new int[6];
      int[] totals = new int[6];

      for (int slot = 1; slot <= 5; slot++) {
         cooldowns[slot] = Math.max(0, buffer.readVarInt());
      }

      for (int slot = 1; slot <= 5; slot++) {
         totals[slot] = Math.max(0, buffer.readVarInt());
      }

      boolean standOwned = buffer.readBoolean();
      boolean charging = buffer.readBoolean();
      int chargeTicks = buffer.readVarInt();
      boolean knifeCharging = buffer.readBoolean();
      int knifeChargeTicks = buffer.readVarInt();
      int counterTicks = buffer.readVarInt();
      int rushType = buffer.readByte();
      boolean active = buffer.readBoolean();
      boolean counterTimeStop = buffer.readBoolean();
      UUID owner = buffer.readBoolean() ? buffer.readUUID() : null;
      boolean localOwner = buffer.readBoolean();
      int ownerStandEntityId = buffer.readVarInt();
      int remaining = buffer.readVarInt();
      int total = buffer.readVarInt();
      return new S2CTheWorldCombatPacket(
         cooldowns,
         totals,
         standOwned,
         charging,
         chargeTicks,
         knifeCharging,
         knifeChargeTicks,
         counterTicks,
         rushType,
         active,
         counterTimeStop,
         owner,
         localOwner,
         ownerStandEntityId,
         remaining,
         total
      );
   }

   public static void handle(S2CTheWorldCombatPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TheWorldClientData.apply(packet)));
      context.setPacketHandled(true);
   }

   private static int[] copy(int[] source) {
      int[] result = new int[6];
      if (source != null) {
         System.arraycopy(source, 0, result, 0, Math.min(source.length, result.length));
      }

      for (int i = 0; i < result.length; i++) {
         result[i] = Math.max(0, result[i]);
      }

      return result;
   }
}
