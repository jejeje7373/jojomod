package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.blockclover.client.audio.CloverSceneMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;

public final class KikkaSceneAudio {
   private static String current = "";
   private static SoundInstance sound;

   private KikkaSceneAudio() {
   }

   public static void update(String scene) {
      if (!current.equals(scene)) {
         stop();
         if (scene.equals("arena") || scene.equals("arrival")) {
            current = scene;
            Minecraft mc = Minecraft.getInstance();
            mc.getMusicManager().stopPlaying();
            sound = new CloverSceneMusic(
               SoundEvent.createVariableRangeEvent(BlockClover.id(scene.equals("arena") ? "kikka_exam" : "kikka_arrival")), 1.0, false
            );
            mc.getSoundManager().play(sound);
         }
      }
   }

   public static SoundInstance sound() {
      return sound;
   }

   public static boolean playing() {
      return sound != null && Minecraft.getInstance().getSoundManager().isActive(sound);
   }

   public static void stop() {
      if (sound != null) {
         Minecraft.getInstance().getSoundManager().stop(sound);
      }

      sound = null;
      current = "";
   }
}
