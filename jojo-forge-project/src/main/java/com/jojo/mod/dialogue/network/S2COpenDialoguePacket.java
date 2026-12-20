package com.jojo.mod.dialogue.network;

import com.jojo.mod.dialogue.client.DialogueScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * Server -> Client packet opening or updating the RPG dialogue UI for an SBL NPC.
 */
public record S2COpenDialoguePacket(
   int entityId,
   String nodeId,
   String speakerName,
   String subtitle,
   String badgeText,
   int badgeColor,
   String bodyText,
   int reputation,
   String reputationLabel,
   int affinityScore,
   String affinityLabel,
   String voiceSoundId,
   float voiceBasePitch,
   float voicePitchVariance,
   float voiceVolume,
   float typewriterSpeed,
   String portraitTexture,
   List<OptionData> options
) {
   public record OptionData(String id, String label, byte style) {
   }

   public static S2COpenDialoguePacket close() {
      return new S2COpenDialoguePacket(
         -1, "", "", "", "", 0xFFD4A44C, "", 0, "", -1, "",
         "minecraft:block.note_block.harp", 1.0F, 0.12F, 0.22F, 2.0F, "", List.of()
      );
   }

   public static void encode(S2COpenDialoguePacket pkt, FriendlyByteBuf buf) {
      buf.writeInt(pkt.entityId());
      buf.writeUtf(pkt.nodeId() == null ? "" : pkt.nodeId(), 64);
      buf.writeUtf(pkt.speakerName() == null ? "" : pkt.speakerName(), 96);
      buf.writeUtf(pkt.subtitle() == null ? "" : pkt.subtitle(), 96);
      buf.writeUtf(pkt.badgeText() == null ? "" : pkt.badgeText(), 64);
      buf.writeInt(pkt.badgeColor());
      buf.writeUtf(pkt.bodyText() == null ? "" : pkt.bodyText(), 1024);
      buf.writeInt(pkt.reputation());
      buf.writeUtf(pkt.reputationLabel() == null ? "" : pkt.reputationLabel(), 48);
      buf.writeInt(pkt.affinityScore());
      buf.writeUtf(pkt.affinityLabel() == null ? "" : pkt.affinityLabel(), 64);
      buf.writeUtf(pkt.voiceSoundId() == null ? "" : pkt.voiceSoundId(), 128);
      buf.writeFloat(pkt.voiceBasePitch());
      buf.writeFloat(pkt.voicePitchVariance());
      buf.writeFloat(pkt.voiceVolume());
      buf.writeFloat(pkt.typewriterSpeed());
      buf.writeUtf(pkt.portraitTexture() == null ? "" : pkt.portraitTexture(), 160);
      List<OptionData> opts = pkt.options() == null ? List.of() : pkt.options();
      buf.writeVarInt(opts.size());
      for (OptionData opt : opts) {
         buf.writeUtf(opt.id() == null ? "" : opt.id(), 64);
         buf.writeUtf(opt.label() == null ? "" : opt.label(), 128);
         buf.writeByte(opt.style());
      }
   }

   public static S2COpenDialoguePacket decode(FriendlyByteBuf buf) {
      int entityId = buf.readInt();
      String nodeId = buf.readUtf(64);
      String speakerName = buf.readUtf(96);
      String subtitle = buf.readUtf(96);
      String badgeText = buf.readUtf(64);
      int badgeColor = buf.readInt();
      String bodyText = buf.readUtf(1024);
      int reputation = buf.readInt();
      String reputationLabel = buf.readUtf(48);
      int affinityScore = buf.readInt();
      String affinityLabel = buf.readUtf(64);
      String voiceSoundId = buf.readUtf(128);
      float rawPitch = buf.readFloat();
      float voiceBasePitch = Float.isFinite(rawPitch) ? Mth.clamp(rawPitch, 0.5F, 2.0F) : 1.0F;
      float rawVar = buf.readFloat();
      float voicePitchVariance = Float.isFinite(rawVar) ? Mth.clamp(rawVar, 0.0F, 0.5F) : 0.12F;
      float rawVol = buf.readFloat();
      float voiceVolume = Float.isFinite(rawVol) ? Mth.clamp(rawVol, 0.0F, 1.0F) : 0.22F;
      float rawSpeed = buf.readFloat();
      float typewriterSpeed = Float.isFinite(rawSpeed) ? Mth.clamp(rawSpeed, 0.4F, 12.0F) : 2.0F;
      String portraitTexture = buf.readUtf(160);
      int count = Math.min(16, Math.max(0, buf.readVarInt()));
      List<OptionData> options = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
         options.add(new OptionData(buf.readUtf(64), buf.readUtf(128), buf.readByte()));
      }
      return new S2COpenDialoguePacket(
         entityId, nodeId, speakerName, subtitle, badgeText, badgeColor,
         bodyText, reputation, reputationLabel, affinityScore, affinityLabel,
         voiceSoundId, voiceBasePitch, voicePitchVariance, voiceVolume, typewriterSpeed, portraitTexture, options
      );
   }

   public static void handle(S2COpenDialoguePacket packet, Supplier<Context> contextSupplier) {
      Context ctx = contextSupplier.get();
      ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DialogueScreen.handlePacket(packet)));
      ctx.setPacketHandled(true);
   }
}
