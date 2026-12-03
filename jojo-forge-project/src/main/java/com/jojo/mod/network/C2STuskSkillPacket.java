package com.jojo.mod.network;

import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2STuskSkillPacket(
   int slot,
   byte action,
   boolean hasAimRay,
   Vec3 aimStart,
   Vec3 aimDirection,
   boolean hasPalmAnchors,
   Vec3 rightPalm,
   Vec3 leftPalm,
   boolean hasArmMidpointAnchors,
   Vec3 rightArmMidpoint,
   Vec3 rightArmMidpointNormal,
   Vec3 leftArmMidpoint,
   Vec3 leftArmMidpointNormal,
   boolean hasHeadAnchors,
   Vec3 rightHead,
   Vec3 rightHeadNormal,
   Vec3 leftHead,
   Vec3 leftHeadNormal,
   float forwardInput,
   float leftInput
) {
   public static final byte START = 0;
   public static final byte STOP = 1;
   public static final byte PRESS = 2;
   public static final byte AIM_UPDATE = 3;

   public C2STuskSkillPacket(int slot, byte action) {
      this(
         slot,
         action,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         0.0F,
         0.0F
      );
   }

   public C2STuskSkillPacket(int slot, byte action, Vec3 aimStart, Vec3 aimDirection) {
      this(
         slot,
         action,
         true,
         aimStart == null ? Vec3.ZERO : aimStart,
         aimDirection == null ? Vec3.ZERO : aimDirection,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         false,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         Vec3.ZERO,
         0.0F,
         0.0F
      );
   }

   public C2STuskSkillPacket(int slot, byte action, Vec3 aimStart, Vec3 aimDirection, Vec3 rightPalm, Vec3 leftPalm) {
      this(slot, action, aimStart, aimDirection, rightPalm, leftPalm, null, null, null, null, 0.0F, 0.0F);
   }

   public C2STuskSkillPacket(
      int slot,
      byte action,
      Vec3 aimStart,
      Vec3 aimDirection,
      Vec3 rightPalm,
      Vec3 leftPalm,
      Vec3 rightArmMidpoint,
      Vec3 rightArmMidpointNormal,
      Vec3 leftArmMidpoint,
      Vec3 leftArmMidpointNormal,
      float forwardInput,
      float leftInput
   ) {
      this(
         slot,
         action,
         aimStart,
         aimDirection,
         rightPalm,
         leftPalm,
         rightArmMidpoint,
         rightArmMidpointNormal,
         leftArmMidpoint,
         leftArmMidpointNormal,
         null,
         null,
         null,
         null,
         forwardInput,
         leftInput
      );
   }

   public C2STuskSkillPacket(
      int slot,
      byte action,
      Vec3 aimStart,
      Vec3 aimDirection,
      Vec3 rightPalm,
      Vec3 leftPalm,
      Vec3 rightArmMidpoint,
      Vec3 rightArmMidpointNormal,
      Vec3 leftArmMidpoint,
      Vec3 leftArmMidpointNormal,
      Vec3 rightHead,
      Vec3 rightHeadNormal,
      Vec3 leftHead,
      Vec3 leftHeadNormal,
      float forwardInput,
      float leftInput
   ) {
      this(
         slot,
         action,
         true,
         aimStart == null ? Vec3.ZERO : aimStart,
         aimDirection == null ? Vec3.ZERO : aimDirection,
         rightPalm != null && leftPalm != null,
         rightPalm == null ? Vec3.ZERO : rightPalm,
         leftPalm == null ? Vec3.ZERO : leftPalm,
         rightArmMidpoint != null && rightArmMidpointNormal != null && leftArmMidpoint != null && leftArmMidpointNormal != null,
         rightArmMidpoint == null ? Vec3.ZERO : rightArmMidpoint,
         rightArmMidpointNormal == null ? Vec3.ZERO : rightArmMidpointNormal,
         leftArmMidpoint == null ? Vec3.ZERO : leftArmMidpoint,
         leftArmMidpointNormal == null ? Vec3.ZERO : leftArmMidpointNormal,
         rightHead != null && rightHeadNormal != null && leftHead != null && leftHeadNormal != null,
         rightHead == null ? Vec3.ZERO : rightHead,
         rightHeadNormal == null ? Vec3.ZERO : rightHeadNormal,
         leftHead == null ? Vec3.ZERO : leftHead,
         leftHeadNormal == null ? Vec3.ZERO : leftHeadNormal,
         forwardInput,
         leftInput
      );
   }

   public static void encode(C2STuskSkillPacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.slot);
      buffer.writeByte(packet.action);
      buffer.writeBoolean(packet.hasAimRay);
      if (packet.hasAimRay) {
         writeVec3(buffer, packet.aimStart);
         writeVec3(buffer, packet.aimDirection);
      }

      buffer.writeBoolean(packet.hasPalmAnchors);
      if (packet.hasPalmAnchors) {
         writeVec3(buffer, packet.rightPalm);
         writeVec3(buffer, packet.leftPalm);
      }

      buffer.writeBoolean(packet.hasArmMidpointAnchors);
      if (packet.hasArmMidpointAnchors) {
         writeVec3(buffer, packet.rightArmMidpoint);
         writeVec3(buffer, packet.rightArmMidpointNormal);
         writeVec3(buffer, packet.leftArmMidpoint);
         writeVec3(buffer, packet.leftArmMidpointNormal);
      }

      buffer.writeBoolean(packet.hasHeadAnchors);
      if (packet.hasHeadAnchors) {
         writeVec3(buffer, packet.rightHead);
         writeVec3(buffer, packet.rightHeadNormal);
         writeVec3(buffer, packet.leftHead);
         writeVec3(buffer, packet.leftHeadNormal);
      }

      buffer.writeFloat(packet.forwardInput);
      buffer.writeFloat(packet.leftInput);
   }

   public static C2STuskSkillPacket decode(FriendlyByteBuf buffer) {
      int slot = buffer.readUnsignedByte();
      byte action = buffer.readByte();
      boolean hasAimRay = buffer.readBoolean();
      Vec3 aimStart = Vec3.ZERO;
      Vec3 aimDirection = Vec3.ZERO;
      if (hasAimRay) {
         aimStart = readVec3(buffer);
         aimDirection = readVec3(buffer);
      }

      boolean hasPalmAnchors = buffer.readBoolean();
      Vec3 rightPalm = Vec3.ZERO;
      Vec3 leftPalm = Vec3.ZERO;
      if (hasPalmAnchors) {
         rightPalm = readVec3(buffer);
         leftPalm = readVec3(buffer);
      }

      boolean hasArmMidpointAnchors = buffer.readBoolean();
      Vec3 rightArmMidpoint = Vec3.ZERO;
      Vec3 rightArmMidpointNormal = Vec3.ZERO;
      Vec3 leftArmMidpoint = Vec3.ZERO;
      Vec3 leftArmMidpointNormal = Vec3.ZERO;
      if (hasArmMidpointAnchors) {
         rightArmMidpoint = readVec3(buffer);
         rightArmMidpointNormal = readVec3(buffer);
         leftArmMidpoint = readVec3(buffer);
         leftArmMidpointNormal = readVec3(buffer);
      }

      boolean hasHeadAnchors = buffer.readBoolean();
      Vec3 rightHead = Vec3.ZERO;
      Vec3 rightHeadNormal = Vec3.ZERO;
      Vec3 leftHead = Vec3.ZERO;
      Vec3 leftHeadNormal = Vec3.ZERO;
      if (hasHeadAnchors) {
         rightHead = readVec3(buffer);
         rightHeadNormal = readVec3(buffer);
         leftHead = readVec3(buffer);
         leftHeadNormal = readVec3(buffer);
      }

      float forwardInput = buffer.readFloat();
      float leftInput = buffer.readFloat();
      return new C2STuskSkillPacket(
         slot,
         action,
         hasAimRay,
         aimStart,
         aimDirection,
         hasPalmAnchors,
         rightPalm,
         leftPalm,
         hasArmMidpointAnchors,
         rightArmMidpoint,
         rightArmMidpointNormal,
         leftArmMidpoint,
         leftArmMidpointNormal,
         hasHeadAnchors,
         rightHead,
         rightHeadNormal,
         leftHead,
         leftHeadNormal,
         forwardInput,
         leftInput
      );
   }

   public static void handle(C2STuskSkillPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
               TuskCombatHandler.handleSkill(
                  player,
                  packet.slot,
                  packet.action,
                  packet.hasAimRay ? packet.aimStart : null,
                  packet.hasAimRay ? packet.aimDirection : null,
                  packet.hasPalmAnchors ? packet.rightPalm : null,
                  packet.hasPalmAnchors ? packet.leftPalm : null,
                  packet.hasArmMidpointAnchors ? packet.rightArmMidpoint : null,
                  packet.hasArmMidpointAnchors ? packet.rightArmMidpointNormal : null,
                  packet.hasArmMidpointAnchors ? packet.leftArmMidpoint : null,
                  packet.hasArmMidpointAnchors ? packet.leftArmMidpointNormal : null,
                  packet.hasHeadAnchors ? packet.rightHead : null,
                  packet.hasHeadAnchors ? packet.rightHeadNormal : null,
                  packet.hasHeadAnchors ? packet.leftHead : null,
                  packet.hasHeadAnchors ? packet.leftHeadNormal : null,
                  packet.forwardInput,
                  packet.leftInput
               );
            }
         }
      );
      context.setPacketHandled(true);
   }

   private static void writeVec3(FriendlyByteBuf buffer, Vec3 value) {
      buffer.writeDouble(value.x);
      buffer.writeDouble(value.y);
      buffer.writeDouble(value.z);
   }

   private static Vec3 readVec3(FriendlyByteBuf buffer) {
      return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
   }
}
