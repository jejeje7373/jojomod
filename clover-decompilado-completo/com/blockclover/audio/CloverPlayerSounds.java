package com.blockclover.audio;

import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightPackets;
import com.blockclover.npc.CloverFighter;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity;

public final class CloverPlayerSounds {
   private CloverPlayerSounds() {
   }

   public static void play(ServerLevel level, LivingEntity actor, Vec3 point, SoundEvent sound, SoundSource source, float volume, float pitch) {
      if (actor instanceof ServerPlayer owner) {
         FightCueOrigin.run(actor, () -> level.playSound(owner, point.x, point.y, point.z, sound, source, volume, pitch));
         if (owner.connection != null) {
            Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
            AtEntity event = EventHooks.onPlaySoundAtEntity(owner, holder, source, volume, pitch);
            if (!event.isCanceled() && event.getSound() != null) {
               FightPackets.send(
                  owner,
                  new ClientboundSoundEntityPacket(
                     event.getSound(), event.getSource(), owner, event.getNewVolume(), event.getNewPitch(), level.getRandom().nextLong()
                  )
               );
            }
         }
      } else if (actor instanceof CloverFighter story && story.storyOwner() != null) {
         FightCueOrigin.run(actor, () -> {
            for (ServerPlayer viewer : level.getChunkSource().chunkMap.getPlayersWatching(actor)) {
               playTo(viewer, point, sound, source, volume, pitch);
            }
         });
      } else {
         FightCueOrigin.sound(level, actor, point, sound, source, volume, pitch);
      }
   }

   public static void playTo(ServerPlayer viewer, Vec3 point, SoundEvent sound, SoundSource source, float volume, float pitch) {
      if (viewer.connection != null) {
         FightPackets.send(
            viewer,
            new ClientboundSoundPacket(
               BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, point.x, point.y, point.z, volume, pitch, viewer.getRandom().nextLong()
            )
         );
      }
   }
}
