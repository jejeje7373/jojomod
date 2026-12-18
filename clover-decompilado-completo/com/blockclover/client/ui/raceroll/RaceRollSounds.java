package com.blockclover.client.ui.raceroll;

import com.blockclover.BlockClover;
import com.blockclover.mixin.SoundEngineChannelsAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.ChannelAccess.ChannelHandle;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

final class RaceRollSounds {
   private static final long FADE_MILLIS = 80L;
   private static final List<SoundInstance> PLAYING = new ArrayList<>();
   private static final Map<SoundInstance, Long> FADING = new HashMap<>();
   @Nullable
   static SoundEngine engine;
   @Nullable
   private static SoundInstance start;
   @Nullable
   private static SoundInstance swell;
   @Nullable
   private static RaceRollView.Roll roll;
   @Nullable
   private static RaceRollSoundRules.Spin spin;
   private static int planned = -1;

   private RaceRollSounds() {
   }

   @Nullable
   private static SoundInstance play(String name, double pitch, double volume) {
      SoundEvent event = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id("race_roll_" + name));
      if (event == null) {
         return null;
      } else {
         SoundInstance sound = SimpleSoundInstance.forUI(event, (float)pitch, (float)volume);
         Minecraft.getInstance().getSoundManager().play(sound);
         return sound;
      }
   }

   @Nullable
   private static SoundInstance playTracked(String name, double pitch, double volume) {
      PLAYING.removeIf(s -> !Minecraft.getInstance().getSoundManager().isActive(s));
      SoundInstance sound = play(name, pitch, volume);
      if (sound != null) {
         PLAYING.add(sound);
      }

      return sound;
   }

   static void start() {
      start = playTracked("start", 1.0, 1.0);
   }

   static void frame(RaceRollView view) {
      RaceRollView.Roll ro = view.roll;
      if (ro != null && ro != roll) {
         spin = new RaceRollSoundRules.Spin(ro.wheel.arcs);
         planned = -1;
      }

      roll = ro;
      if (ro != null && spin != null) {
         if (!Double.isNaN(ro.cancelAt)) {
            fadeOut(start);
            start = null;
         } else {
            if (ro.plan != null && planned < 0) {
               planned = RaceRollSoundRules.expected(ro.wheel.arcs, ro.plan);
            }

            double t = view.rollT();
            RaceRollSoundRules.Cue cue = spin.frame(t, s -> view.turnAt(ro, s), ro.plan != null ? ro.plan.settle() : Double.NaN);
            switch (cue) {
               case TICK:
               case EDGE:
                  double speed = Math.min(1.0, (view.turnAt(ro, t) - view.turnAt(ro, t - 0.02)) / 0.02 / 2.4);
                  ThreadLocalRandom random = ThreadLocalRandom.current();
                  playTracked(
                     cue == RaceRollSoundRules.Cue.EDGE ? "edge" : "tick",
                     RaceRollSoundRules.pitch(speed, random.nextDouble()),
                     RaceRollSoundRules.volume(speed, random.nextDouble())
                  );
                  break;
               case LAND:
                  playTracked((ro.wheel.race != null ? "class_" : "race_") + view.pickOf(ro), 1.0, 1.0);
               case NONE:
            }
         }
      }
   }

   static void enter() {
      stopSwell();
      swell = play("enter", 1.0, 1.0);
   }

   static void stop(boolean entered) {
      PLAYING.forEach(RaceRollSounds::fadeOut);
      PLAYING.clear();
      if (!entered) {
         stopSwell();
      }
   }

   static void stopSwell() {
      fadeOut(swell);
      swell = null;
   }

   static void forget() {
      roll = null;
   }

   private static void fadeOut(@Nullable SoundInstance sound) {
      if (sound != null && Minecraft.getInstance().getSoundManager().isActive(sound)) {
         FADING.put(sound, Util.getMillis());
      }
   }

   static void fade() {
      if (!FADING.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         long now = Util.getMillis();
         FADING.entrySet().removeIf(e -> {
            SoundInstance sound = e.getKey();
            float left = 1.0F - (float)(now - e.getValue()) / 80.0F;
            ChannelHandle handle = engine == null ? null : ((SoundEngineChannelsAccessor)engine).blockclover$channels().get(sound);
            if (!(left <= 0.0F) && handle != null) {
               float volume = sound.getVolume() * mc.options.getFinalSoundSourceVolume(SoundSource.UI) * left;
               handle.execute(channel -> channel.setVolume(volume));
               return false;
            } else {
               mc.getSoundManager().stop(sound);
               return true;
            }
         });
      }
   }

   static int[] ticks() {
      return spin == null ? new int[]{0, 0, -1} : new int[]{spin.scheduled(), spin.merged(), planned};
   }
}
