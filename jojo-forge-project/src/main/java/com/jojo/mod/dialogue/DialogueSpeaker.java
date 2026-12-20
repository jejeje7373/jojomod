package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/**
 * Immutable speaker profile defining display metadata, typewriter speed, voice sound, pitch variance,
 * and optional portrait texture for an NPC participating in dialogue.
 */
public record DialogueSpeaker(
   String id,
   String displayName,
   ResourceLocation voiceSoundId,
   float voiceBasePitch,
   float voicePitchVariance,
   float voiceVolume,
   float typewriterCharsPerTick,
   @Nullable ResourceLocation portraitTexture
) {
   public static DialogueSpeaker forNpc(AbstractSmartNpcEntity npc) {
      String speakerName = npc.getNpcSpeakerName();
      return switch (npc.getNpcIdentity()) {
         case YEFRI -> new DialogueSpeaker(
            "yefri",
            speakerName,
            SoundEvents.NOTE_BLOCK_PLING.value().getLocation(),
            1.25F,
            0.16F,
            0.24F,
            2.4F,
            null
         );
         case FUKO -> new DialogueSpeaker(
            "fuko",
            speakerName,
            SoundEvents.NOTE_BLOCK_CHIME.value().getLocation(),
            1.38F,
            0.10F,
            0.22F,
            1.85F,
            null
         );
         case SILAS -> new DialogueSpeaker(
            "silas",
            speakerName,
            SoundEvents.NOTE_BLOCK_BASS.value().getLocation(),
            0.72F,
            0.08F,
            0.26F,
            1.50F,
            null
         );
         case HABITANT -> new DialogueSpeaker(
            "habitant",
            speakerName,
            SoundEvents.NOTE_BLOCK_HARP.value().getLocation(),
            1.05F,
            0.14F,
            0.22F,
            2.0F,
            null
         );
      };
   }
}
