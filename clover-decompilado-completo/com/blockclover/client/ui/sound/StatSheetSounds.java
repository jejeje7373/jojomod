package com.blockclover.client.ui.sound;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class StatSheetSounds {
   private static final Map<String, List<String>> BAGS = new HashMap<>();
   private static final Map<String, String> LAST = new HashMap<>();
   private static final CreationSoundRules.Gate HOVERS = new CreationSoundRules.Gate();

   private StatSheetSounds() {
   }

   public static void hover(@Nullable String previous, @Nullable String next) {
      CreationSoundRules.Cue cue = CreationSoundRules.hoverCue(previous, next, false);
      if (cue != null) {
         play(HOVERS.trigger(cue, Util.getMillis(), ThreadLocalRandom.current().nextDouble()));
      }
   }

   public static void play(String action) {
      HOVERS.noteExternalPress(Util.getMillis());
      play(action, 1.0F, Float.NaN);
   }

   public static void play(@Nullable CreationSoundRules.Play cue) {
      if (cue != null) {
         play(cue.action(), cue.volume(), cue.pitch());
      }
   }

   public static void play(String action, float volume, float pitch) {
      List<String> ids = CloverSounds.UI_ACTIONS.get(action);
      if (ids != null && !ids.isEmpty() && !(volume <= 0.0F)) {
         String id = ids.size() == 1 ? ids.get(0) : deal(action, ids);
         SoundEvent event = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id(id));
         if (event != null) {
            float finalPitch = Float.isNaN(pitch) ? (ids.size() > 1 ? 0.97F + ThreadLocalRandom.current().nextFloat() * 0.06F : 1.0F) : pitch;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, finalPitch, volume));
         }
      }
   }

   static String deal(String action, List<String> ids) {
      List<String> bag = BAGS.computeIfAbsent(action, k -> new ArrayList<>());
      if (bag.isEmpty()) {
         bag.addAll(ids);
         Collections.shuffle(bag);
         if (bag.get(bag.size() - 1).equals(LAST.get(action))) {
            Collections.swap(bag, bag.size() - 1, 0);
         }
      }

      String id = bag.remove(bag.size() - 1);
      LAST.put(action, id);
      return id;
   }
}
