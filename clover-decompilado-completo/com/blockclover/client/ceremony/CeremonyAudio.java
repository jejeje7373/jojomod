package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.client.audio.CloverSceneMusic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class CeremonyAudio {
   private static CloverSceneMusic harp;
   private static CeremonyAudio.Bed hall;
   private static final List<SoundInstance> effects = new ArrayList<>();
   private static final List<String> played = new ArrayList<>();
   private static double previous = -1.0;

   private CeremonyAudio() {
   }

   private static SoundEvent event(String id) {
      return SoundEvent.createVariableRangeEvent(BlockClover.id("ceremony_" + id));
   }

   static boolean musicPlaying() {
      return harp != null && Minecraft.getInstance().getSoundManager().isActive(harp);
   }

   static List<String> played() {
      return List.copyOf(played);
   }

   static float musicGain() {
      return harp == null ? 0.0F : harp.gain();
   }

   static float roomGain() {
      return hall == null ? 0.0F : hall.gain();
   }

   static void update(boolean inside, boolean active, boolean talking, boolean finished, int leaf, double seconds) {
      Minecraft minecraft = Minecraft.getInstance();
      SoundManager sounds = minecraft.getSoundManager();
      if ((inside || active) && (!finished || active)) {
         double left = active ? CeremonyDirector.duration(leaf) - seconds : Double.POSITIVE_INFINITY;
         double music = CeremonyDirector.MUSIC_GAIN * Math.clamp(left / CeremonyDirector.MUSIC_FADE, 0.0, 1.0);
         double room = !active && !talking ? CeremonyDirector.ROOM_WALK : CeremonyDirector.ROOM_SCENE;
         if (active && leaf != 3) {
            double t = CeremonyDirector.phase(seconds, CeremonyDirector.ROOM_FADE_AT, CeremonyDirector.ROOM_FADE_AT + CeremonyDirector.ROOM_FADE);
            room += (CeremonyDirector.ROOM_HUSH - room) * t;
         }

         if (harp == null) {
            minecraft.getMusicManager().stopPlaying();
            harp = new CloverSceneMusic(event("a_new_town"), music, true);
            sounds.play(harp);
         }

         if (hall == null) {
            hall = new CeremonyAudio.Bed("hall", SoundSource.AMBIENT, room);
            sounds.play(hall);
         }

         if (minecraft.level.getGameTime() % 20L == 0L) {
            if (!sounds.isActive(harp)) {
               sounds.play(harp);
            }

            if (!sounds.isActive(hall)) {
               sounds.play(hall);
            }
         }

         harp.gain(music);
         hall.gain(room);
         if (active) {
            for (CeremonyDirector.Cue cue : CeremonyDirector.cues(leaf)) {
               if (previous < cue.at() && cue.at() <= seconds && seconds - cue.at() < 0.4) {
                  SimpleSoundInstance effect = SimpleSoundInstance.forLocalAmbience(event(cue.sound()), 1.0F, cue.gain());
                  effects.add(effect);
                  sounds.play(effect);
                  played.add(cue.sound());
               }
            }

            previous = seconds;
         }
      } else {
         stop();
      }
   }

   static void start() {
      stopEffects();
      played.clear();
   }

   static void stopEffects() {
      SoundManager manager = Minecraft.getInstance().getSoundManager();

      for (SoundInstance sound : effects) {
         manager.stop(sound);
      }

      effects.clear();
      previous = -1.0;
   }

   static void stop() {
      if (harp != null || hall != null || !effects.isEmpty()) {
         SoundManager manager = Minecraft.getInstance().getSoundManager();
         if (harp != null) {
            manager.stop(harp);
         }

         if (hall != null) {
            manager.stop(hall);
         }

         harp = null;
         hall = null;
         stopEffects();
      }
   }

   private static final class Bed extends AbstractTickableSoundInstance {
      Bed(String cue, SoundSource source, double gain) {
         super(CeremonyAudio.event(cue), source, SoundInstance.createUnseededRandom());
         this.looping = true;
         this.relative = true;
         this.attenuation = Attenuation.NONE;
         this.volume = (float)gain;
      }

      void gain(double value) {
         this.volume = (float)value;
      }

      float gain() {
         return this.volume;
      }

      public boolean canStartSilent() {
         return true;
      }

      public void tick() {
      }
   }
}
