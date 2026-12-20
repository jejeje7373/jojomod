package com.jojo.mod.network;

import com.jojo.mod.client.screen.NpcDialogueScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2COpenNpcDialoguePacket(
   int entityId,
   String speakerName,
   String subtitle,
   String badgeText,
   int badgeColor,
   String bodyText,
   List<Option> options,
   int affinityScore,
   String affinityLabel
) {
   public static final byte STYLE_NORMAL = 0;
   public static final byte STYLE_QUEST = 1;
   public static final byte STYLE_DANGER = 2;
   public static final byte STYLE_CLOSE = 3;

   public S2COpenNpcDialoguePacket(
      int entityId,
      String speakerName,
      String subtitle,
      String badgeText,
      int badgeColor,
      String bodyText,
      List<Option> options
   ) {
      this(entityId, speakerName, subtitle, badgeText, badgeColor, bodyText, options, -1, "");
   }

   public record Option(String id, String label, byte style) {
   }

   public static S2COpenNpcDialoguePacket close() {
      return new S2COpenNpcDialoguePacket(-1, "", "", "", 0xFFD4A44C, "", List.of(), -1, "");
   }

   public static void encode(S2COpenNpcDialoguePacket packet, FriendlyByteBuf buffer) {
      buffer.writeInt(packet.entityId());
      buffer.writeUtf(packet.speakerName() == null ? "" : packet.speakerName(), 96);
      buffer.writeUtf(packet.subtitle() == null ? "" : packet.subtitle(), 96);
      buffer.writeUtf(packet.badgeText() == null ? "" : packet.badgeText(), 64);
      buffer.writeInt(packet.badgeColor());
      buffer.writeUtf(packet.bodyText() == null ? "" : packet.bodyText(), 1024);
      buffer.writeInt(packet.affinityScore());
      buffer.writeUtf(packet.affinityLabel() == null ? "" : packet.affinityLabel(), 64);
      List<Option> opts = packet.options() == null ? List.of() : packet.options();
      buffer.writeVarInt(opts.size());
      for (Option opt : opts) {
         buffer.writeUtf(opt.id() == null ? "" : opt.id(), 64);
         buffer.writeUtf(opt.label() == null ? "" : opt.label(), 96);
         buffer.writeByte(opt.style());
      }
   }

   public static S2COpenNpcDialoguePacket decode(FriendlyByteBuf buffer) {
      int entityId = buffer.readInt();
      String speakerName = buffer.readUtf(96);
      String subtitle = buffer.readUtf(96);
      String badgeText = buffer.readUtf(64);
      int badgeColor = buffer.readInt();
      String bodyText = buffer.readUtf(1024);
      int affinityScore = buffer.readInt();
      String affinityLabel = buffer.readUtf(64);
      int count = Math.min(12, Math.max(0, buffer.readVarInt()));
      List<Option> options = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
         options.add(new Option(buffer.readUtf(64), buffer.readUtf(96), buffer.readByte()));
      }
      return new S2COpenNpcDialoguePacket(entityId, speakerName, subtitle, badgeText, badgeColor, bodyText, options, affinityScore, affinityLabel);
   }

   public static void handle(S2COpenNpcDialoguePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NpcDialogueScreen.handlePacket(packet)));
      context.setPacketHandled(true);
   }
}
