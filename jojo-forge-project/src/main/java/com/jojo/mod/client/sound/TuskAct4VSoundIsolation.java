package com.jojo.mod.client.sound;

import com.jojo.mod.mixin.client.SoundEngineAccessor;
import com.jojo.mod.mixin.client.SoundManagerAccessor;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.ChannelAccess.ChannelHandle;

public final class TuskAct4VSoundIsolation {
   private static final Set<SoundInstance> PAUSED_BY_ACT4_V = Collections.newSetFromMap(new IdentityHashMap<>());

   private TuskAct4VSoundIsolation() {
   }

   public static void update(boolean active, boolean gamePaused) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null && minecraft.getSoundManager() != null) {
         SoundEngine engine = ((SoundManagerAccessor)minecraft.getSoundManager()).jojo$getSoundEngine();
         Map<SoundInstance, ChannelHandle> channels = ((SoundEngineAccessor)engine).jojo$getInstanceToChannel();
         pruneMissing(channels);
         if (active) {
            pauseOrdinaryChannels(channels);
         } else {
            if (!gamePaused) {
               resumeOwnedChannels(channels);
            }
         }
      } else {
         PAUSED_BY_ACT4_V.clear();
      }
   }

   public static void reset() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null && minecraft.getSoundManager() != null) {
         SoundEngine engine = ((SoundManagerAccessor)minecraft.getSoundManager()).jojo$getSoundEngine();
         Map<SoundInstance, ChannelHandle> channels = ((SoundEngineAccessor)engine).jojo$getInstanceToChannel();
         resumeOwnedChannels(channels);
      } else {
         PAUSED_BY_ACT4_V.clear();
      }
   }

   private static void pauseOrdinaryChannels(Map<SoundInstance, ChannelHandle> channels) {
      for (Entry<SoundInstance, ChannelHandle> entry : channels.entrySet()) {
         SoundInstance sound = entry.getKey();
         ChannelHandle handle = entry.getValue();
         if (sound != null && handle != null && !handle.isStopped()) {
            if (sound instanceof TuskFlatSoundInstance) {
               if (PAUSED_BY_ACT4_V.remove(sound)) {
                  handle.execute(channel -> channel.unpause());
               }
            } else if (PAUSED_BY_ACT4_V.add(sound)) {
               handle.execute(channel -> channel.pause());
            }
         }
      }
   }

   private static void resumeOwnedChannels(Map<SoundInstance, ChannelHandle> channels) {
      for (Iterator<SoundInstance> iterator = PAUSED_BY_ACT4_V.iterator(); iterator.hasNext(); iterator.remove()) {
         SoundInstance sound = iterator.next();
         ChannelHandle handle = channels.get(sound);
         if (handle != null && !handle.isStopped()) {
            handle.execute(channel -> channel.unpause());
         }
      }
   }

   private static void pruneMissing(Map<SoundInstance, ChannelHandle> channels) {
      PAUSED_BY_ACT4_V.removeIf(sound -> {
         ChannelHandle handle = channels.get(sound);
         return handle == null || handle.isStopped();
      });
   }
}
