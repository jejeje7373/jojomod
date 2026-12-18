package com.blockclover.client.ui.sound;

import com.blockclover.registry.CloverSounds;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import org.jspecify.annotations.Nullable;

public final class TypingSound {
   @Nullable
   private static List<String> lines;
   private static TypingTaps taps = new TypingTaps("");

   private TypingSound() {
   }

   public static void frame(List<String> text, int shown) {
      if (lines != text) {
         lines = text;
         taps = new TypingTaps(String.join("", text));
      }

      if (taps.frame(shown)) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         Minecraft.getInstance()
            .getSoundManager()
            .play(
               SimpleSoundInstance.forUI(
                  (SoundEvent)CloverSounds.DIALOGUE_TYPE.get(), (float)random.nextDouble(0.94, 1.06), (float)random.nextDouble(0.75, 1.0)
               )
            );
      }
   }
}
