package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.Arrays;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CSyncVampireDataPacket {
   private final boolean vampire;
   private final boolean combatMode;
   private final int comboIndex;
   private final int attackCooldown;
   private final int attackMoveLockTicks;
   private final int[] skillCooldownTicks;
   private final int[] skillCooldownTotalTicks;

   public S2CSyncVampireDataPacket(
      boolean vampire, boolean combatMode, int comboIndex, int attackCooldown, int attackMoveLockTicks, int[] skillCooldownTicks, int[] skillCooldownTotalTicks
   ) {
      this.vampire = vampire;
      this.combatMode = combatMode;
      this.comboIndex = comboIndex;
      this.attackCooldown = attackCooldown;
      this.attackMoveLockTicks = attackMoveLockTicks;
      this.skillCooldownTicks = copySkillArray(skillCooldownTicks);
      this.skillCooldownTotalTicks = copySkillArray(skillCooldownTotalTicks);
   }

   public boolean vampire() {
      return this.vampire;
   }

   public boolean combatMode() {
      return this.combatMode;
   }

   public int comboIndex() {
      return this.comboIndex;
   }

   public int attackCooldown() {
      return this.attackCooldown;
   }

   public int attackMoveLockTicks() {
      return this.attackMoveLockTicks;
   }

   public int[] skillCooldownTicks() {
      return Arrays.copyOf(this.skillCooldownTicks, this.skillCooldownTicks.length);
   }

   public int[] skillCooldownTotalTicks() {
      return Arrays.copyOf(this.skillCooldownTotalTicks, this.skillCooldownTotalTicks.length);
   }

   public static void encode(S2CSyncVampireDataPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.vampire);
      buffer.writeBoolean(packet.combatMode);
      buffer.writeInt(packet.comboIndex);
      buffer.writeInt(packet.attackCooldown);
      buffer.writeInt(packet.attackMoveLockTicks);

      for (int slot = 1; slot <= 5; slot++) {
         buffer.writeVarInt(packet.skillCooldownTicks[slot]);
      }

      for (int slot = 1; slot <= 5; slot++) {
         buffer.writeVarInt(packet.skillCooldownTotalTicks[slot]);
      }
   }

   public static S2CSyncVampireDataPacket decode(FriendlyByteBuf buffer) {
      boolean vampire = buffer.readBoolean();
      boolean combatMode = buffer.readBoolean();
      int comboIndex = buffer.readInt();
      int attackCooldown = buffer.readInt();
      int attackMoveLockTicks = buffer.readInt();
      int[] skillCooldownTicks = new int[6];
      int[] skillCooldownTotalTicks = new int[6];

      for (int slot = 1; slot <= 5; slot++) {
         skillCooldownTicks[slot] = Math.max(0, buffer.readVarInt());
      }

      for (int slot = 1; slot <= 5; slot++) {
         skillCooldownTotalTicks[slot] = Math.max(0, buffer.readVarInt());
      }

      return new S2CSyncVampireDataPacket(vampire, combatMode, comboIndex, attackCooldown, attackMoveLockTicks, skillCooldownTicks, skillCooldownTotalTicks);
   }

   public static void handle(S2CSyncVampireDataPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleSyncVampireData(packet)));
      context.setPacketHandled(true);
   }

   private static int[] copySkillArray(int[] source) {
      int[] result = new int[6];
      if (source == null) {
         return result;
      } else {
         int length = Math.min(source.length, result.length);

         for (int index = 0; index < length; index++) {
            result[index] = Math.max(0, source[index]);
         }

         return result;
      }
   }
}
